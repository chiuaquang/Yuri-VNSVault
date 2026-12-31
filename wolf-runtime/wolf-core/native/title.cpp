// Modified by Yuri VNSVault (2026-12-31): legacy title event flow and verified FRAME marker punctuation. Upstream Apache-2.0 license retained.
#include "world.hpp"
#include <algorithm>
#include <fstream>
#include <regex>
#include <stdexcept>
#include <vector>
#ifdef _WIN32
#ifndef NOMINMAX
#define NOMINMAX
#endif
#ifndef WIN32_LEAN_AND_MEAN
#define WIN32_LEAN_AND_MEAN
#endif
#include <windows.h>
#endif

namespace wolf {
namespace {
std::string fold_ascii(std::string key) {
    for (char& c : key)
        if (c >= 'A' && c <= 'Z') c = char(c - 'A' + 'a');
    return key;
}

std::string folded_filename(const fs::path& name) {
    return fold_ascii(utf8(name));
}

#ifdef _WIN32
std::string transcode_filename(const std::string& utf8_name, UINT from_cp, UINT to_cp) {
    if (utf8_name.empty()) return {};
    const int wide_len = MultiByteToWideChar(CP_UTF8, MB_ERR_INVALID_CHARS,
                                             utf8_name.data(), int(utf8_name.size()), nullptr, 0);
    if (wide_len <= 0) return {};
    std::wstring wide(size_t(wide_len), L'\0');
    if (MultiByteToWideChar(CP_UTF8, MB_ERR_INVALID_CHARS,
                            utf8_name.data(), int(utf8_name.size()), wide.data(), wide_len) <= 0)
        return {};
    BOOL used_default = FALSE;
    const int raw_len = WideCharToMultiByte(from_cp, WC_NO_BEST_FIT_CHARS, wide.data(), wide_len,
                                            nullptr, 0, nullptr, &used_default);
    if (raw_len <= 0 || used_default) return {};
    std::string raw(size_t(raw_len), '\0');
    if (WideCharToMultiByte(from_cp, WC_NO_BEST_FIT_CHARS, wide.data(), wide_len,
                            raw.data(), raw_len, nullptr, &used_default) <= 0 || used_default)
        return {};
    const int out_wlen = MultiByteToWideChar(to_cp, MB_ERR_INVALID_CHARS,
                                             raw.data(), raw_len, nullptr, 0);
    if (out_wlen <= 0) return {};
    std::wstring out_wide(size_t(out_wlen), L'\0');
    if (MultiByteToWideChar(to_cp, MB_ERR_INVALID_CHARS,
                            raw.data(), raw_len, out_wide.data(), out_wlen) <= 0)
        return {};
    const int out_len = WideCharToMultiByte(CP_UTF8, 0, out_wide.data(), out_wlen,
                                            nullptr, 0, nullptr, nullptr);
    if (out_len <= 0) return {};
    std::string out(size_t(out_len), '\0');
    if (WideCharToMultiByte(CP_UTF8, 0, out_wide.data(), out_wlen,
                            out.data(), out_len, nullptr, nullptr) <= 0)
        return {};
    return out;
}
#endif

bool inside_data(const fs::path& root, const fs::path& path) {
    const auto relative = path.lexically_relative(root);
    return !relative.empty() && *relative.begin() != "..";
}

// Emulate Windows asset lookup on case-sensitive hosts. Only enumerate a
// directory when the exact spelling is missing, and never guess between aliases.
fs::path resolve_asset(const fs::path& root, const fs::path& relative) {
    std::error_code ec;
    auto exact = fs::canonical(root / relative,ec);
    if (!ec) return exact;
    if (ec != std::errc::no_such_file_or_directory)
        throw fs::filesystem_error("Cannot resolve asset",relative,ec);
    auto parent = root;
    for (const auto& part : relative) {
        auto candidate = parent / part;
        if (!fs::exists(candidate)) {
            const auto part_utf8 = utf8(part);
            auto match_key = [&](const std::string& key) -> bool {
                bool matched = false;
                for (const auto& entry : fs::directory_iterator(parent)) {
                    if (folded_filename(entry.path().filename()) != key) continue;
                    if (matched) throw std::runtime_error("Ambiguous asset: " + utf8(relative));
                    candidate = entry.path();
                    matched = true;
                }
                return matched;
            };
            bool matched = match_key(fold_ascii(part_utf8));
            // Legacy translated games can decode Shift-JIS kanji filenames under
            // CP936 heuristics while archive extraction wrote CP932 names (or vice versa).
            if (!matched && std::any_of(part_utf8.begin(), part_utf8.end(),
                                        [](unsigned char c) { return c >= 0x80; })) {
                for (const auto& alt : alternate_filenames(part_utf8)) {
                    if (!alt.empty() && alt != part_utf8 && match_key(fold_ascii(alt))) {
                        matched = true;
                        break;
                    }
                }
#ifdef _WIN32
                if (!matched) {
                    for (const auto [from_cp, to_cp] : std::array<std::pair<UINT,UINT>,2>{{{936,932},{932,936}}}) {
                        const auto alt = transcode_filename(part_utf8, from_cp, to_cp);
                        if (!alt.empty() && alt != part_utf8 && match_key(fold_ascii(alt))) {
                            matched = true;
                            break;
                        }
                    }
                }
#endif
            }
        }
        parent = fs::canonical(candidate);
        if (!inside_data(root,parent)) throw std::runtime_error("Resource outside Data");
    }
    return parent;
}
}

namespace {
std::string ascii_lower(std::string s) {
    for (auto& ch : s)
        if (ch >= 'A' && ch <= 'Z') ch = char(ch - 'A' + 'a');
    return s;
}
} // namespace

fs::path asset(const fs::path& data, std::string name, const char* suffix) {
    std::replace(name.begin(), name.end(), '\\', '/');
    if (name.find(':') != std::string::npos || name.find('\0') != std::string::npos)
        throw std::runtime_error("Invalid resource name: " + name);
    const fs::path relative(std::u8string(name.begin(), name.end()));
    if (relative.has_root_path() ||
        ascii_lower(relative.extension().string()) != ascii_lower(suffix) ||
        std::find(relative.begin(), relative.end(), "..") != relative.end())
        throw std::runtime_error("Invalid relative asset path");
    const auto root = fs::canonical(data);
    const auto path = resolve_asset(root,relative);
    if (!inside_data(root,path) || !fs::is_regular_file(path))
        throw std::runtime_error("Resource outside Data or not a file");
    return path;
}

std::string audio_extension(const std::string& name) {
    if (name.size() < 4) return {};
    auto ext = ascii_lower(name.substr(name.size() - 4));
    if (ext == ".ogg" || ext == ".mp3" || ext == ".wav" || ext == ".mid") return ext;
    return {};
}

fs::path audio_asset(const fs::path& data, const std::string& name) {
    const auto ext = audio_extension(name);
    if (ext.empty()) throw std::runtime_error("Unsupported audio extension");
    return asset(data, name, ext.c_str());
}

fs::path picture_asset(const fs::path& data, const std::string& name) {
    const auto low = ascii_lower(name);
    const char* suffix = low.ends_with(".jpg") ? ".jpg"
                       : low.ends_with(".jpeg") ? ".jpeg"
                       : low.ends_with(".bmp") ? ".bmp"
                       : ".png";
    return asset(data, name, suffix);
}

std::pair<int, int> image_dimensions(const fs::path& path) {
    std::ifstream in(path, std::ios::binary);
    if (!in) return {0, 0};
    uint8_t header[24]{};
    in.read(reinterpret_cast<char*>(header), sizeof(header));
    const auto got = size_t(in.gcount());
    constexpr uint8_t png_sig[8] = {137, 80, 78, 71, 13, 10, 26, 10};
    if (got >= 24 && std::equal(std::begin(png_sig), std::end(png_sig), header) &&
        header[12] == 'I' && header[13] == 'H' && header[14] == 'D' && header[15] == 'R') {
        auto be32 = [](const uint8_t* p) {
            return (int(p[0]) << 24) | (int(p[1]) << 16) | (int(p[2]) << 8) | int(p[3]);
        };
        const int w = be32(header + 16), h = be32(header + 20);
        if (w > 0 && h > 0 && w <= 16384 && h <= 16384) return {w, h};
        return {0, 0};
    }
    if (got >= 4 && header[0] == 0xff && header[1] == 0xd8) {
        in.clear();
        in.seekg(2);
        uint8_t buf[65536];
        in.read(reinterpret_cast<char*>(buf), sizeof(buf));
        const auto n = size_t(in.gcount());
        size_t i = 0;
        while (i + 4 <= n) {
            while (i < n && buf[i] != 0xff) ++i;
            while (i < n && buf[i] == 0xff) ++i;
            if (i >= n) break;
            const uint8_t marker = buf[i++];
            if (marker == 0xd9 || marker == 0xda) break;
            if (marker == 0x01 || (marker >= 0xd0 && marker <= 0xd7)) continue;
            if (i + 2 > n) break;
            const size_t seg = (size_t(buf[i]) << 8) | buf[i + 1];
            if (seg < 2 || i + seg > n) break;
            if ((marker >= 0xc0 && marker <= 0xc3) || (marker >= 0xc5 && marker <= 0xc7) ||
                (marker >= 0xc9 && marker <= 0xcb) || (marker >= 0xcd && marker <= 0xcf)) {
                if (seg >= 7) {
                    const int h = (int(buf[i + 3]) << 8) | buf[i + 4];
                    const int w = (int(buf[i + 5]) << 8) | buf[i + 6];
                    if (w > 0 && h > 0 && w <= 16384 && h <= 16384) return {w, h};
                }
                break;
            }
            i += seg;
        }
    }
    return {0, 0};
}

int audio_duration_ms(const fs::path& path) {
    std::error_code ec;
    const auto file_bytes = fs::file_size(path, ec);
    if (ec || file_bytes < 16 || file_bytes > 64 * 1024 * 1024) return 0;
    std::ifstream in(path, std::ios::binary);
    if (!in) return 0;
    uint8_t head[64]{};
    in.read(reinterpret_cast<char*>(head), sizeof(head));
    const auto got = size_t(in.gcount());
    if (got >= 14 && head[0] == 'M' && head[1] == 'T' && head[2] == 'h' && head[3] == 'd') {
        const uint16_t div = uint16_t((head[12] << 8) | head[13]);
        if (!div || (div & 0x8000)) return 0;
        std::vector<uint8_t> raw(static_cast<size_t>(file_bytes));
        in.clear();
        in.seekg(0);
        if (!in.read(reinterpret_cast<char*>(raw.data()), std::streamsize(raw.size()))) return 0;
        uint64_t max_ticks = 0;
        std::vector<std::pair<uint64_t, uint32_t>> tempos{{0, 500000}};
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
                    uint8_t status = raw[p];
                    if (status & 0x80) { ++p; if (status < 0xf0) running = status; }
                    else status = running;
                    if (status == 0xff) {
                        if (p >= end) break;
                        const uint8_t meta = raw[p++];
                        const uint32_t mlen = vlq();
                        if (mlen > end - p) break;
                        if (meta == 0x51 && mlen == 3) {
                            const uint32_t us = (uint32_t(raw[p])<<16)|(uint32_t(raw[p+1])<<8)|raw[p+2];
                            if (us > 0) tempos.emplace_back(tick, us);
                        }
                        p += mlen;
                    } else if (status == 0xf0 || status == 0xf7) {
                        const uint32_t slen = vlq();
                        if (slen > end - p) break;
                        p += slen;
                    } else if (status >= 0x80) {
                        const size_t dlen = (status >= 0xc0 && status < 0xe0) ? 1 : 2;
                        if (dlen > end - p) break;
                        p += dlen;
                    } else break;
                }
                max_ticks = std::max(max_ticks, tick);
            }
            pos = end;
        }
        std::stable_sort(tempos.begin(), tempos.end(), [](auto a, auto b){ return a.first < b.first; });
        double ms = 0.0;
        uint64_t prev_tick = 0;
        uint32_t cur_us = 500000;
        for (const auto& [t, us] : tempos) {
            if (t > prev_tick && t <= max_ticks) {
                ms += double(t - prev_tick) * double(cur_us) / (double(div) * 1000.0);
                prev_tick = t;
            }
            cur_us = us;
        }
        if (max_ticks > prev_tick)
            ms += double(max_ticks - prev_tick) * double(cur_us) / (double(div) * 1000.0);
        return int(std::min<double>(ms, 36000000.0));
    }
    if (got >= 44 && head[0] == 'O' && head[1] == 'g' && head[2] == 'g' && head[3] == 'S') {
        const size_t segs = head[26];
        const size_t vorbis_off = 27 + segs;
        if (vorbis_off + 16 <= got && std::equal(head + vorbis_off, head + vorbis_off + 7, "\x01vorbis")) {
            auto le32 = [](const uint8_t* p) {
                return uint32_t(p[0]) | (uint32_t(p[1]) << 8) | (uint32_t(p[2]) << 16) | (uint32_t(p[3]) << 24);
            };
            const uint32_t rate = le32(head + vorbis_off + 12);
            if (!rate) return 0;
            const size_t tail_len = size_t(std::min<uint64_t>(file_bytes, 65536));
            std::vector<uint8_t> tail(tail_len);
            in.clear();
            in.seekg(std::streamoff(file_bytes - tail_len));
            in.read(reinterpret_cast<char*>(tail.data()), std::streamsize(tail_len));
            const auto tn = size_t(in.gcount());
            for (size_t p = tn >= 14 ? tn - 14 : 0; ; --p) {
                if (tail[p] == 'O' && tail[p + 1] == 'g' && tail[p + 2] == 'g' && tail[p + 3] == 'S') {
                    int64_t granule = 0;
                    for (int k = 7; k >= 0; --k) granule = (granule << 8) | tail[p + 6 + k];
                    if (granule > 0) return int(std::min<int64_t>(granule * 1000 / rate, 36000000));
                }
                if (!p) break;
            }
        }
        return 0;
    }
    // MP3 frame scan (handles CBR and VBR accurately without external decoders).
    std::vector<uint8_t> data(static_cast<size_t>(file_bytes));
    in.clear();
    in.seekg(0);
    if (!in.read(reinterpret_cast<char*>(data.data()), std::streamsize(data.size()))) return 0;
    size_t pos = 0;
    if (data.size() >= 10 && data[0] == 'I' && data[1] == 'D' && data[2] == '3') {
        const size_t tag = ((size_t(data[6] & 0x7f) << 21) | (size_t(data[7] & 0x7f) << 14) |
                            (size_t(data[8] & 0x7f) << 7) | size_t(data[9] & 0x7f)) + 10;
        if (tag < data.size()) pos = tag;
    }
    static constexpr int sr_table[4][3] = {
        {11025, 12000, 8000}, {0, 0, 0}, {22050, 24000, 16000}, {44100, 48000, 32000}
    };
    static constexpr int br_v1_l3[16] = {0,32,40,48,56,64,80,96,112,128,160,192,224,256,320,0};
    static constexpr int br_v2_l3[16] = {0,8,16,24,32,40,48,56,64,80,96,112,128,144,160,0};
    double total_ms = 0.0;
    while (pos + 4 <= data.size()) {
        if (data[pos] != 0xff || (data[pos + 1] & 0xe0) != 0xe0) { ++pos; continue; }
        const int ver = (data[pos + 1] >> 3) & 3;
        const int layer = (data[pos + 1] >> 1) & 3;
        const int br_idx = (data[pos + 2] >> 4) & 15;
        const int sr_idx = (data[pos + 2] >> 2) & 3;
        const int pad = (data[pos + 2] >> 1) & 1;
        if (ver == 1 || layer == 0 || br_idx == 0 || br_idx == 15 || sr_idx == 3) { ++pos; continue; }
        const int sr = sr_table[ver][sr_idx];
        const int br = (ver == 3 ? br_v1_l3[br_idx] : br_v2_l3[br_idx]) * 1000;
        if (!sr || !br) { ++pos; continue; }
        const int samples = layer == 3 ? 384 : (layer == 2 || ver == 3) ? 1152 : 576;
        const size_t frame_len = layer == 3
            ? (size_t(12) * br / sr + pad) * 4
            : size_t(samples / 8) * br / sr + pad;
        if (frame_len < 4 || pos + frame_len > data.size()) break;
        total_ms += double(samples) * 1000.0 / double(sr);
        pos += frame_len;
    }
    return int(std::min<double>(total_ms, 36000000.0));
}

