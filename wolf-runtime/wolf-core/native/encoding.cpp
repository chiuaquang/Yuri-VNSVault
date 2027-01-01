#include "wolf.hpp"

#include <algorithm>
#include <stdexcept>

namespace wolf {
namespace {
ByteDecoder text_decoder;
FilenameTranscoder filename_transcoder;

bool valid_utf8(std::span<const std::uint8_t> bytes) {
    for (size_t i = 0; i < bytes.size();) {
        const auto first = bytes[i++];
        if (first < 0x80) continue;
        if (first < 0xc2 || first > 0xf4) return false;
        const size_t count = first < 0xe0 ? 1 : first < 0xf0 ? 2 : 3;
        if (bytes.size() - i < count) return false;
        const auto second = bytes[i];
        if ((first == 0xe0 && second < 0xa0) || (first == 0xed && second >= 0xa0) ||
            (first == 0xf0 && second < 0x90) || (first == 0xf4 && second >= 0x90))
            return false;
        for (size_t j = 0; j < count; ++j)
            if ((bytes[i++] & 0xc0) != 0x80) return false;
    }
    return true;
}
} // namespace

void set_text_decoder(ByteDecoder decoder) {
    text_decoder = std::move(decoder);
}

void set_filename_transcoder(FilenameTranscoder transcoder) {
    filename_transcoder = std::move(transcoder);
}

std::vector<std::string> alternate_filenames(std::string_view utf8) {
    if (!filename_transcoder) return {};
    return filename_transcoder(utf8);
}

std::string decode_text(std::span<const std::uint8_t> bytes) {
    if (text_decoder) {
        if (std::all_of(bytes.begin(), bytes.end(), [](std::uint8_t b) { return b < 0x80; }))
            return {reinterpret_cast<const char*>(bytes.data()), bytes.size()};
        return text_decoder(bytes);
    }
    if (valid_utf8(bytes))
        return {reinterpret_cast<const char*>(bytes.data()), bytes.size()};
    throw std::runtime_error("Invalid UTF-8");
}
} // namespace wolf
