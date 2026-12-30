// Modified by Yuri VNSVault (2026-12-31): safe loose font lookup. Upstream Apache-2.0 license retained.
#include "wolf.hpp"

#include <algorithm>
#include <cctype>
#include <fstream>
#include <limits>
#include <set>
#include <stdexcept>

namespace wolf {
namespace {
constexpr uint64_t max_font_bytes = 64 * 1024 * 1024;
constexpr size_t max_font_files = 512;

uint16_t be16(const uint8_t* p) {
    return uint16_t(uint16_t(p[0]) << 8 | p[1]);
}
uint32_t be32(const uint8_t* p) {
    return uint32_t(p[0]) << 24 | uint32_t(p[1]) << 16 | uint32_t(p[2]) << 8 | p[3];
}

std::string normalize_name(std::string value) {
    while (!value.empty() && (value.front() == ' ' || value.front() == '\t'))
        value.erase(value.begin());
    while (!value.empty() && (value.back() == ' ' || value.back() == '\t' || value.back() == '\0'))
        value.pop_back();
    for (char& c : value)
        if (c >= 'A' && c <= 'Z') c = char(c - 'A' + 'a');
    return value;
}

std::string utf16be_to_utf8(std::span<const uint8_t> bytes) {
    std::string result;
    for (size_t i = 0; i + 1 < bytes.size(); i += 2) {
        uint32_t unit = be16(bytes.data() + i);
        if (unit == 0) continue;
        if (unit >= 0xd800 && unit <= 0xdbff) {
            if (i + 3 >= bytes.size()) break;
            const uint32_t low = be16(bytes.data() + i + 2);
            if (low < 0xdc00 || low > 0xdfff) continue;
            unit = 0x10000 + ((unit - 0xd800) << 10) + (low - 0xdc00);
            i += 2;
        } else if (unit >= 0xdc00 && unit <= 0xdfff) {
            continue;
        }
        if (unit < 0x80) result.push_back(char(unit));
        else if (unit < 0x800) {
            result.push_back(char(0xc0 | (unit >> 6)));
            result.push_back(char(0x80 | (unit & 0x3f)));
        } else if (unit < 0x10000) {
            result.push_back(char(0xe0 | (unit >> 12)));
            result.push_back(char(0x80 | ((unit >> 6) & 0x3f)));
            result.push_back(char(0x80 | (unit & 0x3f)));
        } else {
            result.push_back(char(0xf0 | (unit >> 18)));
            result.push_back(char(0x80 | ((unit >> 12) & 0x3f)));
            result.push_back(char(0x80 | ((unit >> 6) & 0x3f)));
            result.push_back(char(0x80 | (unit & 0x3f)));
        }
    }
    return result;
}

bool read_bytes(const fs::path& path, uint64_t offset, size_t size, std::vector<uint8_t>& out) {
    if (size > 4 * 1024 * 1024) return false;
    std::ifstream in(path, std::ios::binary);
    if (!in) return false;
    in.seekg(0, std::ios::end);
    const auto length = in.tellg();
    if (length < 0 || offset > uint64_t(length) || size > uint64_t(length) - offset) return false;
    in.seekg(static_cast<std::streamoff>(offset));
    out.resize(size);
    return size == 0 || bool(in.read(reinterpret_cast<char*>(out.data()), std::streamsize(size)));
}

void collect_face_names(const fs::path& path, uint64_t face, std::set<std::string>& names) {
    std::vector<uint8_t> header;
    if (!read_bytes(path, face, 12, header)) return;
    const auto tables = be16(header.data() + 4);
    if (!tables || tables > 512) return;
    std::vector<uint8_t> records;
    if (!read_bytes(path, face + 12, size_t(tables) * 16, records)) return;
    uint32_t name_offset = 0, name_length = 0;
    for (uint16_t i = 0; i < tables; ++i) {
        const auto* record = records.data() + size_t(i) * 16;
        if (record[0] == 'n' && record[1] == 'a' && record[2] == 'm' && record[3] == 'e') {
            name_offset = be32(record + 8);
            name_length = be32(record + 12);
            break;
        }
    }
    if (!name_offset || !name_length || name_length > 4 * 1024 * 1024) return;
    std::vector<uint8_t> table;
    if (!read_bytes(path, name_offset, name_length, table)) return;
    if (table.size() < 6) return;
    const auto count = be16(table.data() + 2);
    const auto strings = be16(table.data() + 4);
    if (count > 4096 || 6 + size_t(count) * 12 > table.size()) return;
    auto add = [&](std::string value) {
        value = normalize_name(std::move(value));
        if (!value.empty()) names.insert(std::move(value));
    };
    for (uint16_t i = 0; i < count; ++i) {
        const auto* record = table.data() + 6 + size_t(i) * 12;
        const auto platform = be16(record + 0);
        const auto name_id = be16(record + 6);
        if (name_id != 1 && name_id != 4 && name_id != 6 && name_id != 16 && name_id != 17) continue;
        const auto length = be16(record + 8);
        const auto offset = be16(record + 10);
        if (!length || length > 4096) continue;
        const size_t begin = size_t(strings) + offset;
        if (begin > table.size() || length > table.size() - begin) continue;
        const auto chunk = std::span<const uint8_t>(table.data() + begin, length);
        if (platform == 0 || platform == 3) add(utf16be_to_utf8(chunk));
        else if (platform == 1) {
            std::string text;
            text.reserve(chunk.size());
            for (uint8_t c : chunk) if (c < 0x80) text.push_back(char(c));
            add(std::move(text));
        }
    }
}

std::vector<std::string> font_names(const fs::path& path) {
    std::vector<uint8_t> header;
    if (!read_bytes(path, 0, 12, header)) return {};
    std::set<std::string> names;
    if (header[0] == 't' && header[1] == 't' && header[2] == 'c' && header[3] == 'f') {
        const auto count = std::min<uint32_t>(be32(header.data() + 8), 16);
        std::vector<uint8_t> offsets;
        if (count && read_bytes(path, 12, size_t(count) * 4, offsets)) {
            for (uint32_t i = 0; i < count; ++i) collect_face_names(path, be32(offsets.data() + size_t(i) * 4), names);
        }
    } else {
        collect_face_names(path, 0, names);
    }
    return {names.begin(), names.end()};
}
} // namespace

std::array<fs::path,4> resolve_font_faces(const std::vector<fs::path>& roots,
                                          const std::array<std::string,4>& requested) {
    std::array<fs::path,4> result;
    std::array<std::string,4> targets;
    bool needed = false;
    for (size_t i = 0; i < targets.size(); ++i) {
        targets[i] = normalize_name(requested[i]);
        needed |= !targets[i].empty();
    }
    if (!needed) return result;
    std::vector<std::pair<fs::path,std::vector<std::string>>> fonts;
    std::set<fs::path> seen;
    for (const auto& root : roots) {
        if (root.empty()) continue;
        std::error_code ec;
        if (!fs::is_directory(root, ec)) continue;
        size_t checked = 0;
        for (fs::directory_iterator it(root, fs::directory_options::skip_permission_denied, ec), end;
             it != end && !ec && fonts.size() < max_font_files && checked < max_font_files; it.increment(ec), ++checked) {
            const auto& entry = *it;
            const auto ext = entry.path().extension().string();
            std::string lower;
            for (char c : ext) lower.push_back(char(std::tolower(static_cast<unsigned char>(c))));
            if (lower != ".ttf" && lower != ".ttc") continue;
            std::error_code file_ec;
            if (entry.is_symlink(file_ec) || file_ec || !entry.is_regular_file(file_ec) || file_ec) continue;
            const auto size = entry.file_size(file_ec);
            if (file_ec || !size || size > max_font_bytes) continue;
            const auto canonical = fs::weakly_canonical(entry.path(), file_ec);
            const auto key = file_ec ? entry.path() : canonical;
            if (!seen.insert(key).second) continue;
            auto names = font_names(entry.path());
            if (names.empty()) continue;
            fonts.emplace_back(entry.path(), std::move(names));
        }
        if (fonts.size() >= max_font_files) break;
    }
    for (size_t i = 0; i < targets.size(); ++i) {
        if (targets[i].empty()) continue;
        for (const auto& [path, names] : fonts) {
            if (std::find(names.begin(), names.end(), targets[i]) != names.end()) {
                result[i] = path;
                break;
            }
        }
    }
    return result;
}
} // namespace wolf