ProceduralWindow parse_procedural_window(std::string_view text) {
    ProceduralWindow out;
    if (text == "<SQUARE>") {
        out.kind = ProceduralWindow::Kind::square;
        return out;
    }
    if (text == "<SQUARE>FRAME") {
        out.kind = ProceduralWindow::Kind::frame;
        return out;
    }
    if (text == "<LINE>") {
        out.kind = ProceduralWindow::Kind::line;
        return out;
    }
    if (text == "<CIRCLE>") {
        out.kind = ProceduralWindow::Kind::circle;
        return out;
    }
    if (text == "<CIRCLE>FRAME") {
        out.kind = ProceduralWindow::Kind::circle_frame;
        return out;
    }
    if (text == "<TRI-UP>" || text == "<TRI-UP>FRAME") {
        out.kind = ProceduralWindow::Kind::tri_up;
        return out;
    }
    if (text == "<TRI-DOWN>" || text == "<TRI-DOWN>FRAME") {
        out.kind = ProceduralWindow::Kind::tri_down;
        return out;
    }
    if (text == "<TRI-LEFT>" || text == "<TRI-LEFT>FRAME") {
        out.kind = ProceduralWindow::Kind::tri_left;
        return out;
    }
    if (text == "<TRI-RIGHT>" || text == "<TRI-RIGHT>FRAME") {
        out.kind = ProceduralWindow::Kind::tri_right;
        return out;
    }
    if (text.size() == 11 && text.substr(0, 7) == "<COLOR-" && text[10] == '>') {
        for (int i = 0; i < 3; ++i) {
            const char ch = text[7 + i];
            if (ch < '0' || ch > '9') return {};
            out.start_rgb[i] = out.end_rgb[i] = uint8_t(std::min(255, (ch - '0') * 29));
        }
        out.kind = ProceduralWindow::Kind::color;
        return out;
    }
    if (text.size() == 15 && (text.substr(0, 7) == "<GRADY-" || text.substr(0, 7) == "<GRADX-") &&
        text[10] == '-' && text[14] == '>') {
        constexpr size_t idx[6] = {7, 8, 9, 11, 12, 13};
        uint8_t vals[6]{};
        for (int i = 0; i < 6; ++i) {
            const char ch = text[idx[i]];
            if (ch < '0' || ch > '9') return {};
            vals[i] = uint8_t(std::min(255, (ch - '0') * 29));
        }
        out.kind = text[5] == 'X' ? ProceduralWindow::Kind::grad_x : ProceduralWindow::Kind::grad_y;
        out.start_rgb = {vals[0], vals[1], vals[2]};
        out.end_rgb = {vals[3], vals[4], vals[5]};
        return out;
    }
    return {};
}

