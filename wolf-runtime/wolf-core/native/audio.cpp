#include "audio.hpp"
#define STB_VORBIS_HEADER_ONLY
#include <stb_vorbis.c>
#define DR_MP3_IMPLEMENTATION
#define DR_MP3_NO_STDIO
#include <dr_mp3.h>
#define DR_WAV_IMPLEMENTATION
#define DR_WAV_NO_STDIO
#include <dr_wav.h>
#include <algorithm>
#include <cmath>
#include <fstream>
#include <stdexcept>

namespace wolf {
struct MidiSynth {
    struct Event {
        double time = 0.0;
        uint8_t type = 0; // 1=note_on, 2=note_off, 3=program, 4=volume
        uint8_t ch = 0, a = 0, b = 0;
    };
    struct Voice {
        bool active = false, released = false;
        uint8_t ch = 0, note = 0, program = 0;
        float vel = 0.f, phase = 0.f, inc = 0.f, env = 0.f;
    };
    std::vector<Event> events;
    double total_sec = 0.0;
    size_t cursor = 0;
    uint64_t sample_pos = 0;
    uint32_t noise = 0x12345678u;
    std::array<uint8_t, 16> programs{};
    std::array<float, 16> volumes{};
    std::array<Voice, 32> voices{};

    bool load(const std::vector<uint8_t>& raw) {
        if (raw.size() < 14 || raw[0] != 'M' || raw[1] != 'T' || raw[2] != 'h' || raw[3] != 'd')
            return false;
        const uint16_t div = uint16_t((raw[12] << 8) | raw[13]);
        if (!div || (div & 0x8000)) return false;
        struct RawEv { uint64_t tick; uint32_t seq; uint8_t type, ch, a, b; uint32_t tempo; };
        std::vector<RawEv> raw_events;
        uint32_t seq = 0;
        uint64_t max_tick = 0;
        size_t pos = 14;
        while (pos + 8 <= raw.size()) {
            const uint32_t len = (uint32_t(raw[pos+4])<<24)|(uint32_t(raw[pos+5])<<16)|
                                 (uint32_t(raw[pos+6])<<8)|uint32_t(raw[pos+7]);
            const bool is_trk = raw[pos]=='M' && raw[pos+1]=='T' && raw[pos+2]=='r' && raw[pos+3]=='k';
            pos += 8;
            if (len > raw.size() - pos) break;
            const size_t end = pos + len;
            if (is_trk) {
                uint64_t tick = 0;
                uint8_t running = 0;
                size_t p = pos;
                auto vlq = [&]() -> uint32_t {
                    uint32_t v = 0;
                    for (int k = 0; k < 4 && p < end; ++k) {
                        const uint8_t b = raw[p++];
                        v = (v << 7) | (b & 0x7f);
                        if (!(b & 0x80)) break;
                    }
                    return v;
                };
                while (p < end) {
                    tick += vlq();
                    if (p >= end) break;
                    uint8_t st = raw[p];
                    if (st & 0x80) { ++p; if (st < 0xf0) running = st; }
                    else st = running;
                    if (st == 0xff) {
                        if (p >= end) break;
                        const uint8_t meta = raw[p++];
                        const uint32_t mlen = vlq();
                        if (mlen > end - p) break;
                        if (meta == 0x51 && mlen == 3) {
                            const uint32_t us = (uint32_t(raw[p])<<16)|(uint32_t(raw[p+1])<<8)|raw[p+2];
                            if (us > 0) raw_events.push_back({tick, seq++, 5, 0, 0, 0, us});
                        }
                        p += mlen;
                    } else if (st == 0xf0 || st == 0xf7) {
                        const uint32_t slen = vlq();
                        if (slen > end - p) break;
                        p += slen;
                    } else if (st >= 0x80) {
                        const uint8_t kind = st & 0xf0, ch = st & 0x0f;
                        const size_t dlen = (kind == 0xc0 || kind == 0xd0) ? 1 : 2;
                        if (dlen > end - p) break;
                        const uint8_t d0 = raw[p], d1 = dlen == 2 ? raw[p + 1] : 0;
                        p += dlen;
                        if (kind == 0x90 && d1 > 0) raw_events.push_back({tick, seq++, 1, ch, d0, d1, 0});
                        else if (kind == 0x80 || (kind == 0x90 && d1 == 0))
                            raw_events.push_back({tick, seq++, 2, ch, d0, 0, 0});
                        else if (kind == 0xc0) raw_events.push_back({tick, seq++, 3, ch, d0, 0, 0});
                        else if (kind == 0xb0 && d0 == 7) raw_events.push_back({tick, seq++, 4, ch, d1, 0, 0});
                    } else break;
                }
                max_tick = std::max(max_tick, tick);
            }
            pos = end;
        }
        std::sort(raw_events.begin(), raw_events.end(), [](const RawEv& x, const RawEv& y) {
            return x.tick != y.tick ? x.tick < y.tick : x.seq < y.seq;
        });
        double cur_sec = 0.0;
        uint64_t prev_tick = 0;
        uint32_t cur_us = 500000;
        events.reserve(raw_events.size());
        for (const auto& e : raw_events) {
            if (e.tick > prev_tick) {
                cur_sec += double(e.tick - prev_tick) * double(cur_us) / (double(div) * 1000000.0);
                prev_tick = e.tick;
            }
            if (e.type == 5) cur_us = e.tempo;
            else events.push_back({cur_sec, e.type, e.ch, e.a, e.b});
        }
        if (max_tick > prev_tick)
            cur_sec += double(max_tick - prev_tick) * double(cur_us) / (double(div) * 1000000.0);
        total_sec = std::max(cur_sec, 0.05);
        rewind();
        return true;
    }

