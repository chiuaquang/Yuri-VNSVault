#pragma once

#include <filesystem>
#include <string>

namespace wolf {
// Win32 without a longPathAware host manifest still imposes MAX_PATH.
// Use an absolute, preferred-separator extended path only for filesystem
// operations, keeping the game-visible path names and archive names intact.
inline std::filesystem::path archive_io_path(const std::filesystem::path& path) {
#ifdef _WIN32
    auto absolute = std::filesystem::absolute(path).lexically_normal();
    absolute.make_preferred();
    auto name = absolute.native();
    if (name.starts_with(LR"(\\?\)")) return absolute;
    if (name.starts_with(LR"(\\)"))
        return std::filesystem::path(LR"(\\?\UNC\)" + name.substr(2));
    return std::filesystem::path(LR"(\\?\)" + name);
#else
    return path;
#endif
}
} // namespace wolf