namespace {
std::string trim(std::string s) {
    std::string_view view(s);
    while (view.starts_with(" ") || view.starts_with("　") || view.starts_with("\t"))
        view.remove_prefix(view.starts_with("　") ? 3 : 1);
    while (view.ends_with(" ") || view.ends_with("　") || view.ends_with("\t"))
        view.remove_suffix(view.ends_with("　") ? 3 : 1);
    return std::string(view);
}

} // namespace

std::string plain_text(const std::string& text);

namespace {
TitlePicture title_layer(const Command& command) {
    const auto id = command.args[1];
    TitlePicture picture;
    picture.id = id;
    picture.file = command.texts.front();
    picture.duration = std::max(0, command.args[2]);
    picture.anchor = (command.args[0] >> 12) & 15;
    picture.blend = (command.args[0] >> 8) & 15;
    picture.columns = std::max(1, command.args[3]);
    picture.rows = std::max(1, command.args[4]);
    picture.pattern = std::max(1, command.args[5]);
    picture.opacity = command.args[6];
    picture.x = command.args[7];
    picture.y = command.args[8];
    picture.scale = command.args[9];
    picture.scale_y = picture.scale;
    picture.angle = command.args[10];
    return picture;
}

int choice_color(const std::vector<Table>& system, int index) {
    if (system.size() <= 12 || index < 0 || size_t(index) >= system[12].numbers.size()) return -1;
    const auto& rgb = system[12].numbers[index];
    if (rgb.size() < 3) return -1;
    return (std::clamp(rgb[0], 0, 255) << 16) | (std::clamp(rgb[1], 0, 255) << 8)
           | std::clamp(rgb[2], 0, 255);
}
} // namespace

std::vector<Choice> read_choices(const std::vector<Command>& commands, size_t& index,
                                 Choice* cancel_out) {
    const auto& menu = commands[index];
    auto count = menu.texts.size();
    if (!count || menu.args.empty() || size_t(menu.args[0] & 15) != count)
        throw std::runtime_error("Invalid choice count");
    std::vector<Choice> result(count);
    std::vector<bool> seen(count);
    Choice* branch = nullptr;
    Choice cancel;
    Choice special;
    for (size_t i = index + 1; i < commands.size(); ++i) {
        const auto& c = commands[i];
        if (c.indent > menu.indent && branch) {
            branch->commands.push_back(c);
            continue;
        }
        if (c.indent != menu.indent) break;
        if (c.opcode == 421) {
            branch = &cancel; // explicit cancel block is not a numbered choice
            continue;
        }
        if (c.opcode == 402 && c.args.size() == 1) {
            // Special choice branch (Left=100, Right=101, Forced-Stop=102).
            branch = &special;
            special.commands.clear();
            continue;
        }
        if (c.opcode == 499 && std::all_of(seen.begin(), seen.end(), [](bool x){ return x; })) {
            index = i + 1;
            if (cancel_out) *cancel_out = std::move(cancel);
            return result;
        }
        // Sample menu branches are numbered from 2. Nested conditions use their own IDs.
        if (c.opcode != 401 || c.args.size() != 1 || c.args[0] < 2) break;
        auto id = static_cast<size_t>(c.args[0] - 2);
        if (id >= count || seen[id]) break;
        seen[id] = true;
        branch = &result[id];
        branch->label = trim(menu.texts[id]);
    }
    throw std::runtime_error("Invalid or incomplete choice branches");
}

Destination transfer(const fs::path& data, const Args& args) {
    if (args.size() < 4 || args[0] != -1 || args[1] < 0 || args[2] < 0 || args[3] < 0)
        throw std::runtime_error("Unsupported transfer");
    auto paths = map_paths(asset(data, "BasicData/SysDatabase.dat", ".dat"));
    const auto path = asset(data, paths.at(args[3]), ".mps");
    auto map = read_map(path);
    const auto x = uint32_t(args[1]), y = uint32_t(args[2]);
    if (x >= map.width || y >= map.height || map.layers > 16)
        throw std::runtime_error("Destination outside map bounds or layer limit");
    return {utf8(path.filename()), x, y, std::move(map), args[3]};
}

// Interpret icons only at display time. String variables may carry controls
// through several assignments before they reach a caption or a message.
std::vector<TextRun> inline_text(const std::string& text, int initial_font, int* final_font) {
    static const std::regex control(R"(\\(?:[iI]\[([0-9]{1,6})\]|font\[([0-3])\]))");
    constexpr size_t max_runs = 4096;
    std::vector<TextRun> runs;
    int font = std::clamp(initial_font, 0, 3);
    size_t start = 0;
    for (std::sregex_iterator it(text.begin(),text.end(),control), end; it != end; ++it) {
        if (runs.size() + 2 >= max_runs) break;
        const size_t at = it->position();
        if (at > start) runs.push_back({text.substr(start,at-start),-1,font});
        if ((*it)[1].matched) runs.push_back({{},std::stoi((*it)[1]),font});
        else font = std::clamp(std::stoi((*it)[2]), 0, 3);
        start = at + it->length();
    }
    if (start < text.size()) runs.push_back({text.substr(start),-1,font});
    if (final_font) *final_font = font;
    return runs;
}

fs::path icon_asset(const fs::path& data, int index) {
    if (index < 0 || index > 999999) throw std::runtime_error("Invalid icon index");
    const auto digits = std::to_string(index);
    const auto name = "BasicData/icon" + std::string(digits.size()<3 ? 3-digits.size() : 0,'0') + digits + ".png";
    auto path = picture_asset(data,name);
    if (fs::file_size(path) > 2*1024*1024) throw std::runtime_error("Invalid icon size");
    std::ifstream probe(path, std::ios::binary);
    std::array<unsigned char,8> magic{};
    constexpr unsigned char png[8] = {137,80,78,71,13,10,26,10};
    if (!probe.read(reinterpret_cast<char*>(magic.data()), std::streamsize(magic.size())) ||
        !std::equal(png, png + 8, magic.begin()))
        throw std::runtime_error("Icon is not PNG");
    const auto [w,h] = image_dimensions(path);
    if (w <= 0 || h <= 0 || w > 512 || h > 512)
        throw std::runtime_error("Invalid icon size");
    return path;
}

std::string plain_text(const std::string& text) {
    static const std::regex ruby(R"(\\r\[([^,\]]+),[^\]]*\])");
    static const std::regex style(R"(\\(?:[cf]|ax|ay|mx|my|space)\[(?:\\self\[\d+\]|\\cself\[\d+\]|-?\d+|[^\]]*)\])");
    static const std::regex align(R"(<[LR]>)");
    static const std::regex self(R"(\\self\[\d+\])");
    auto result = std::regex_replace(std::regex_replace(text, ruby, "$1"), style, "");
    result = std::regex_replace(result, align, "");
    return std::regex_replace(result, self, "");
}

void World::resolve_title_branch(Choice& choice, int index) const {
    if (choice.commands.empty()) return;
    // Only the title VM calls this. Preview each choice with independent
    // variables, so evaluating one option cannot change another option.
    World state;
    state.event_id = event_id;
    state.locals = locals;
    state.globals = globals;
    state.strings = strings;
    state.system_strings = system_strings;
    state.common_values = common_values;
    state.common_strings = common_strings;
    state.sys = sys;
    state.sys[7] = 0;
    state.sys[20] = index;
    const auto indent = choice.commands.front().indent;
    state.frames.push_back({std::move(choice.commands), 0, indent});
    std::vector<Command> selected;
    while (!state.frames.empty()) {
        auto& frame = state.frames.back();
        if (frame.pc == frame.program.size() || !frame.program[frame.pc].opcode) {
            state.finish_frame();
            continue;
        }
        const auto& cmd = frame.program[frame.pc++];
        if (state.frames.size() > max_frames) throw std::runtime_error("Excessive title nesting");
        if (cmd.opcode == 111 || cmd.opcode == 112 || cmd.opcode == 121 || cmd.opcode == 122) {
            if (!state.execute(cmd)) break;
            continue;
        }
        if (cmd.opcode == 102) break;
        selected.push_back(cmd);
        if (cmd.opcode == 210 || cmd.opcode == 174 || cmd.opcode == 175) break;
    }
    choice.commands = std::move(selected);
}

Title World::title_event(const Event& event, const std::vector<Table>& system,
                         std::vector<Common> common, std::vector<Event> siblings) {
    World vm;
    vm.place.map.events = std::move(siblings);
    vm.db.system = system;
    vm.db.common = std::move(common);
    return vm.evaluate_title(event, {});
}

void World::begin_choices() {
    // Sys3/4/8/14 are captured when command 102 opens. Parallel writes are for
    // the next menu, unlike Sys5/6 which can move an active pause cursor.
    menu_origin = {sys.at(3),sys.at(4)};
    menu_size = sys.contains(8) ? std::clamp(sys.at(8),0,256) : 0;
    menu_window = sys.at(14) != 0;
}

void World::format_choice(Choice& choice) {
    const auto expanded = expand_variables(choice.label);
    static const std::regex color(R"(^\\c\[(-?[0-9]{1,9})\])");
    std::smatch match;
    choice.color = choice_color(db.system,std::regex_search(expanded,match,color) ? std::stoi(match[1]) : 0);
    choice.label = plain_text(expanded);
}

