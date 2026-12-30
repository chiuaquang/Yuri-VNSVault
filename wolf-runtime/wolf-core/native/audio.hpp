#pragma once

#include "world.hpp"
#include <SDL3/SDL.h>
#include <deque>
#include <memory>

namespace wolf {
class Audio {
    using Stream = std::unique_ptr<SDL_AudioStream, decltype(&SDL_DestroyAudioStream)>;
    struct Clip {
        int frequency;
        std::vector<float> samples;
    };
    struct Track;
    std::array<std::unique_ptr<Track>, 2> tracks;
    std::deque<std::unique_ptr<Track>> streams;
    uint64_t clock = 0;
    SDL_AudioDeviceID device = 0;
    std::deque<Stream> voices;
    std::map<std::string, Clip> clips;
    const Clip& decode(const fs::path& data, const std::string& file);
public:
    Audio();
    ~Audio();
    Audio(const Audio&) = delete;
    Audio& operator=(const Audio&) = delete;
    void stop();
    bool streaming() const { return tracks[0] || tracks[1]; }
    void update(uint64_t time);
    void play_stream(const fs::path& data, const Sound& effect);
    void play(const fs::path& data, const Sound& effect);
    size_t played = 0;
    std::array<float, 2> last_peak{};
};
} // namespace wolf
