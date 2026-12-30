#pragma once

#include "wolf.hpp"
#include "archive_io_path.hpp"
#include <fstream>
#include <limits>
#include <random>
#include <stdexcept>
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
// Desktop command line tools run one game per process. Keep extracted assets
// alive until SDL and all resource readers have released them.
class DesktopData {
    fs::path scratch;
    fs::path directory;
    void cleanup() noexcept {
        if (scratch.empty()) return;
        std::error_code ec;
        try { fs::remove_all(archive_io_path(scratch), ec); } catch (...) {}
    }
    void open(const fs::path& game) {
        directory = game / "Data";
        if (!fs::is_directory(directory / "BasicData")) {
            const auto input = fs::is_regular_file(game) ? game : game / "Data.wolf";
            const auto archive = WolfArchive::open(input);
            const auto root = fs::canonical(fs::temp_directory_path());
            std::random_device random;
            auto candidate = root / ("wolf-session-" + std::to_string(random()) + "-" +
                                     std::to_string(random()));
            if (candidate.parent_path() != root || !fs::create_directory(candidate))
                throw std::runtime_error("Cannot reserve private WOLF cache");
            scratch = std::move(candidate);
            directory = scratch / "Data";
            archive.extract_to(directory);
        }
        const auto game_dat = directory / "BasicData" / "Game.dat";
        const auto loose_game_dat = game / "Game.dat";
        if (!fs::is_regular_file(game_dat) && fs::is_regular_file(loose_game_dat)) {
            fs::create_directories(game_dat.parent_path());
            fs::copy_file(loose_game_dat, game_dat, fs::copy_options::overwrite_existing);
        }
#ifdef _WIN32
        std::ifstream game_file(directory / "BasicData/Game.dat", std::ios::binary);
        std::array<char,10> header{};
        if (game_file.read(header.data(), header.size()) &&
            (header[1] != 'W' || header[9] == 0)) {
            set_text_decoder([](std::span<const std::uint8_t> bytes) -> std::string {
                if (bytes.empty()) return {};
                auto decode = [&](UINT code_page, std::wstring& wide) -> bool {
                    if (bytes.size() > size_t(std::numeric_limits<int>::max())) return false;
                    const int length = int(bytes.size());
                    const int size = MultiByteToWideChar(code_page, MB_ERR_INVALID_CHARS,
                        reinterpret_cast<const char*>(bytes.data()), length, nullptr, 0);
                    if (size <= 0) return false;
                    wide.assign(size_t(size), L'\0');
                    return MultiByteToWideChar(code_page, MB_ERR_INVALID_CHARS,
                        reinterpret_cast<const char*>(bytes.data()), length,
                        wide.data(), size) > 0;
                };
                auto to_utf8 = [](const std::wstring& wide) -> std::string {
                    const int size = WideCharToMultiByte(CP_UTF8, 0, wide.data(), int(wide.size()),
                                                         nullptr, 0, nullptr, nullptr);
                    if (size <= 0) return {};
                    std::string result(size_t(size), '\0');
                    WideCharToMultiByte(CP_UTF8, 0, wide.data(), int(wide.size()), result.data(),
                                        size, nullptr, nullptr);
                    return result;
                };
                auto inspect = [](const std::wstring& wide) {
                    struct Info { int bad = 0, kana = 0; } info;
                    for (wchar_t c : wide) {
                        const uint32_t u = uint32_t(c);
                        if ((u >= 0xe000 && u <= 0xf8ff) || u == 0xfffd ||
                            (u >= 0xff61 && u <= 0xff9f)) ++info.bad;
                        if (u >= 0x3040 && u <= 0x30ff) ++info.kana;
                    }
                    return info;
                };
                std::wstring wide936, wide932;
                const bool ok936 = decode(936, wide936);
                const bool ok932 = decode(932, wide932);
                if (ok936 || ok932) {
                    if (ok936 && ok932) {
                        const auto a = inspect(wide936), b = inspect(wide932);
                        bool gbk_shape = true;
                        for (size_t i = 0; i < bytes.size();) {
                            const uint8_t lead = bytes[i];
                            if (lead < 0x80) { ++i; continue; }
                            if (lead >= 0xa1 && lead <= 0xfe && i + 1 < bytes.size() &&
                                bytes[i + 1] >= 0xa1 && bytes[i + 1] <= 0xfe) {
                                i += 2;
                                continue;
                            }
                            gbk_shape = false;
                            break;
                        }
                        // Kana in Shift-JIS is a strong signal; otherwise a
                        // GB2312-shaped byte stream wins (common GBK text,
                        // including fullwidth punctuation whose trail bytes
                        // exceed 0xdf), and remaining streams prefer CP932.
                        if (b.kana > a.kana && b.bad == 0) return to_utf8(wide932);
                        if (a.bad > b.bad) return to_utf8(wide932);
                        if (gbk_shape) return to_utf8(wide936);
                        if (b.bad == 0) return to_utf8(wide932);
                        return to_utf8(wide936);
                    }
                    return to_utf8(ok936 ? wide936 : wide932);
                }
                auto result = decode_cp932(bytes);
                return result.empty() ? std::string(reinterpret_cast<const char*>(bytes.data()),
                                                     bytes.size()) : result;
            });
        }
#endif
    }
public:
    explicit DesktopData(const fs::path& game) {
        try { open(game); }
        catch (...) { cleanup(); throw; }
    }
    ~DesktopData() { cleanup(); }
    DesktopData(const DesktopData&) = delete;
    DesktopData& operator=(const DesktopData&) = delete;
    const fs::path& path() const { return directory; }
};
} // namespace wolf