Title World::evaluate_title(const Event& event, const Startup& startup) {
    const auto& system = db.system;
    config = startup;
    hero = startup.hero;
    sys[84] = startup.tile_size == 32 ? 1 : 0;
    sys[115] = startup.version;
    sys[116] = startup.width;
    sys[117] = startup.height;
    sys[119] = startup.base_scale();
    const Page* page = active_page(event);
    if (!page || page->trigger != 1) return {};
    title_scene = true;
    sys[13] = 1;
    event_id = event.id;
    // The startup interpreter enters this page directly. A parallel write
    // may request a rescan while its menu is open, just as on a normal map.
    automatic_pages[event.id] = size_t(page - event.pages.data());
    frames.push_back({page->commands, 0, 0});
    Title title;
    if (system.size() > 10) {
        const auto& table = system[10];
        auto image = [&](size_t row, bool animated) -> WindowImage {
            if (row >= table.strings.size() || table.strings[row].empty()) return {};
            int frames = 1;
            if (animated && row < table.numbers.size() && !table.numbers[row].empty())
                frames = std::clamp(table.numbers[row][0],1,1024);
            return {table.strings[row][0],frames};
        };
        // Type 10 stores vertically stacked pause and cursor frames. The
        // choice background is always a single nine-slice image. Treat an
        // empty three-row slot as absent so hosts can keep their fallback.
        auto pause = image(0,true), frame = image(1,false), cursor = image(2,true);
        title.window_art = {pause,frame,cursor,
                            !pause.file.empty() || !frame.file.empty() || !cursor.file.empty()};
    }
    // Reuse the map VM's frame stack, comparisons and arithmetic. Stop at the
    // first interactive choice. Deferred operations are reported to the host.
    unsigned budget = 200000, parallel_budget = 500000;
    for (;;) {
        if (frames.empty()) {
            const Page* next = active_page(event);
            if (!next || next->trigger != 1) return {};
            const size_t index = size_t(next - event.pages.data());
            if (automatic_pages[event.id] == index) return {};
            automatic_pages[event.id] = index;
            page = next;
            frames.push_back({page->commands, 0, 0});
        }
        auto& frame = frames.back();
        if (frame.pc == frame.program.size() || !frame.program[frame.pc].opcode) {
            finish_frame();
            continue;
        }
        const auto& cmd = frame.program[frame.pc];
        if (!budget-- || frames.size() > max_frames || cmd.indent != frame.indent)
            throw std::runtime_error("Invalid title control flow (budget=" + std::to_string(budget) +
                                     ", depth=" + std::to_string(frames.size()) +
                                     ", cmd.indent=" + std::to_string(cmd.indent) +
                                     ", frame.indent=" + std::to_string(frame.indent) +
                                     ", op=" + std::to_string(cmd.opcode) +
                                     ", pc=" + std::to_string(frame.pc) + ")");
        if (cmd.opcode == 123 || cmd.opcode == 101 || cmd.opcode == 130 || cmd.opcode == 220) {
            title.menu_x = sys[3];
            title.menu_y = sys[4];
            title.window = sys[14] != 0;
            title.live_menu = true;
            title.commands = page->commands;
            const int fog = sys[61];
            if (fog >= 0 && system.size() > 13 && size_t(fog) < system[13].strings.size() &&
                !system[13].strings[fog].empty() && system[13].numbers.at(fog).size() >= 3) {
                const auto& params = system[13].numbers[fog];
                auto setting = [&](int id) { return sys.contains(id) ? sys.at(id) : params[id-62]; };
                title.fog = {system[13].strings[fog][0], setting(62), setting(63), setting(64), sys[65]};
            }
            title.initial_pictures = startup_pictures;
            std::sort(title.initial_pictures.begin(), title.initial_pictures.end(),
                      [](const auto& a, const auto& b) { return a.id < b.id; });
            parallel_issues = title.parallel_issues;
            choice_frame = title_frame();
            title.continuation = std::make_shared<World>(std::move(*this));
            return title;
        }
        if (cmd.opcode == 102) {
            options = read_choices(frame.program, frame.pc);
            begin_choices();
            title.choices = options;
            for (size_t i = 0; i < title.choices.size(); ++i) {
                auto& choice = title.choices[i];
                resolve_title_branch(choice, int(i));
                format_choice(choice);
            }
            title.menu_x = sys[3];
            title.menu_y = sys[4];
            title.window = sys[14] != 0;
            title.selection = size_t(std::clamp(sys[7], 0, int(title.choices.size()) - 1));
            title.live_menu = effects.animated() || std::any_of(place.map.events.begin(),
                place.map.events.end(), [](const Event& e) {
                    return std::any_of(e.pages.begin(), e.pages.end(),
                                       [](const Page& p) { return p.trigger == 2; });
                });
            title.commands = page->commands;
            const int fog = sys[61];
            if (fog >= 0 && system.size() > 13 && size_t(fog) < system[13].strings.size() &&
                !system[13].strings[fog].empty() && system[13].numbers.at(fog).size() >= 3) {
                const auto& params = system[13].numbers[fog];
                auto setting = [&](int id) { return sys.contains(id) ? sys.at(id) : params[id-62]; };
                title.fog = {system[13].strings[fog][0], setting(62), setting(63), setting(64), sys[65]};
            }
            title.initial_pictures = startup_pictures;
            std::sort(title.initial_pictures.begin(), title.initial_pictures.end(),
                      [](const auto& a, const auto& b) { return a.id < b.id; });
            parallel_issues = title.parallel_issues;
            title.continuation = std::make_shared<World>(std::move(*this));
            return title;
        }
        ++frame.pc;
        switch (cmd.opcode) {
        case 99: case 103: break;
        case 105: case 111: case 112: case 121: case 122: case 124: case 126:
        case 170: case 171: case 172: case 176: case 177: case 178: case 179: case 210: case 212: case 213:
        case 221: case 222: case 241: case 250: case 251: case 260: case 300: case 498: case 499: {
            const auto code = cmd.opcode;
            if (!execute(cmd)) {
                std::string detail = "Unsupported startup expression " + std::to_string(code) + " args";
                for (int arg : cmd.args) detail += " " + std::to_string(arg);
                throw std::runtime_error(detail);
            }
            break;
        }
        case 151: case 290:
            effects.now = clock;
            if (!execute(cmd)) title.deferred.push_back(cmd.opcode);
            break;
        case 140:
            if (sound(cmd, system)) {
                sounds.back().frame = title.menu_frame;
                title.sounds.push_back(std::move(sounds.back()));
                sounds.pop_back();
            } else title.deferred.push_back(cmd.opcode);
            break;
        case 180: {
            if (cmd.args.size() != 1) throw std::runtime_error("Invalid startup wait");
            const int duration = std::max(0, value(cmd.args[0]));
            if (duration > 36000 - title.menu_frame) throw std::runtime_error("Startup wait exceeds limit");
            for (int i = 0; i < duration; ++i) {
                unsigned frame_budget = parallel_budget;
                parallel_frame(title.parallel_issues, frame_budget);
                for (auto& cue : sounds) {
                    cue.frame = title.menu_frame;
                    title.sounds.push_back(std::move(cue));
                }
                sounds.clear();
                clock += 1000;
                effects.now = clock;
                advance_route();
                flush_pictures();
                ++title.menu_frame;
            }
            break;
        }
        case 150:
            if (!execute(cmd)) title.deferred.push_back(cmd.opcode);
            break;
        default: title.deferred.push_back(cmd.opcode);
        }
    }
}

WindowAxis::WindowAxis(int src, int target)
    : source(src), border(std::min(src / 3, target / 2)), length(target) {
    if (source < 1 || length < 1)
        throw std::invalid_argument("Invalid window skin dimensions");
}

int WindowAxis::sample(int pixel) const {
    if (border <= 0) return int(int64_t(pixel) * source / length);
    if (pixel < border) return pixel;
    if (pixel >= length - border) return source - (length - pixel);
    return border + int(int64_t(pixel - border) * (source - 2 * border) / (length - 2 * border));
}

int TitlePicture::alpha(int frame) const {
    if (frame < start) return 0;
    const int target = std::clamp(opacity, 0, 255);
    const int elapsed = frame - start;
    if (elapsed >= duration) return fading_out ? 0 : target;
    if (fading_out) return int(int64_t(target) * (duration-elapsed) / duration);
    return int((int64_t(initial_opacity)*(duration-elapsed) + int64_t(target)*elapsed) / duration);
}

namespace { CaptionMeasurer caption_measurer; }
void set_caption_measurer(CaptionMeasurer measure) { caption_measurer=std::move(measure); }
std::array<int,2> TitlePicture::measured_size() const {
    if (!file.empty() || rows_text.empty()) return {image_width,image_height};
    if (measured_caption) return *measured_caption;
    if (caption_measurer) {
        const auto size=caption_measurer(*this);
        if (size[0]>0 && size[1]>0 && size[0]<=8192 && size[1]<=8192 &&
            int64_t(size[0])*size[1]<=2*1024*1024) {
            measured_caption=size;
            return size;
        }
    }
    // A headless host without a font rasterizer reports only its declared
    // layout, never pretends to have exact Android text metrics.
    return {caption_width,caption_height};
}