    void rewind() {
        cursor = 0;
        sample_pos = 0;
        programs.fill(0);
        volumes.fill(1.0f);
        for (auto& v : voices) v = {};
    }

    int render(float* out, int frames, int rate) {
        const uint64_t end_sample = uint64_t(total_sec * double(rate));
        if (sample_pos >= end_sample) return 0;
        const int todo = int(std::min<uint64_t>(uint64_t(frames), end_sample - sample_pos));
        for (int i = 0; i < todo; ++i) {
            const double t = double(sample_pos + uint64_t(i)) / double(rate);
            while (cursor < events.size() && events[cursor].time <= t) {
                const auto& e = events[cursor++];
                if (e.type == 3) programs[e.ch] = e.a;
                else if (e.type == 4) volumes[e.ch] = float(e.a) / 127.0f;
                else if (e.type == 2) {
                    for (auto& v : voices)
                        if (v.active && !v.released && v.ch == e.ch && v.note == e.a) v.released = true;
                } else if (e.type == 1) {
                    Voice* slot = nullptr;
                    for (auto& v : voices) if (!v.active) { slot = &v; break; }
                    if (!slot) {
                        slot = &voices[0];
                        for (auto& v : voices) if (v.env < slot->env) slot = &v;
                    }
                    const float freq = 440.0f * std::pow(2.0f, (float(e.a) - 69.0f) / 12.0f);
                    *slot = {true, e.ch == 9, e.ch, e.a, programs[e.ch],
                             (float(e.b) / 127.0f) * volumes[e.ch], 0.0f, freq / float(rate), 1.0f};
                }
            }
            float mix = 0.0f;
            for (auto& v : voices) {
                if (!v.active) continue;
                float s = 0.0f;
                if (v.ch == 9) {
                    noise = noise * 1664525u + 1013904223u;
                    s = (float(int32_t(noise)) / 2147483648.0f) * 0.5f;
                    v.env *= 0.9965f;
                } else {
                    const float p = v.phase;
                    if (v.program >= 24 && v.program < 40) s = (p < 0.5f ? 4.0f * p - 1.0f : 3.0f - 4.0f * p);
                    else if (v.program >= 40 && v.program < 88) s = 2.0f * p - 1.0f;
                    else s = std::sin(6.2831853f * p);
                    v.phase += v.inc;
                    if (v.phase >= 1.0f) v.phase -= 1.0f;
                    v.env *= v.released ? 0.9975f : 0.99993f;
                }
                mix += s * v.vel * v.env * 0.14f;
                if (v.env < 0.002f) v.active = false;
            }
            const float clipped = std::clamp(mix, -0.95f, 0.95f);
            out[i * 2] = clipped;
            out[i * 2 + 1] = clipped;
        }
        sample_pos += uint64_t(todo);
        return todo;
    }
};

struct Audio::Track {
    std::string file;
    std::vector<uint8_t> bytes;
    std::unique_ptr<stb_vorbis, decltype(&stb_vorbis_close)> decoder{nullptr, stb_vorbis_close};
    struct Mp3Closer {
        void operator()(drmp3* track) const { drmp3_uninit(track); delete track; }
    };
    std::unique_ptr<drmp3,Mp3Closer> mp3;
    struct WavCloser {
        void operator()(drwav* wav) const { drwav_uninit(wav); delete wav; }
    };
    std::unique_ptr<drwav,WavCloser> wav;
    std::unique_ptr<MidiSynth> midi;
    Stream stream{nullptr, SDL_DestroyAudioStream};
    uint64_t fade_start = 0, fade_length = 0;
    float volume = 1, goal = 1;
    bool fading_out = false;
    bool done = false;
    bool looping = true;
    uint64_t loop_frame = 0;
    int frequency;
    int channels;
    Track(SDL_AudioDeviceID device, const fs::path& data, const std::string& name) : file(name) {
        const auto path = audio_asset(data, file);
        const auto size = fs::file_size(path);
        if (!size || size > 64 * 1024 * 1024) throw std::runtime_error("Invalid music size");
        bytes.resize(size_t(size));
        std::ifstream in(path, std::ios::binary);
        if (!in.read(reinterpret_cast<char*>(bytes.data()), std::streamsize(size)))
            throw std::runtime_error("Incomplete music file");
        const auto extension = audio_extension(file);
        if (extension == ".mid") {
            auto synth = std::make_unique<MidiSynth>();
            if (!synth->load(bytes)) throw std::runtime_error("Invalid MIDI music stream");
            midi = std::move(synth);
            channels = 2;
            frequency = 44100;
        } else if (extension == ".mp3") {
            auto track = std::make_unique<drmp3>();
            if (!drmp3_init_memory(track.get(),bytes.data(),bytes.size(),nullptr))
                throw std::runtime_error("Invalid MP3 music stream");
            mp3.reset(track.release());
            channels = int(mp3->channels);
            frequency = int(mp3->sampleRate);
        } else if (extension == ".wav") {
            auto track = std::make_unique<drwav>();
            if (!drwav_init_memory(track.get(), bytes.data(), bytes.size(), nullptr))
                throw std::runtime_error("Invalid WAV music stream");
            wav.reset(track.release());
            channels = int(wav->channels);
            frequency = int(wav->sampleRate);
        } else {
            decoder.reset(stb_vorbis_open_memory(bytes.data(), int(size), nullptr, nullptr));
            if (!decoder) throw std::runtime_error("Invalid music stream");
            const auto info = stb_vorbis_get_info(decoder.get());
            channels = info.channels;
            frequency = int(info.sample_rate);
        }
        if (channels < 1 || channels > 2 || frequency < 8000 || frequency > 96000)
            throw std::runtime_error("Unsupported music format");
        SDL_AudioSpec spec{SDL_AUDIO_F32, channels, frequency};
        stream.reset(SDL_CreateAudioStream(&spec, &spec));
        if (!stream || !SDL_BindAudioStream(device, stream.get())) throw std::runtime_error(SDL_GetError());
    }
    void fill(bool loop = true) {
        // Keep a bounded queue and rewind the decoder at the end of the track.
        float samples[4096];
        int queued = SDL_GetAudioStreamQueued(stream.get());
        if (queued < 0) throw std::runtime_error(SDL_GetError());
        while (queued < frequency * channels * int(sizeof(float)) / 2) {
            auto read = [&] {
                if (midi) return midi->render(samples, int(std::size(samples)) / 2, frequency);
                if (wav) return int(drwav_read_pcm_frames_f32(wav.get(),
                                                              std::size(samples)/channels,samples));
                if (mp3) return int(drmp3_read_pcm_frames_f32(mp3.get(),
                                                              std::size(samples)/channels,samples));
                return stb_vorbis_get_samples_float_interleaved(decoder.get(), channels,
                                                                  samples, int(std::size(samples)));
            };
            int frames = read();
            if (!frames && !loop) {
                if (!SDL_FlushAudioStream(stream.get())) throw std::runtime_error(SDL_GetError());
                done = true;
                return;
            }
            if (!frames) {
                const bool rewound = midi ? (midi->rewind(), true)
                                   : wav ? drwav_seek_to_pcm_frame(wav.get(), loop_frame)
                                   : mp3 ? drmp3_seek_to_pcm_frame(mp3.get(), loop_frame)
                                         : stb_vorbis_seek(decoder.get(), unsigned(loop_frame));
                if (!rewound || !(frames = read())) throw std::runtime_error("Cannot loop music");
            }
            const int count = frames * channels * int(sizeof(float));
            if (!SDL_PutAudioStreamData(stream.get(), samples, count)) throw std::runtime_error(SDL_GetError());
            queued += count;
        }
    }
};

void Audio::stop() {
    voices.clear();
    streams.clear();
    for (auto& track : tracks) track.reset();
}

void Audio::update(uint64_t time) {
    clock = time;
    auto tick = [time](auto& track, bool loop) {
        if (!track) return;
        if (track->fade_length) {
            const auto elapsed = time - track->fade_start;
            if (elapsed >= track->fade_length && track->fading_out) {
                track.reset();
                return;
            }
            const float progress = std::min(1.f,float(elapsed) / float(track->fade_length));
            const float level = track->fading_out ? track->goal*(1-progress) : track->goal*progress;
            track->volume = level;
            if (elapsed >= track->fade_length) track->fade_length = 0;
            if (!SDL_SetAudioStreamGain(track->stream.get(), level)) throw std::runtime_error(SDL_GetError());
        }
        if (!track->done) track->fill(loop);
    };
    for (auto& track : tracks) if (track) tick(track, track->looping);
    for (auto& se : streams) tick(se,false);
    std::erase_if(streams, [](const auto& se) {
        return se->done && SDL_GetAudioStreamQueued(se->stream.get()) <= 0;
    });
}

void Audio::play_stream(const fs::path& data, const Sound& effect) {
    if (!device) return;
    if (effect.channel != SoundChannel::effect || effect.file.empty() || effect.pan)
        return play(data, effect);
    if (streams.size() >= 12) streams.pop_front();
    auto se = std::make_unique<Track>(device, data, effect.file);
    if (effect.seek_ms) {
        const auto frame = uint64_t(effect.seek_ms) * se->frequency / 1000;
        const bool ok = se->mp3 ? drmp3_seek_to_pcm_frame(se->mp3.get(),frame)
                                : se->decoder && stb_vorbis_seek(se->decoder.get(),unsigned(frame));
        if (!ok) throw std::runtime_error("Cannot seek sound effect");
    }
    se->goal = float(effect.volume)/100;
    se->fade_start = clock;
    se->fade_length = uint64_t(effect.fade)*1000/60;
    se->volume = effect.fade ? 0.f : se->goal;
    if (!SDL_SetAudioStreamFrequencyRatio(se->stream.get(), float(effect.pitch)/100) ||
        !SDL_SetAudioStreamGain(se->stream.get(), se->volume))
        throw std::runtime_error(SDL_GetError());
    se->fill(false);
    streams.push_back(std::move(se));
}

Audio::Audio() {
    if (SDL_InitSubSystem(SDL_INIT_AUDIO))
        device = SDL_OpenAudioDevice(SDL_AUDIO_DEVICE_DEFAULT_PLAYBACK, nullptr);
    if (!device) SDL_Log("Sound disabled: %s", SDL_GetError());
}

Audio::~Audio() {
    stop();
    if (device) SDL_CloseAudioDevice(device);
}

const Audio::Clip& Audio::decode(const fs::path& data, const std::string& file) {
    auto it = clips.find(file);
    if (it != clips.end()) return it->second;
    auto path = audio_asset(data, file);
    auto bytes = fs::file_size(path);
    if (!bytes || bytes > 4 * 1024 * 1024) throw std::runtime_error("Invalid SE size");
    std::vector<uint8_t> encoded(static_cast<size_t>(bytes));
    std::ifstream stream(path, std::ios::binary);
    if (!stream.read(reinterpret_cast<char*>(encoded.data()), encoded.size()))
        throw std::runtime_error("Incomplete SE");
    Clip clip{0, {}};
    if (audio_extension(file) == ".mp3") {
        drmp3 mp3{};
        if (!drmp3_init_memory(&mp3, encoded.data(), encoded.size(), nullptr))
            throw std::runtime_error("Invalid MP3 SE stream");
        struct Guard { drmp3* p; ~Guard() { drmp3_uninit(p); } } guard{&mp3};
        if (mp3.channels < 1 || mp3.channels > 2 || mp3.sampleRate < 8000 || mp3.sampleRate > 96000)
            throw std::runtime_error("Unsupported SE format");
        clip.frequency = int(mp3.sampleRate);
        float block[4096];
        while (auto count = int(drmp3_read_pcm_frames_f32(&mp3, std::size(block) / mp3.channels, block))) {
            if (clip.samples.size() + size_t(count) * 2 > mp3.sampleRate * 2 * 10)
                throw std::runtime_error("SE longer than 10 seconds");
            for (int i = 0; i < count * int(mp3.channels); i += int(mp3.channels)) {
                clip.samples.push_back(block[i]);
                clip.samples.push_back(block[i + int(mp3.channels) - 1]);
            }
        }
    } else {
        std::unique_ptr<stb_vorbis, decltype(&stb_vorbis_close)> decoder(
            stb_vorbis_open_memory(encoded.data(), int(bytes), nullptr, nullptr), stb_vorbis_close);
        if (!decoder) throw std::runtime_error("Invalid Ogg Vorbis stream");
        const auto info = stb_vorbis_get_info(decoder.get());
        if (info.channels < 1 || info.channels > 2 || info.sample_rate < 8000 || info.sample_rate > 96000)
            throw std::runtime_error("Unsupported SE format");
        clip.frequency = int(info.sample_rate);
        float block[4096];
        while (auto count = stb_vorbis_get_samples_float_interleaved(decoder.get(), info.channels,
                                                                     block, int(std::size(block)))) {
            if (clip.samples.size() + count * 2 > info.sample_rate * 2 * 10)
                throw std::runtime_error("SE longer than 10 seconds");
            for (int i = 0; i < count * info.channels; i += info.channels) {
                clip.samples.push_back(block[i]);
                clip.samples.push_back(block[i + info.channels - 1]);
            }
        }
    }
    if (clip.samples.empty()) throw std::runtime_error("Empty SE");
    if (clips.size() >= 8) clips.erase(clips.begin());
    return clips.emplace(file, std::move(clip)).first->second;
}

void Audio::play(const fs::path& data, const Sound& effect) {
    if (!device) return;
    if (effect.channel != SoundChannel::effect) {
        auto& track = tracks.at(size_t(effect.channel));
        if (effect.file.empty()) {
            if (track && effect.fade > 0) {
                track->fading_out = true;
                track->goal = track->volume;
                track->fade_start = clock;
                track->fade_length = uint64_t(effect.fade) * 1000 / 60;
            } else track.reset();
            return;
        }
        if (!track || track->done || effect.file != track->file)
            track = std::make_unique<Track>(device, data, effect.file);
        track->fading_out = false;
        track->looping = effect.loop;
        track->loop_frame = uint64_t(effect.loop_start_ms) * uint64_t(track->frequency) / 1000;
        track->fade_start = clock;
        track->fade_length = uint64_t(effect.fade)*1000/60;
        track->goal = float(effect.volume)/100;
        track->volume = effect.fade ? 0.f : track->goal;
        if (!SDL_SetAudioStreamFrequencyRatio(track->stream.get(), float(effect.pitch)/100) ||
            !SDL_SetAudioStreamGain(track->stream.get(), track->volume))
            throw std::runtime_error(SDL_GetError());
        track->fill(track->looping);
        return;
    }
    if (effect.file.empty()) { voices.clear(); streams.clear(); return; }
    if (effect.fade && !effect.pan) return play_stream(data, effect);
    const auto& clip = decode(data, effect.file);
    const auto offset = uint64_t(effect.seek_ms) * clip.frequency / 1000 * 2;
    if (offset >= clip.samples.size()) return;
    std::vector<float> stereo(clip.samples.begin()+offset,clip.samples.end());
    const float gain = float(effect.volume) / 100;
    const float pan = float(effect.pan) / 255;
    std::array<float, 2> peak{};
    for (size_t i = 0; i < stereo.size(); i += 2) {
        stereo[i] *= gain * (1 - std::max(0.f, pan));
        stereo[i+1] *= gain * (1 + std::min(0.f, pan));
        peak[0] = std::max(peak[0], std::abs(stereo[i]));
        peak[1] = std::max(peak[1], std::abs(stereo[i+1]));
    }
    std::erase_if(voices, [](auto& v) { return SDL_GetAudioStreamQueued(v.get()) <= 0; });
    if (voices.size() >= 12) voices.pop_front();
    SDL_AudioSpec spec{SDL_AUDIO_F32, 2, clip.frequency};
    Stream voice(SDL_CreateAudioStream(&spec, &spec), SDL_DestroyAudioStream);
    if (!voice || !SDL_BindAudioStream(device, voice.get()) ||
        !SDL_SetAudioStreamFrequencyRatio(voice.get(), float(effect.pitch) / 100) ||
        !SDL_PutAudioStreamData(voice.get(), stereo.data(), int(stereo.size() * sizeof(float))) ||
        !SDL_FlushAudioStream(voice.get())) throw std::runtime_error(SDL_GetError());
    voices.push_back(std::move(voice));
    ++played;
    last_peak = peak;
}
} // namespace wolf