// Effect timing cross-checked against WOLF editor docs and the MIT Wolfrium
// runtime's measured legacy picture effects. Bounds are local to Yuri.
int TitlePicture::zoom_percent(int frame) const {
    if (!pivot_zoom) return 100;
    const auto& z=*pivot_zoom;
    if (z.duration<=0) return z.to;
    const int elapsed=std::clamp(frame-z.start,0,z.duration);
    return int((int64_t(z.from)*(z.duration-elapsed)+int64_t(z.to)*elapsed)/z.duration);
}
TitlePicture::Pose TitlePicture::pose(int frame) const {
    auto bound=[](int64_t v){return int(std::clamp<int64_t>(v,-1000000,1000000));};
    int64_t px=x,py=y,sx=scale,sy=scale_y;
    if (pulse && pulse->interval>0) {
        const auto& p=*pulse;
        const int64_t period=2ll*p.interval+p.rest;
        const int64_t phase=std::max<int64_t>(0,int64_t(frame)-p.start)%period;
        const int64_t share=phase<=p.interval?phase:std::max<int64_t>(0,2ll*p.interval-phase);
        sx+=int64_t(p.x)*share/p.interval;sy+=int64_t(p.y)*share/p.interval;
    }
    if(pivot_zoom) {
        const auto& z=*pivot_zoom;
        const int zoom=zoom_percent(frame);
        px=int64_t(z.x)+(px-z.x)*zoom/100;
        py=int64_t(z.y)+(py-z.y)*zoom/100;
        sx=sx*zoom/100;sy=sy*zoom/100;
    }
    px+=offset_x;py+=offset_y;
    if(shake && shake->interval>0 && shake->times>0) {
        const auto& k=*shake;
        const int64_t duration=2ll*k.interval*k.times;
        const int64_t elapsed=int64_t(frame)-k.start;
        if(elapsed>=0 && elapsed<duration) {
            int64_t swing=elapsed/(2ll*k.interval);
            int64_t q=elapsed%(2ll*k.interval)+1;
            int sign=((k.times-1-swing)&1)?-1:1;
            auto shift=[&](int a){
                const int64_t n=std::abs(int64_t(a));
                const auto d=q<=k.interval?(n*q+k.interval-1)/k.interval:n*(2ll*k.interval-q)/k.interval;
                return sign*(a<0?-d:d);
            };
            px+=shift(k.x);py+=shift(k.y);
        }
    }
    int shown=pattern;
    if(auto_pattern && auto_pattern->interval>0 && frame>=auto_pattern->start) {
        const auto& a=*auto_pattern;
        const int64_t span=std::abs(int64_t(a.last)-a.first)+1;
        const int64_t step=(int64_t(frame)-a.start)/a.interval;
        int64_t offset=0;
        if(a.mode==8) offset=std::min(step,span-1);
        else if(a.mode==10 && span>1) {
            const int64_t period=2*(span-1);offset=step%period;if(offset>=span)offset=period-offset;
        } else offset=step%span;
        shown=int(a.first+(a.last>=a.first?offset:-offset));
    }
    return {bound(px),bound(py),bound(sx),bound(sy),shown};
}

std::array<std::array<int,2>,4> TitlePicture::transformed_corners(int frame) const {
    auto p=corners;
    int64_t cx=0,cy=0;
    for(const auto& c:p){cx+=c[0];cy+=c[1];}
    cx/=4;cy/=4;
    const auto position=pose(frame);
    const int zoom=zoom_percent(frame);
    for(auto& c:p) {
        c[0]=int(std::clamp<int64_t>(int64_t(position.x)+(int64_t(c[0])-cx)*zoom/100,-1000000,1000000));
        c[1]=int(std::clamp<int64_t>(int64_t(position.y)+(int64_t(c[1])-cy)*zoom/100,-1000000,1000000));
    }
    return p;
}

std::array<int,3> TitlePicture::effective_tone(int frame) const {
    auto result = tone;
    for (size_t c = 0; c < 3; ++c) {
        int addition = color_add[c];
        if (flash_color) {
            const auto& flash = *flash_color;
            const int remaining = std::clamp(flash.start + flash.duration - frame,0,flash.duration);
            if (flash.duration > 0) addition += flash.delta[c] * remaining / flash.duration;
        }
        if (blink) {
            const int period = std::max(1,blink->duration);
            const int elapsed=std::max(0,frame-blink->start)+1;
            const int share=blink->repeating_flash ? period-elapsed%period :
                std::abs(elapsed%(2*period)-period);
            addition += blink->delta[c]*share/period;
        }
        result[c] = std::clamp(result[c]+addition,0,200);
    }
    return result;
}

bool TitlePicture::color_animated(int frame) const {
    return tint.has_value() || color_add_animation.has_value() || blink.has_value() ||
           (flash_color && frame-flash_color->start < flash_color->duration) ||
           (shake && int64_t(frame)-shake->start < 2ll*shake->interval*shake->times) ||
           (pivot_zoom && frame-pivot_zoom->start < pivot_zoom->duration) ||
           (pulse && pulse->interval>0) ||
           (auto_pattern && (auto_pattern->mode!=8 || int64_t(frame)-auto_pattern->start <
               int64_t(auto_pattern->interval)*(std::abs(int64_t(auto_pattern->last)-auto_pattern->first)+1)));
}

void World::flush_pictures() {
    const int now = title_frame();
    for (auto& layer : startup_pictures) {
        if (layer.tint) {
            const auto& tint = *layer.tint;
            const int elapsed = std::clamp(now-tint.start,0,tint.duration);
            for (size_t c = 0; c < 3; ++c)
                layer.tone[c] = tint.from[c] + (tint.to[c]-tint.from[c])*elapsed/tint.duration;
            if (elapsed == tint.duration) layer.tint.reset();
        }
        if (layer.color_add_animation) {
            const auto& effect = *layer.color_add_animation;
            const int elapsed = std::clamp(now-effect.start,0,effect.duration);
            for (size_t c = 0; c < 3; ++c)
                layer.color_add[c] = effect.from[c] + (effect.to[c]-effect.from[c])*elapsed/effect.duration;
            if (elapsed == effect.duration) layer.color_add_animation.reset();
        }
        if (layer.flash_color && now-layer.flash_color->start >= layer.flash_color->duration)
            layer.flash_color.reset();
        if (layer.shift) {
            const auto& sh = *layer.shift;
            const int elapsed = std::clamp(now - sh.start, 0, sh.duration);
            auto lerp = [&](int from, int to) {
                return int((int64_t(from) * (sh.duration - elapsed) + int64_t(to) * elapsed) / sh.duration);
            };
            layer.offset_x = lerp(sh.from_x, sh.to_x);
            layer.offset_y = lerp(sh.from_y, sh.to_y);
            if (elapsed == sh.duration) layer.shift.reset();
        }
        if (layer.zoom) {
            const auto& z = *layer.zoom;
            const int elapsed = std::clamp(now - z.start, 0, z.duration);
            auto lerp = [&](int from, int to) {
                return int((int64_t(from) * (z.duration - elapsed) + int64_t(to) * elapsed) / z.duration);
            };
            layer.scale = lerp(z.from_x, z.to_x);
            layer.scale_y = lerp(z.from_y, z.to_y);
            if (elapsed == z.duration) layer.zoom.reset();
        }
        if (!layer.slide) continue;
        const auto& s = *layer.slide;
        const int elapsed = std::clamp(now-s.start,0,s.duration);
        auto lerp = [&](int from, int to) {
            return int((int64_t(from)*(s.duration-elapsed) + int64_t(to)*elapsed)/s.duration);
        };
        layer.x = lerp(s.from_x,s.to_x);
        layer.y = lerp(s.from_y,s.to_y);
        if (elapsed == s.duration) layer.slide.reset();
    }
    while (!picture_queue.empty() && picture_queue.begin()->first <= now) {
        auto item = picture_queue.extract(picture_queue.begin());
        auto& change = item.mapped();
        const int start = item.key();
        if (change.show) {
            std::erase_if(startup_pictures, [&](const auto& p){ return p.id == change.first; });
            auto pos = std::lower_bound(startup_pictures.begin(), startup_pictures.end(), change.first,
                                        [](const auto& p, int id){ return p.id < id; });
            startup_pictures.insert(pos, std::move(*change.show));
        } else {
            for (auto& layer : startup_pictures) {
                if (layer.id < change.first || layer.id > change.last) continue;
                if (change.pattern) layer.pattern = *change.pattern;
                if (change.blend) layer.blend = *change.blend;
                if (change.angle) layer.angle = *change.angle;
                if (change.scale) {
                    constexpr int unchanged = -1000000;
                    const int sx = change.scale->x == unchanged ? layer.scale : change.scale->x;
                    const int sy = change.scale->y == unchanged ? layer.scale_y : change.scale->y;
                    if (change.duration) {
                        layer.zoom = TitlePicture::Zoom{start, change.duration, layer.scale, layer.scale_y, sx, sy};
                    } else {
                        layer.zoom.reset();
                        layer.scale = sx;
                        layer.scale_y = sy;
                    }
                }
                if (change.tone) {
                    if (change.duration)
                        layer.tint = TitlePicture::Tint{start,change.duration,layer.tone,*change.tone};
                    else {
                        layer.tint.reset();
                        layer.tone = *change.tone;
                    }
                }
                if (change.position) {
                    const auto [px, py] = *change.position;
                    const int x = change.relative_pos ? layer.x + px : px;
                    const int y = change.relative_pos ? layer.y + py : py;
                    if (change.duration) {
                        layer.slide = TitlePicture::Slide{start,change.duration,layer.x,layer.y,x,y};
                    } else {
                        layer.slide.reset();
                        layer.x = x;
                        layer.y = y;
                    }
                }
                if (!change.erase && !change.opacity) continue;
                const auto alpha = layer.alpha(start);
                layer.initial_opacity = alpha;
                layer.opacity = change.opacity.value_or(alpha);
                layer.fading_out = !change.opacity.has_value();
                layer.start = start;
                layer.duration = change.duration;
            }
        }
    }
    std::erase_if(startup_pictures, [&](const auto& p){
        return p.fading_out && now - p.start >= p.duration;
    });
}

namespace {
// Resolve line-level controls in logical pixels. Hosts measure the glyphs
// with their own fonts, then align them inside the requested minimum width.
bool layout_caption(TitlePicture& layer, std::string source, const Startup& config,
                    const std::vector<Table>& system) {
    if (source.size() > 65536) return false;
    const int scale = config.base_scale();
    std::erase(source, '\r');
    if (source.ends_with('\n')) source.pop_back();
    static const std::regex control(
        R"(<([LCR])>|\\(A[+-]|[EN])|\\(f|c|m|space|-|ax|ay|mx|my)\[(-?\d{1,6})\])");
    TitlePicture::CaptionRow row;
    row.size = std::clamp(config.height ? config.height/24 : 10,1,256);
    int next_y = 0, gap = -1, color = 0xffffff, current_font = 0;
    for (size_t begin = 0; begin <= source.size();) {
        if (layer.rows_text.size() >= 256) return false;
        const size_t end = source.find('\n',begin);
        const auto line = source.substr(begin,end-begin);
        row.x = 0;
        row.color = color;
        row.text.clear();
        int y = next_y, dy = 0, line_size = 0;
        size_t pos = 0;
        for (std::sregex_iterator it(line.begin(),line.end(),control), last; it != last; ++it) {
            const auto& m = *it;
            row.text.append(line,pos,m.position()-pos);
            pos = m.position()+m.length();
            if (m[3] == "c") {
                const int rgb = choice_color(system,std::stoi(m[4]));
                if (rgb >= 0) color = rgb;
                // A trailing reset affects the following row.
                if (row.text.find_first_not_of(" \t") == std::string::npos) row.color = color;
                continue;
            }
            // A trailing absolute pen position sets the width used by a
            // subsequent right-aligned value on the same baseline.
            if (!row.text.empty()) {
                if (m[3] == "ax")
                    layer.caption_width = std::max(layer.caption_width,std::stoi(m[4])/scale);
                continue;
            }
            if (m[1].matched) row.align = m[1]=="C" ? 1 : m[1]=="R" ? 2 : 0;
            else if (m[2].matched) {
                if (m[2]=="A+" || m[2]=="A-") row.smooth = m[2]=="A+";
                else row.outline = m[2]=="E";
            } else {
                const int n = std::stoi(m[4]);
                if (n < -8192 || n > 8192) return false;
                if (m[3]=="f") row.size = std::clamp(n,1,256);
                if (m[3]=="m") line_size = std::clamp(n,0,256);
                if (m[3]=="space") gap = n;
                if (m[3]=="-") row.spacing = std::clamp(-n,-256,256);
                // Absolute pen coordinates are in display pixels.
                if (m[3]=="ax") row.x = n/scale;
                if (m[3]=="ay") y = n/scale;
                if (m[3]=="mx") row.x += n;
                if (m[3]=="my") dy += n;
            }
        }
        row.text.append(line,pos);
        row.runs = inline_text(plain_text(row.text), current_font, &current_font);
        row.text.clear();
        for (const auto& run : row.runs) row.text += run.text;
        const int height = std::max(row.size,line_size);
        row.y = y + dy + height - row.size;
        if (std::abs(row.x)>8192 || std::abs(row.y)>8192 || layer.caption_width>8192) return false;
        if (layer.rows_text.empty()) {
            layer.font_size = row.size;
            layer.centered = row.align == 1;
            layer.outline = row.outline;
        } else layer.text += '\n';
        layer.text += row.text;
        layer.rows_text.push_back(row);
        layer.caption_height = std::max(layer.caption_height,row.y+row.size);
        next_y = y + height + (gap < 0 ? row.size/6 : gap);
        if (end == std::string::npos) break;
        begin = end+1;
    }
    return true;
}
} // namespace

bool World::title_picture(const Command& cmd) {
    const auto& a = cmd.args;
    if (a.size() < 2) return false;
    const int id = value(a[1]);
    const int action = a[0] & 15;
    const bool range = (a[0] & 0x1000000) != 0;
    const int zoom_mode = (a[0] >> 20) & 15;
    // Show, Erase and Cancel may carry the relative-position bit (0x10000).
    const int allowed = 0x0771ffff;
    if (action != 1 && (a[0] & ~allowed)) return false;
    if (action == 3) {
        if (a.size() != (range ? 3u : 2u)) return false;
        int first = id, last = range ? value(a[2]) : id;
        if (last < first) std::swap(first, last);
        // Only remove the intersecting IDs of a delayed range command.
        size_t splits = 0;
        for (const auto& [when, request] : picture_queue)
            if (request.first < first && request.last > last) ++splits;
        if (picture_queue.size() + splits > 2048) return false;
        for (auto it = picture_queue.begin(); it != picture_queue.end();) {
            auto& pending = it->second;
            if (pending.last < first || pending.first > last) { ++it; continue; }
            if (pending.first < first) {
                if (pending.last > last) {
                    auto right = pending;
                    right.first = last+1;
                    picture_queue.emplace_hint(std::next(it),it->first,std::move(right));
                }
                pending.last = first-1;
            } else if (pending.last > last) pending.first = last+1;
            else { it = picture_queue.erase(it); continue; }
            ++it;
        }
        return true;
    }
    if (a.size() < 3 || picture_queue.size() >= 2048) return false;
    const int duration = value(a[2]);
    if (duration < 0 || duration > 360000) return false;
    PictureChange change{id, id, duration, {}, {}};
    int delay = 0;
    // Show and Move share the tone and delay fields. Older data packs
    // percentages into the low three bytes, newer data can reference variables.
    std::optional<std::array<int,3>> tone;
    if ((action == 0 || action == 1) && a.size() >= 13) {
        if (a[12] == 0x2000000) {
            if (a.size() < 18) return false;
            std::array<int,3> rgb{};
            for (int i = 0; i < 3; ++i)
                rgb[i] = std::clamp(value(a[15+i]), 0, 200);
            tone = rgb;
        } else if (uint32_t(a[12]) < 0x1000000) {
            std::array<int,3> rgb{a[12]&255, (a[12]>>8)&255, (a[12]>>16)&255};
            if (std::any_of(rgb.begin(),rgb.end(),[](int c) { return c > 200; })) return false;
            tone = rgb;
        } else if (a[12] != 0x1000000) return false;
        if (a.size() >= 14) delay = value(a[13]);
    }
    constexpr int unchanged = -1000000;
    if (action == 1) {
        // A position-only move must not restart an in-progress opacity fade.
        constexpr int relative = 1<<16;
        // Origin and display-type bits belong to creation; Move ignores them.
        const bool extended = (a[0] & 0x04000000) != 0;
        const size_t max_args = extended ? 25 : 19;
        if ((a[0] & ~(0x1700000|relative|0xfff0|0x06000000)) != 1 || zoom_mode > 4 ||
            a.size() < 11 || a.size() > max_args ||
            (extended && a.size() != 25) ||
            (zoom_mode == 3 && a.size() != (extended ? 25 : 19)) ||
            (range && a.size() < 15) ||
            a[3] || a[4] || (a.size() >= 12 && a[11])) return false;
        const int blend = (a[0] >> 8) & 15;
        // As with Show, Move may select normal, additive, subtractive or multiply.
        if (blend >= 0 && blend <= 3) change.blend = blend;
        else if (blend != 15) return false;
        if (a[5] != unchanged) {
            const int pattern = value(a[5]);
            if (pattern < 1) return false;
            change.pattern = pattern;
        }
        if (a[10] != unchanged) change.angle = value(a[10]);
        if (zoom_mode == 4) {
            if (a[9] != unchanged) return false;
        } else if (zoom_mode == 0) {
            if (a[9] != unchanged) { const int s = value(a[9]); change.scale = Point{s, s}; }
        } else if (zoom_mode == 1) {
            if (a[9] != unchanged) change.scale = Point{unchanged, value(a[9])};
        } else if (zoom_mode == 2) {
            if (a[9] != unchanged) change.scale = Point{value(a[9]), unchanged};
        } else if (zoom_mode == 3) {
            const int sx = a[9] == unchanged ? unchanged : value(a[9]);
            const int sy = a[18] == unchanged ? unchanged : value(a[18]);
            if (sx != unchanged || sy != unchanged) change.scale = Point{sx, sy};
        }
        change.tone = tone;
        if (a[0] & relative) {
            const int dx = value(a[7]), dy = value(a[8]);
            if (dx || dy) {
                change.position = Point{dx, dy};
                change.relative_pos = true;
            }
        } else change.position = Point{value(a[7]),value(a[8])};
        if (a[6] != unchanged) {
            // Game.exe clamps variable-driven picture opacity to the 0..255 range.
            change.opacity = std::clamp(value(a[6]), 0, 255);
        }
        // A zero relative displacement with every other field set to
        // "unchanged" is valid. It leaves pending fades and slides intact.
        if (range) change.last = value(a[14]);
        else if (a.size() >= 15 && a[14]) return false;
        if (change.last < change.first) std::swap(change.first, change.last);
    } else if (action == 2) {
        change.erase = true;
        if (range ? a.size() != 6 : (a.size() != 3 && a.size() != 4 && a.size() != 5)) return false;
        if (a.size() >= 4) delay = value(a[3]);
        if (range) change.last = value(a[5]);
        if (change.last < change.first) std::swap(change.first, change.last);
    } else if (action == 0 && !range && zoom_mode <= 4) {
        const int type = (a[0] >> 4) & 15;
        if (startup_pictures.size() >= 4096) return false;
        const bool indirect = type == 1 || type == 4;
        const bool extended = (a[0] & 0x04000000) != 0;
        if (indirect) {
            if (a.size() < 12 || a.size() > (extended ? 25 : 19) || !string_variable(a[11]))
                return false;
        } else if ((type != 0 && type != 2 && type != 3) || cmd.texts.size() != 1 ||
                   a.size() < 11 || a.size() > (extended ? 25 : 19)) return false;
        if (extended && a.size() != 25) return false;
        if (zoom_mode == 3 && a.size() != (extended ? 25 : 19)) return false;
        if (a.size() >= 13 && !indirect && a[11]) return false;
        if (a.size() >= 15 && a[14]) return false;
        auto args = cmd;
        if (indirect) args.texts = {*string_variable(a[11])};
        for (size_t i = 1; i <= 10; ++i)
            args.args[i] = (a[i] == unchanged && (i == 5 || i == 6 || i == 9 || i == 10)) ? unchanged : value(a[i]);
        auto layer = title_layer(args);
        const TitlePicture* existing = nullptr;
        for (const auto& prev : startup_pictures) {
            if (prev.id == id) { existing = &prev; break; }
        }
        if (a[0] & (1 << 16)) {
            if (existing) {
                layer.x += existing->x;
                layer.y += existing->y;
                layer.offset_x = existing->offset_x;
                layer.offset_y = existing->offset_y;
            }
        }
        if (args.args[5] == unchanged) layer.pattern = existing ? existing->pattern : 1;
        if (args.args[6] == unchanged) layer.opacity = existing ? existing->opacity : 255;
        if (layer.angle == unchanged) layer.angle = existing ? existing->angle : 0;
        if (zoom_mode == 0) {
            const int s = args.args[9] == unchanged ? (existing ? existing->scale : 100) : args.args[9];
            layer.scale = layer.scale_y = s;
        } else if (zoom_mode == 1) {
            layer.scale = existing ? existing->scale : 100;
            layer.scale_y = args.args[9] == unchanged ? (existing ? existing->scale_y : 100) : args.args[9];
        } else if (zoom_mode == 2) {
            layer.scale = args.args[9] == unchanged ? (existing ? existing->scale : 100) : args.args[9];
            layer.scale_y = existing ? existing->scale_y : 100;
        } else if (zoom_mode == 3) {
            layer.scale = args.args[9] == unchanged ? (existing ? existing->scale : 100) : args.args[9];
            layer.scale_y = a[18] == unchanged ? (existing ? existing->scale_y : 100) : value(a[18]);
        } else {
            layer.scale = existing ? existing->scale : 100;
            layer.scale_y = existing ? existing->scale_y : 100;
        }
        if (tone) layer.tone = *tone;
        if (extended) {
            // Extended Show/Move commands carry the other three corners of a
            // free-transform picture after the normal fields.
            layer.free_transform = true;
            // The 19th value (index 18) is independent Y zoom; the
            // remaining six are TR, BL, BR. The first pair is TL.
            layer.corners = {{{args.args[7],args.args[8]},
                              {value(a[19]), value(a[20])},
                              {value(a[21]), value(a[22])},
                              {value(a[23]), value(a[24])}}};
            if ((a[0] & (1<<16)) && existing)
                for(size_t i=0;i<4;++i)for(size_t axis=0;axis<2;++axis){
                    const int64_t base=existing->free_transform ? existing->corners[i][axis] :
                        (axis==0?existing->x:existing->y);
                    const int64_t result=base+layer.corners[i][axis];
                    if(result < -1000000 || result > 1000000) return false;
                    layer.corners[i][axis]=int(result);
                }
            int64_t x=0,y=0;
            for(const auto& c:layer.corners){
                if(std::abs(int64_t(c[0]))>1000000 || std::abs(int64_t(c[1]))>1000000)return false;
                x+=c[0];y+=c[1];
            }
            layer.x=int(x/4);layer.y=int(y/4);
        }
        if (layer.blend == 15) layer.blend = existing ? existing->blend : 0; // WodiLib SamePrintType
        layer.linked = (a[0] & 0x2000000) != 0;
        if (layer.linked) {
            const auto camera = camera_origin();
            layer.x += camera.x;
            layer.y += camera.y;
        }
        if (layer.anchor > 4 || layer.blend > 3 ||
            (layer.angle && (type == 3 || type == 4)) ||
            (layer.blend == 3 && type == 2)) return false;
        if (type == 3 || type == 4) {
            int w = args.args[3], h = args.args[4];
            // A simple window always has one pattern. WOLF's "same
            // value" sentinel is valid for an undivided window on Show.
            if ((args.args[5] != 1 && args.args[5] != unchanged) || layer.file.empty()) return false;
            layer.pattern = 1;
            // Legacy projects sometimes append a full-width closing
            // parenthesis to the documented FRAME shape marker. Canonicalize
            // that single verified punctuation suffix for known shapes only;
            // never truncate arbitrary text or file paths.
            if (config.version > 0 && config.version < 323 && layer.file.ends_with("）")) {
                auto marker=layer.file.substr(0,layer.file.size()-std::string_view("）").size());
                if (marker.ends_with("FRAME") && parse_procedural_window(marker).kind != ProceduralWindow::Kind::none)
                    layer.file=std::move(marker);
            }
            const auto proc = layer.file.front() == '<' ? parse_procedural_window(layer.file) : ProceduralWindow{};
            if (layer.file.front() == '<' && proc.kind == ProceduralWindow::Kind::none) return false;
            if (proc.kind == ProceduralWindow::Kind::line) {
                if (std::abs(w) > 16000 || std::abs(h) > 16000) return false;
                if (w < 0) { layer.x += w; w = -w; }
                if (h < 0) { layer.y += h; h = -h; }
                w = std::max(1, w);
                h = std::max(1, h);
            } else {
                if (w < -16000 || h < -16000 || w > 16000 || h > 16000) return false;
                w = std::max(0, w);
                h = std::max(0, h);
                if (int64_t(w) * h > 16000000) return false;
            }
            layer.window_width = w;
            layer.window_height = h;
            layer.simple_window = true;
            layer.image_width = w;
            layer.image_height = h;
            layer.columns = layer.rows = 1;
        } else if (type == 2) {
            if (!layout_caption(layer,expand_variables(layer.file),config,db.system))
                return false;
            layer.file.clear();
        } else if (!data.empty() && !layer.file.empty()) {
            layer.file = expand_variables(std::move(layer.file));
            try {
                const auto [iw, ih] = image_dimensions(picture_asset(data, layer.file));
                if (iw > 0 && ih > 0) {
                    layer.image_width = iw / layer.columns;
                    layer.image_height = ih / layer.rows;
                }
            } catch (const std::exception&) {
            }
        }
        change.show = std::move(layer);
    } else return false;
    if (delay < 0 || delay > 360000) return false;
    const int at = title_frame() + delay;
    if (change.show) change.show->start = at;
    picture_queue.emplace(at, std::move(change));
    flush_pictures();
    return true;
}

void World::update_menu(const Title& title, std::unique_ptr<World>& menu,
                        size_t index, int elapsed) {
    if (!title.live_menu || elapsed < 0) return;
    if (!title.continuation || index >= title.choices.size())
        throw std::invalid_argument("Invalid live menu");
    if (!menu) {
        menu = std::make_unique<World>(*title.continuation);
        menu->choice_frame = menu->title_frame();
    }
    menu->selection = index;
    menu->advance_title(elapsed);
}

World World::choose_title(const Title& title, size_t index, int menu_elapsed,
                          std::unique_ptr<World> menu) {
    if (!title.continuation || index >= title.choices.size())
        throw std::invalid_argument("Invalid title selection");
    if (menu_elapsed < 0 || menu_elapsed > 100000000)
        throw std::invalid_argument("Invalid menu time");
    update_menu(title,menu,index,menu_elapsed);
    World vm = menu ? std::move(*menu) : *title.continuation;
    if (!menu) {
        for (auto& layer : vm.startup_pictures) layer.start -= menu_elapsed;
    }
    vm.choice_frame = vm.title_frame();
    vm.selection = index;
    vm.interact();
    return vm;
}

std::optional<ScriptIssue> World::issue() const {
    if (unsupported && route_issue) return route_issue;
    if (!unsupported || frames.empty()) return {};
    const auto& frame = frames.back();
    uint32_t owner = event_id;
    for (auto it = frames.rbegin(); it != frames.rend(); ++it) {
        if (it->caller_event) break;
        if (it->call) { owner = it->call->id; break; }
    }
    size_t pc = frame.pc;
    if (pc && frame.program[pc-1].opcode == unsupported) --pc;
    if (pc >= frame.program.size()) return ScriptIssue{owner,pc,unsupported,{}};
    const auto& cmd = frame.program[pc];
    return ScriptIssue{owner,cmd.source_index.value_or(pc),unsupported,cmd.args};
}

Title World::evaluate_parallel_title(const Startup& startup) {
    const auto& system = db.system;
    config = startup;
    hero = startup.hero;
    sys[84] = startup.tile_size == 32 ? 1 : 0;
    sys[115] = startup.version;
    sys[116] = startup.width;
    sys[117] = startup.height;
    sys[119] = startup.base_scale();
    title_scene = true;
    parallel_title = true;
    sys[13] = 1;
    Title title;
    if (system.size() > 10) {
        const auto& table = system[10];
        auto image = [&](size_t row, bool animated) -> WindowImage {
            if (row >= table.strings.size() || table.strings[row].empty()) return {};
            int frames = 1;
            if (animated && row < table.numbers.size() && !table.numbers[row].empty())
                frames = std::clamp(table.numbers[row][0],1,1024);
            return {table.strings[row][0],frames};
        };
        auto pause = image(0,true), frame = image(1,false), cursor = image(2,true);
        title.window_art = {pause,frame,cursor,
                            !pause.file.empty() || !frame.file.empty() || !cursor.file.empty()};
    }
    const int fog = sys[61];
    if (fog >= 0 && system.size() > 13 && size_t(fog) < system[13].strings.size() &&
        !system[13].strings[fog].empty() && system[13].numbers.at(fog).size() >= 3) {
        const auto& params = system[13].numbers[fog];
        auto setting = [&](int id) { return sys.contains(id) ? sys.at(id) : params[id-62]; };
        title.fog = {system[13].strings[fog][0], setting(62), setting(63), setting(64), sys[65]};
    }
    unsigned budget = 500000;
    bool ready = false;
    for (int frame = 0; frame < 900; ++frame) {
        parallel_frame(title.parallel_issues, budget);
        for (auto& cue : sounds) {
            cue.frame = title.menu_frame;
            title.sounds.push_back(std::move(cue));
        }
        sounds.clear();
        bool waiting = false, busy = false, active = false;
        auto inspect = [&](const Parallel& task) {
            if (task.key_wait) waiting = true;
            if (!task.stack.empty()) active = true;
            if (!task.stack.empty() && task.wake <= clock) busy = true;
        };
        for (const auto& [id, task] : parallel) inspect(task);
        for (const auto& [id, task] : map_tasks) inspect(task);
        if (waiting || (active && !busy && !startup_pictures.empty())) {
            ready = true;
            break;
        }
        clock += 1000;
        effects.now = clock;
        advance_route();
        flush_pictures();
        ++title.menu_frame;
    }
    if (!ready) return {};
    title.menu_x = sys[3];
    title.menu_y = sys[4];
    title.window = sys[14] != 0;
    title.initial_pictures = startup_pictures;
    std::sort(title.initial_pictures.begin(), title.initial_pictures.end(),
              [](const auto& a, const auto& b) { return a.id < b.id; });
    parallel_issues = title.parallel_issues;
    choice_frame = title_frame();
    title.continuation = std::make_shared<World>(std::move(*this));
    return title;
}

void World::advance_title(int elapsed, int key) {
    if (choice_frame < 0 || elapsed < 0 || elapsed > 100000000)
        throw std::invalid_argument("Invalid title time");
    const int target = choice_frame + elapsed;
    unsigned budget = 500000;
    auto pulse_parallel = [&] {
        const int pulse = queued_key;
        queued_key = 0;
        input_key = pulse;
        parallel_frame(parallel_issues, budget);
        input_key = 0;
    };
    auto start_next_title_page = [&] {
        if (!title_scene || parallel_title || !frames.empty()) return false;
        for (const auto& candidate : place.map.events) {
            const auto* next = active_page(candidate);
            if (!next || next->trigger != 1) {
                automatic_pages.erase(candidate.id);
                continue;
            }
            const size_t index = size_t(next - candidate.pages.data());
            auto prior = automatic_pages.find(candidate.id);
            if (prior != automatic_pages.end() && prior->second == index) continue;
            automatic_pages[candidate.id] = index;
            event_id = candidate.id;
            speaker = candidate.name;
            frames.push_back({next->commands, 0, 0});
            return true;
        }
        return false;
    };
    auto wake_title_page = [&] {
        if (!title_scene || parallel_title) return;
        start_next_title_page();
        if (frames.empty()) {
            pulse_parallel();
            start_next_title_page();
        }
    };
    wake_title_page();
    if (!parallel_title && !stopped() && !unsupported && !wake && !awaiting_key() &&
        !awaiting_text() && message.empty() && options.empty() && !frames.empty()) {
        input_key = key > 0 ? key : 0;
        run_commands(budget);
        input_key = 0;
    }
    wake_title_page();
    while (!stopped() && !unsupported && (talking() || on_map() || parallel_title) &&
           title_frame() < target) {
        if (!budget) throw std::runtime_error("Title frame limit exceeded");
        --budget;
        int auto_key = 0;
        if (auto_basic_next) {
            const uint8_t bits = auto_basic_next;
            auto_basic_next = 0;
            if (bits & 1) auto_key = 10;
            else if (bits & 2) auto_key = 11;
            else if (bits & 4) auto_key = 12;
            else if (bits & 16) auto_key = 2;
            else if (bits & 32) auto_key = 4;
            else if (bits & 64) auto_key = 6;
            else if (bits & 128) auto_key = 8;
            if (auto_key) queued_key = auto_key;
        }
        const bool showing = !message.empty();
        pulse_parallel();
        const bool interrupted = showing && message.empty();
        clock += 1000;
        effects.now = clock;
        advance_route();
        flush_pictures();
        if (!unsupported && poll_pointer_key_wait(budget)) {}
        if (!unsupported && (interrupted || (wake && clock >= wake))) {
            // A confirm aimed at the interrupted message cannot also close
            // its replacement on this frame.
            if (interrupted && title_frame() == target && key == 10) key = 0;
            wake = 0;
            input_key = (title_frame() == target && key > 0) ? key : 0;
            run_commands(budget);
            input_key = 0;
        } else if (!unsupported && !talking() && (check_automatic || reserved_common || !reserved_events.empty())) {
            run_commands(budget);
        }
        if (auto_key && !stopped() && !unsupported) {
            if (awaiting_key()) press(auto_key);
            else if (!message.empty() && auto_key == 10) interact();
            else if (!options.empty()) {
                if (auto_key == 2 || auto_key == 8)
                    selection = (selection + (auto_key == 2 ? 1 : options.size()-1)) % options.size();
                else if (auto_key == 10) interact();
                else if (auto_key == 11) cancel_choice();
            } else if (on_map() && !talking() && can_walk()) {
                if (auto_key == 2) step(Facing::down);
                else if (auto_key == 4) step(Facing::left);
                else if (auto_key == 6) step(Facing::right);
                else if (auto_key == 8) step(Facing::up);
            }
        }
        wake_title_page();
    }
    wake_title_page();
    if (stopped()) return;
    // A key-waiting parallel task may promote a new foreground dialogue or
    // choice during pulse_parallel(). Preserve it until the next player input.
    if (parallel_title) {
        if (key > 0) queued_key = key;
        if (queued_key) pulse_parallel();
        if (!unsupported && !talking() && (check_automatic || reserved_common || !reserved_events.empty()))
            run_commands(budget);
        return;
    }
    if (!unsupported && !talking() && on_map() && (queued_key || reserved_common || !reserved_events.empty())) {
        if (queued_key) pulse_parallel();
        if (!talking() && (check_automatic || reserved_common || !reserved_events.empty())) run_commands(budget);
    }
    if (stopped() || unsupported || !key) return;
    if (!talking()) {
        if (on_map()) {
            queued_key = key;
            pulse_parallel();
            if (!unsupported && !talking() && (check_automatic || reserved_common || !reserved_events.empty())) run_commands(budget);
        }
        return;
    }
    if (awaiting_key()) press(key);
    else if (!message.empty() && key == 10) interact();
    else if (!options.empty()) {
        if (key == 2 || key == 8)
            selection = (selection + (key == 2 ? 1 : options.size()-1)) % options.size();
        if (key == 10) interact();
        if (key == 11) cancel_choice();
    }
    wake_title_page();
}

Title read_title(const fs::path& data, const fs::path& saves) {
    World vm;
    vm.save_dir = saves;
    vm.data = data;
    return vm.load_title();
}

Title World::restart_title() && {
    if (!title_requested) throw std::logic_error("No pending return to title");
    // Startup events may consult a system save before drawing their first menu.
    // Pass only the save store and session counters into a fresh interpreter.
    World next;
    next.data = data;
    next.save_dir = save_dir;
    next.slots = std::move(slots);
    next.games_saved = games_saved;
    next.games_loaded = games_loaded;
    return next.load_title();
}

Title World::load_title() {
    db = GameData(data);
    const auto startup = read_startup(data, db.system);
    // Transfers use the resolved filename as the map self-variable key.
    const auto path = asset(data, startup.map, ".mps");
    place.name = utf8(path.filename());
    place.map_id = startup.map_id;
    player = {startup.x, startup.y};
    place.map = read_map(path);
    const auto& map = place.map;
    set = read_tileset(data, map.tileset);
    if (uint32_t(startup.x) >= map.width || uint32_t(startup.y) >= map.height)
        throw std::runtime_error("Startup position outside map");
    for (const auto& event : map.events) {
        auto title = evaluate_title(event, startup);
        if (title.choices.empty() && !title.continuation) continue;
        title.startup = startup;
        if (!title.initial_pictures.empty() && !title.initial_pictures.front().file.empty() &&
            !title.initial_pictures.front().file.starts_with('<'))
            title.image = picture_asset(title.continuation->data, title.initial_pictures.front().file);
        return title;
    }
    auto parallel = evaluate_parallel_title(startup);
    if (parallel.continuation) {
        parallel.startup = startup;
        if (!parallel.initial_pictures.empty() && !parallel.initial_pictures.front().file.empty() &&
            !parallel.initial_pictures.front().file.starts_with('<'))
            parallel.image = picture_asset(parallel.continuation->data,
                                           parallel.initial_pictures.front().file);
        return parallel;
    }
    throw std::runtime_error("No supported automatic title event on " + startup.map);
}

Branch preview_branch(const fs::path& data, const Choice& choice) {
    Branch output;
    // Title choices have already been filtered against the startup variables.
    for (const auto& c : choice.commands) {
        switch (c.opcode) {
        case 130: output.target = transfer(data, c.args); break;
        case 101:
            if (!c.texts.empty()) output.messages.push_back(plain_text(c.texts.front()));
            break;
        case 210: output.common_call = c.args; return output;
        case 175: output.quit = true; return output;
        }
    }
    return output;
}
} // namespace wolf
