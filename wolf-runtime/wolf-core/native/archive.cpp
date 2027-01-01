// Modified by Yuri VNSVault (2026-12-31): archive bounds, path safety and indexed extraction. Upstream Apache-2.0 license retained.
#include "wolf.hpp"
#include "archive_io_path.hpp"

#include <algorithm>
#include <array>
#include <fstream>
#include <iomanip>
#include <limits>
#include <span>
#include <sstream>
#include <stdexcept>
#include <unordered_map>
#include <unordered_set>
#include <utility>

#ifdef _WIN32
#include <windows.h>
#ifdef max
#undef max
#endif
#endif

namespace wolf {
namespace {
constexpr std::uint32_t invalid_u32 = 0xffffffffu;
constexpr std::size_t header_size = 28;
constexpr std::size_t file_header_size = 44;
constexpr std::size_t directory_size = 16;
constexpr std::size_t max_legacy_tables = 32ull*1024*1024;
constexpr std::size_t max_entries = 100000, max_depth = 64, max_path = 1024;
constexpr std::uint64_t max_member = 256ull*1024*1024, max_decoded = 2ull*1024*1024*1024;

void validate_component(std::string_view name) {
    if (name.empty() || name.size()>255 || name=="." || name==".." ||
        std::any_of(name.begin(),name.end(),[](unsigned char c){return c<32||c==127||c=='/'||c=='\\'||c==':';}))
        throw std::runtime_error("unsafe WOLF archive filename");
}
std::string join_component(std::string_view prefix,std::string_view name) {
    validate_component(name);
    if (prefix.size()+name.size()+1>max_path) throw std::runtime_error("WOLF archive path too long");
    return prefix.empty()?std::string(name):std::string(prefix)+"/"+std::string(name);
}
std::string fold_archive_path(std::string path) {
    for(char& c:path) if(c>='A'&&c<='Z') c=char(c-'A'+'a');
    return path;
}

using Bytes = std::vector<std::uint8_t>;
ByteDecoder archive_name_decoder;

std::uint16_t little16(const std::uint8_t* bytes) {
    return std::uint16_t(bytes[0]) | (std::uint16_t(bytes[1]) << 8);
}

std::uint32_t little32(const std::uint8_t* bytes) {
    return std::uint32_t(bytes[0]) | (std::uint32_t(bytes[1]) << 8) |
           (std::uint32_t(bytes[2]) << 16) | (std::uint32_t(bytes[3]) << 24);
}

std::uint64_t little64(const std::uint8_t* bytes) {
    return std::uint64_t(little32(bytes)) | (std::uint64_t(little32(bytes + 4)) << 32);
}

void write_le16(std::uint8_t* dst, std::uint16_t v) {
    dst[0] = std::uint8_t(v & 0xffu);
    dst[1] = std::uint8_t((v >> 8) & 0xffu);
}

void write_le64(std::uint8_t* dst, std::uint64_t v) {
    for (int i = 0; i < 8; ++i) dst[i] = std::uint8_t((v >> (i * 8)) & 0xffu);
}

void require_range(std::size_t offset, std::size_t size, std::size_t total,
                   std::string_view what) {
    if (offset > total || size > total - offset)
        throw std::runtime_error(std::string("WOLF archive ") + std::string(what) + " is outside the file");
}

std::uint8_t rotate_right(std::uint8_t value, unsigned bits) {
    return std::uint8_t((value >> bits) | (value << (8 - bits)));
}

std::array<std::uint8_t, 12> create_key(const std::array<std::uint8_t, 12>& source) {
    auto key = source;
    key[0] = std::uint8_t(~key[0]);
    key[1] = std::uint8_t((key[1] >> 4) | (key[1] << 4));
    key[2] ^= 0x8a;
    key[3] = std::uint8_t(~rotate_right(key[3], 4));
    key[4] = std::uint8_t(~key[4]);
    key[5] ^= 0xac;
    key[6] = std::uint8_t(~key[6]);
    key[7] = std::uint8_t(~rotate_right(key[7], 3));
    key[8] = rotate_right(key[8], 5);
    key[9] ^= 0x7f;
    key[10] = std::uint8_t(rotate_right(key[10], 4) ^ 0xd6);
    key[11] ^= 0xcc;
    return key;
}

Bytes xor_bytes(std::span<const std::uint8_t> source,
                const std::array<std::uint8_t, 12>& key, std::size_t position) {
    Bytes result(source.begin(), source.end());
    for (std::size_t i = 0; i < result.size(); ++i)
        result[i] ^= key[(position + i) % key.size()];
    return result;
}

struct Header {
    int version = 0;
    std::uint32_t table_size = 0;
    std::uint32_t data_start = 0;
    std::uint32_t name_table_start = 0;
    std::uint32_t file_table_start = 0;
    std::uint32_t directory_table_start = 0;
    std::uint32_t code_page = 932;
};

Header parse_header(std::span<const std::uint8_t> bytes) {
    if (bytes.size() < 24 || bytes[0] != 'D' || bytes[1] != 'X')
        throw std::runtime_error("not a DX archive");
    const auto version = little16(bytes.data() + 2);
    if (version < 3 || version > 5)
        throw std::runtime_error("unsupported DX archive version");
    const auto required = version == 3 ? 24u : 28u;
    if (bytes.size() < required)
        throw std::runtime_error("truncated DX archive header");
    Header header{version, little32(bytes.data() + 4), little32(bytes.data() + 8),
                  little32(bytes.data() + 12), little32(bytes.data() + 16),
                  little32(bytes.data() + 20), version >= 4 ? little32(bytes.data() + 24) : 932};
    if (header.data_start != required || header.name_table_start < required ||
        header.file_table_start < 4 ||
        header.file_table_start > header.directory_table_start ||
        header.directory_table_start > header.table_size)
        throw std::runtime_error("invalid DX archive table addresses");
    return header;
}

struct DetectedHeader {
    Header header;
    std::array<std::uint8_t, 12> key{};
    const char* mode = nullptr;
};

DetectedHeader detect_header(std::span<const std::uint8_t> encrypted,
                             std::size_t archive_size) {
    constexpr std::array<std::uint8_t, 12> wolf_201 = {
        0x0f, 0x53, 0xe1, 0x3e, 0x04, 0x37, 0x12, 0x17, 0x60, 0x0f, 0x53, 0xe1};
    constexpr std::array<std::uint8_t, 12> wolf_210 = {
        0x4c, 0xd9, 0x2a, 0xb7, 0x28, 0x9b, 0xac, 0x07, 0x3e, 0x77, 0xec, 0x4c};
    for (const auto& candidate : std::array{
             std::pair{wolf_201, "WOLF RPG 2.00-2.09"},
             std::pair{wolf_210, "WOLF RPG 2.10"}}) {
        const auto key = create_key(candidate.first);
        const auto decoded = xor_bytes(encrypted, key, 0);
        try {
            auto header = parse_header(decoded);
            if (header.name_table_start > archive_size ||
                header.table_size > archive_size-header.name_table_start || header.table_size>max_legacy_tables)
                throw std::runtime_error("archive tables exceed file size or metadata limit");
            return {header, key, candidate.second};
        } catch (const std::exception&) {
        }
    }
    throw std::runtime_error("unsupported or incorrectly keyed WOLF archive");
}

std::string hex_name(std::span<const std::uint8_t> bytes) {
    std::ostringstream out;
    out << "[cp932-" << std::hex << std::setfill('0');
    for (const auto byte : bytes) out << std::setw(2) << unsigned(byte);
    out << "]";
    return out.str();
}

std::string decode_name(std::span<const std::uint8_t> bytes, std::uint32_t code_page) {
    if (code_page != 932) return hex_name(bytes);
    if (archive_name_decoder) return archive_name_decoder(bytes);
    if (std::all_of(bytes.begin(), bytes.end(), [](std::uint8_t byte) { return byte < 0x80; }))
        return {reinterpret_cast<const char*>(bytes.data()), bytes.size()};
#ifdef _WIN32
    const auto length = static_cast<int>(bytes.size());
    const auto wide_size = MultiByteToWideChar(932, 0, reinterpret_cast<const char*>(bytes.data()),
                                               length, nullptr, 0);
    if (wide_size > 0) {
        std::wstring wide(wide_size, L'\0');
        MultiByteToWideChar(932, 0, reinterpret_cast<const char*>(bytes.data()), length,
                            wide.data(), wide_size);
        const auto utf8_size = WideCharToMultiByte(CP_UTF8, 0, wide.data(), wide_size,
                                                   nullptr, 0, nullptr, nullptr);
        if (utf8_size > 0) {
            std::string result(utf8_size, '\0');
            WideCharToMultiByte(CP_UTF8, 0, wide.data(), wide_size, result.data(), utf8_size,
                                nullptr, nullptr);
            return result;
        }
    }
#else
    (void)code_page;
#endif
    return hex_name(bytes);
}

std::string read_name(const Bytes& tables, std::uint32_t address, std::uint32_t code_page) {
    require_range(address, 4, tables.size(), "name record");
    const auto packs = little16(tables.data() + address);
    const auto payload_size = std::size_t(packs) * 4;
    require_range(address + 4, payload_size * 2, tables.size(), "name record payload");
    const auto original = tables.data() + address + 4 + payload_size;
    const auto end = std::find(original, original + payload_size, std::uint8_t(0));
    return decode_name(std::span<const std::uint8_t>(original, end), code_page);
}

Bytes decode_lz(std::span<const std::uint8_t> source, std::uint32_t expected_size) {
    if (source.size() < 9) throw std::runtime_error("compressed DX data is too short");
    const auto destination_size = little32(source.data());
    const auto encoded_size = little32(source.data() + 4);
    if (destination_size != expected_size || encoded_size < 9 || encoded_size > source.size())
        throw std::runtime_error("invalid compressed DX data length");
    const auto key_code = source[8];
    Bytes output(destination_size);
    std::size_t source_offset = 9;
    std::size_t output_offset = 0;
    while (source_offset < encoded_size) {
        const auto first = source[source_offset];
        if (first != key_code) {
            if (output_offset >= output.size()) throw std::runtime_error("DX data expands beyond size");
            output[output_offset++] = first;
            ++source_offset;
            continue;
        }
        if (source_offset + 1 >= encoded_size)
            throw std::runtime_error("DX data ends inside a copy code");
        if (source[source_offset + 1] == key_code) {
            if (output_offset >= output.size()) throw std::runtime_error("DX data expands beyond size");
            output[output_offset++] = key_code;
            source_offset += 2;
            continue;
        }
        auto code = source[source_offset + 1];
        if (code > key_code) --code;
        source_offset += 2;
        std::size_t copy_length = code >> 3;
        if ((code & 4) != 0) {
            if (source_offset >= encoded_size) throw std::runtime_error("DX data ends inside length");
            copy_length |= std::size_t(source[source_offset++]) << 5;
        }
        copy_length += 4;
        const auto index_size = code & 3;
        if (index_size == 3 || source_offset + index_size >= encoded_size)
            throw std::runtime_error("DX data contains an invalid distance");
        std::uint32_t distance = source[source_offset++];
        if (index_size >= 1) distance |= std::uint32_t(source[source_offset++]) << 8;
        if (index_size == 2) distance |= std::uint32_t(source[source_offset++]) << 16;
        ++distance;
        if (distance > output_offset || copy_length > output.size() - output_offset)
            throw std::runtime_error("DX data contains an out of range copy");
        for (std::size_t i = 0; i < copy_length; ++i) {
            output[output_offset] = output[output_offset - distance];
            ++output_offset;
        }
    }
    if (output_offset != output.size()) throw std::runtime_error("DX data ended before declared size");
    return output;
}

// --- DXA v8 (WOLF 3.50+) crypto & Huffman support ---
namespace v8 {
constexpr std::size_t max_archive_bytes = 512ull * 1024 * 1024;
constexpr std::size_t max_metadata_bytes = 32ull * 1024 * 1024;
constexpr std::size_t max_member_bytes = 256ull * 1024 * 1024;
constexpr std::uint64_t max_total_decoded_bytes = 2ull * 1024 * 1024 * 1024;
constexpr std::size_t max_entries = 100000;
constexpr std::size_t max_depth = 64;

struct MsvcRng {
    std::uint32_t state = 0;
    std::uint16_t next() {
        state = state * 214013u + 2531011u;
        return static_cast<std::uint16_t>((state >> 16) & 0x7fffu);
    }
};

void decode_addresses(std::uint8_t* header, const std::array<std::uint8_t, 15>& p) {
    MsvcRng rng{12u + std::uint32_t(p[9]) * std::uint32_t(p[10]) + std::uint32_t(p[3])};
    for (const std::size_t base : {std::size_t(8), std::size_t(16)}) {
        for (int j = 3; j >= 0; --j) {
            const auto at = base + std::size_t(2 * j);
            const auto n = std::uint16_t(little16(header + at) ^ rng.next());
            write_le16(header + at, n);
        }
    }
    const std::uint64_t r0 = rng.next();
    const std::uint64_t r1 = rng.next();
    const std::uint64_t r2 = rng.next();
    const std::uint64_t mask = (r0 << 17) | (r1 << 31) | r2;
    write_le64(header + 24, little64(header + 24) ^ mask);
    for (int j = 3; j >= 0; --j) {
        const auto at = std::size_t(32 + 2 * j);
        const auto n = std::uint16_t(little16(header + at) ^ rng.next());
        write_le16(header + at, n);
    }
}

std::array<std::uint8_t, 256> derive_key(const std::array<std::uint8_t, 15>& p, bool outer) {
    std::uint8_t s = 0;
    const std::uint8_t len = outer ? std::uint8_t(p[8] / 4) : std::uint8_t(p[11] / 3);
    const unsigned rot = outer ? 2u : 3u;
    for (std::uint8_t i = 0; i < len; ++i)
        s = std::uint8_t(i ^ rotate_right(std::uint8_t(s ^ p[i % 15]), rot));
    MsvcRng rng{std::uint32_t(p[2]) * std::uint32_t(p[5]) + std::uint32_t(p[12]) + std::uint32_t(s)};
    std::array<std::uint8_t, 3> fac{};
    fac[s % 3] = static_cast<std::uint8_t>(rng.next());
    if (!outer) fac[1] = static_cast<std::uint8_t>(rng.next() % 251);
    std::array<std::uint8_t, 256> k{};
    for (auto& b : k) {
        (void)rng.next();
        b = std::uint8_t(fac[0] ^ static_cast<std::uint8_t>(rng.next()));
    }
    if (outer) {
        s = std::uint8_t(s + 0x22u);
        std::array<std::uint8_t, 128> salt{};
        constexpr char digits[3] = {'9', '5', '8'};
        for (std::size_t i = 0; i < 128; ++i)
            salt[i] = std::uint8_t(std::uint8_t(i / 3) + std::uint8_t(digits[i % 3]));
        for (std::size_t j = 0; j < 256; ++j) {
            const std::uint8_t a = salt[j & 127];
            const std::uint8_t b = salt[j % 128];
            const std::uint8_t sx = std::uint8_t(a ^ k[j]);
            const std::size_t round = std::size_t(b) % 16;
            std::uint8_t n = sx;
            bool skip = false;
            switch (round) {
                case 1: if (b % 11 == 0) n = k[j]; break;
                case 2: if (a % 29 == 0) n = std::uint8_t(~sx); break;
                case 3: if ((round + j) % 37 == 0) n = std::uint8_t(b ^ sx); break;
                case 4: if ((std::uint16_t(a) + std::uint16_t(b)) % 97 == 0) n = std::uint8_t(a + sx); break;
                case 5: if ((j * round) % 123 == 0) n = std::uint8_t(sx ^ s); break;
                case 6: if (a == 255 && b == 0) { n = 0; skip = true; } break;
                case 7: if ((round + j) % 51 == 0) n ^= a; break;
                case 8: if (a % 29 == 0) n ^= a; break;
                default: break;
            }
            if (j % (std::size_t(a % 5) + 1) == 0) n ^= s;
            else if (skip) n = std::uint8_t(~sx);
            k[j] = n;
        }
    }
    return k;
}

void xor_inplace(std::span<std::uint8_t> data, const std::array<std::uint8_t, 256>& key,
                 std::uint64_t start) {
    std::size_t lo = static_cast<std::size_t>(start % 256);
    std::size_t hi = static_cast<std::size_t>((start / 256) % 256);
    for (auto& b : data) {
        b ^= std::uint8_t(key[lo] ^ std::uint8_t(7 * lo) ^ key[hi] ^ std::uint8_t(7 * (hi + 256)));
        if (++lo == 256) {
            lo = 0;
            hi = (hi + 1) % 256;
        }
    }
}

std::uint32_t xorshift(std::uint32_t& s) {
    s ^= s << 11;
    s ^= s >> 19;
    s ^= s << 7;
    return s;
}

std::size_t body_len(const std::array<std::uint8_t, 15>& p, std::size_t size) {
    std::uint32_t s = (std::max)(std::uint32_t(1),
        std::uint32_t(p[2]) * std::uint32_t(p[4]) + std::uint32_t(p[12]));
    xorshift(s);
    if (size >= std::size_t(xorshift(s) % 500 + 800)) xorshift(s);
    const std::size_t n = size - 64;
    if (n >= std::size_t(xorshift(s) % 500 + 800))
        return std::size_t(xorshift(s) % 500 + 800);
    return n;
}

constexpr std::uint8_t gf_mul(std::uint8_t a, std::uint8_t b) {
    std::uint8_t r = 0;
    for (int i = 0; i < 8; ++i) {
        if (b & 1u) r ^= a;
        a = std::uint8_t((a << 1) ^ ((a & 0x80u) ? 27u : 0u));
        b >>= 1;
    }
    return r;
}

constexpr std::uint8_t rotl8(std::uint8_t v, unsigned bits) {
    return std::uint8_t((v << bits) | (v >> (8 - bits)));
}

std::array<std::uint8_t, 256> make_sbox() {
    std::array<std::uint8_t, 256> t{};
    for (int i = 0; i < 256; ++i) {
        std::uint8_t inv = 1;
        for (int j = 0; j < 254; ++j) inv = gf_mul(inv, std::uint8_t(i));
        t[i] = std::uint8_t(inv ^ rotl8(inv, 1) ^ rotl8(inv, 2) ^ rotl8(inv, 3) ^ rotl8(inv, 4) ^ 0x63u);
    }
    return t;
}

const std::array<std::uint8_t, 256>& sbox_table() {
    static const auto table = make_sbox();
    return table;
}

struct WolfAes {
    std::array<std::uint8_t, 176> expanded{};
    std::array<std::uint8_t, 16> iv{};

    explicit WolfAes(const std::array<std::uint8_t, 15>& p) {
        const auto& sbox = sbox_table();
        for (std::size_t i = 0; i < 15; ++i) {
            const std::size_t a = ((i * 7) ^ (3 * std::size_t(p[i]))) % 15;
            const std::size_t b = ((i * 11) ^ (5 * std::size_t(p[(i + 3) % 15]))) % 15;
            expanded[i] ^= static_cast<std::uint8_t>((i + (std::size_t(p[a]) << (i % 3))) % 251);
            iv[i] ^= static_cast<std::uint8_t>(((std::size_t(p[b] >> (i % 2)) + i * i)) % 246);
            expanded[15] ^= static_cast<std::uint8_t>((7 * (std::size_t(p[i]) + i + 1)) % 253);
            iv[15] ^= static_cast<std::uint8_t>(std::uint16_t(11u) * std::uint16_t(std::uint16_t(p[i]) - std::uint16_t(i * 2)));
        }
        constexpr std::uint8_t rcon[11] = {0, 1, 2, 4, 8, 16, 32, 64, 128, 27, 54};
        for (std::size_t i = 4; i < 44; ++i) {
            std::array<std::uint8_t, 4> t{expanded[(i - 1) * 4], expanded[(i - 1) * 4 + 1],
                                          expanded[(i - 1) * 4 + 2], expanded[(i - 1) * 4 + 3]};
            if (i % 4 == 0) {
                t = {std::uint8_t(sbox[t[1]] ^ rcon[i / 4]),
                     std::uint8_t(sbox[t[2]] >> 4),
                     std::uint8_t(~sbox[t[3]]),
                     rotate_right(sbox[t[0]], 7)};
            }
            for (std::size_t j = 0; j < 4; ++j)
                expanded[i * 4 + j] = std::uint8_t(expanded[(i - 4) * 4 + j] ^ t[j]);
        }
    }

    std::array<std::uint8_t, 16> block() const {
        const auto& sbox = sbox_table();
        auto s = iv;
        for (int round = 0; round <= 10; ++round) {
            if (round != 0) {
                for (auto& x : s) x = sbox[x];
                const auto t = s;
                for (int col = 0; col < 4; ++col)
                    for (int row = 0; row < 4; ++row)
                        s[4 * col + row] = t[4 * ((col + row) % 4) + row];
                if (round != 10) {
                    for (int col = 0; col < 4; ++col) {
                        auto* c = s.data() + col * 4;
                        const std::uint8_t a[4] = {c[0], c[1], c[2], c[3]};
                        const std::uint8_t all = std::uint8_t(a[0] ^ a[1] ^ a[2] ^ a[3]);
                        for (int i = 0; i < 4; ++i)
                            c[i] ^= std::uint8_t(all ^ gf_mul(std::uint8_t(a[i] ^ a[(i + 1) % 4]), 2));
                    }
                }
            }
            for (int i = 0; i < 16; ++i) s[i] ^= expanded[round * 16 + i];
        }
        return s;
    }

    void crypt(std::span<std::uint8_t> data) {
        for (std::size_t off = 0; off < data.size(); off += 16) {
            const auto blk = block();
            for (int i = 15; i >= 0; --i) {
                if (++iv[i] != 0) break;
            }
            const auto n = (std::min)(std::size_t(16), data.size() - off);
            for (std::size_t i = 0; i < n; ++i) data[off + i] ^= blk[i];
        }
    }
};

Bytes decode_huffman(std::span<const std::uint8_t> src, std::size_t cap) {
    std::size_t bit_pos = 0;
    const auto total_bits = src.size() * 8;
    auto read_bits = [&](std::size_t n) -> std::uint64_t {
        if (n > 64 || bit_pos > total_bits || n > total_bits - bit_pos)
            throw std::runtime_error("truncated DX v8 Huffman header");
        std::uint64_t v = 0;
        for (std::size_t i = 0; i < n; ++i) {
            v = (v << 1) | std::uint64_t((src[bit_pos / 8] >> (7 - (bit_pos % 8))) & 1u);
            ++bit_pos;
        }
        return v;
    };
    const auto size_bits = static_cast<std::size_t>(read_bits(6)) + 1;
    const auto size_u64 = read_bits(size_bits);
    const auto stored_bits = static_cast<std::size_t>(read_bits(6)) + 1;
    const auto stored_u64 = read_bits(stored_bits);
    if (size_u64 > cap || stored_u64 > src.size())
        throw std::runtime_error("DX v8 Huffman size exceeds limit");
    const auto size = static_cast<std::size_t>(size_u64);
    const auto stored = static_cast<std::size_t>(stored_u64);
    std::array<std::uint64_t, 511> weights{};
    std::uint16_t prev = 0;
    for (std::size_t i = 0; i < 256; ++i) {
        const auto n = (static_cast<std::size_t>(read_bits(3)) + 1) * 2;
        const bool minus = read_bits(1) != 0;
        const auto delta = static_cast<std::uint16_t>(read_bits(n));
        if (i == 0) prev = delta;
        else prev = minus ? std::uint16_t(prev - delta) : std::uint16_t(prev + delta);
        weights[i] = prev;
    }
    const std::size_t header_bytes = (bit_pos + 7) / 8;
    if (header_bytes > src.size() || src.size() - header_bytes != stored)
        throw std::runtime_error("DX v8 Huffman stored length mismatch");
    const auto payload = src.subspan(header_bytes, stored);
    std::array<bool, 511> used{};
    std::array<std::array<int, 2>, 511> children{};
    for (int at = 256; at < 511; ++at) {
        int first = -1, second = -1;
        for (int i = 0; i < at; ++i) {
            if (used[i]) continue;
            if (first < 0 || weights[first] > weights[i]) {
                second = first;
                first = i;
            } else if (second < 0 || weights[second] > weights[i]) {
                second = i;
            }
        }
        used[first] = true;
        used[second] = true;
        children[at] = {first, second};
        weights[at] = weights[first] + weights[second];
    }
    Bytes out;
    out.reserve(size);
    std::size_t pos = 0;
    while (out.size() < size) {
        int at = 510;
        while (at >= 256) {
            const std::size_t bi = pos / 8;
            if (bi >= payload.size()) throw std::runtime_error("truncated DX v8 Huffman payload");
            at = children[at][(payload[bi] >> (pos % 8)) & 1u];
            ++pos;
        }
        out.push_back(static_cast<std::uint8_t>(at));
    }
    return out;
}

Bytes decode_lz_bounded(std::span<const std::uint8_t> src, std::size_t cap) {
    if (src.size() < 9) throw std::runtime_error("DX v8 LZ header too short");
    const auto expected = little32(src.data());
    const auto stored = little32(src.data() + 4);
    if (expected > cap || stored != src.size() || stored < 9)
        throw std::runtime_error("DX v8 LZ header mismatch");
    return decode_lz(src, expected);
}
} // namespace v8

struct FileRecord {
    std::uint32_t name_address = 0;
    std::uint32_t attributes = 0;
    std::uint32_t data_address = 0;
    std::uint32_t data_size = 0;
    std::uint32_t stored_size = 0;
};

FileRecord read_file_record(const Bytes& table, std::size_t offset) {
    require_range(offset, file_header_size, table.size(), "file record");
    const auto* data = table.data() + offset;
    return {little32(data), little32(data + 4), little32(data + 32), little32(data + 36),
            little32(data + 40)};
}

void walk_directory(const Bytes& tables, const Header& header, std::uint32_t offset,
                    std::string prefix, std::unordered_set<std::uint32_t>& visited,
                    std::vector<WolfArchiveEntry>& entries, std::vector<std::size_t>& file_entries,
                    std::vector<std::optional<WolfArchive::FilePayload>>& payloads,
                    std::size_t depth,std::uint64_t& total_decoded) {
    if (depth>max_depth || !visited.insert(offset).second) throw std::runtime_error("DX directory cycle or depth limit");
    const auto pos=std::size_t(header.directory_table_start)+std::size_t(offset);
    require_range(pos, directory_size, tables.size(), "directory record");
    const auto* directory = tables.data()+pos;
    const auto file_count = little32(directory + 8);
    const auto file_head = little32(directory + 12);
    const auto file_table_size = header.directory_table_start - header.file_table_start;
    if (file_count > file_table_size / file_header_size)
        throw std::runtime_error("DX directory file count is invalid");
    for (std::uint32_t index = 0; index < file_count; ++index) {
        const auto record_offset = file_head + index * file_header_size;
        if (record_offset > file_table_size - file_header_size)
            throw std::runtime_error("DX file record address is invalid");
        const auto record = read_file_record(tables,
                                             std::size_t(header.file_table_start) + record_offset);
        auto name = read_name(tables, record.name_address, header.code_page);
        auto path = join_component(prefix,name);
        if (record.attributes & 0x400u) throw std::runtime_error("DX reparse entry");
        const bool directory_entry = (record.attributes & 0x10) != 0;
        if (entries.size()>=max_entries) throw std::runtime_error("DX entry count limit");
        if (!directory_entry) {
            if (record.data_size>max_member || record.data_size>max_decoded-total_decoded)
                throw std::runtime_error("DX decoded member budget exceeded");
            total_decoded+=record.data_size;
        }
        entries.push_back({path, record.data_size,
                           record.stored_size == invalid_u32 ? record.data_size : record.stored_size,
                           directory_entry});
        payloads.push_back(directory_entry
                               ? std::nullopt
                               : std::optional<WolfArchive::FilePayload>({
                                     record.data_address, record.data_size,
                                     record.stored_size == invalid_u32 ? record.data_size : record.stored_size,
                                     record.stored_size != invalid_u32, std::nullopt, std::nullopt}));
        if (directory_entry) {
            walk_directory(tables, header, record.data_address, std::move(path), visited,
                           entries, file_entries, payloads, depth+1,total_decoded);
        } else {
            file_entries.push_back(entries.size() - 1);
        }
    }
}

std::string normalize_path(std::string_view source) {
    std::string path(source);
    std::replace(path.begin(), path.end(), '\\', '/');
    while (!path.empty() && path.front() == '/') path.erase(path.begin());
    if (path.empty() || path.find('\0') != std::string::npos)
        throw std::runtime_error("invalid WOLF archive path");
    std::size_t start = 0;
    while (start <= path.size()) {
        const auto end = path.find('/', start);
        const auto component = path.substr(start, end == std::string::npos ? end : end - start);
        if (component.empty() || component == "." || component == "..")
            throw std::runtime_error("invalid WOLF archive path");
        if (end == std::string::npos) break;
        start = end + 1;
    }
    return path;
}

fs::path safe_output_path(const fs::path& root, std::string_view relative_name) {
    if(relative_name.empty()||relative_name.size()>max_path) throw std::runtime_error("unsafe WOLF archive output path");
    size_t start=0;
    while(start<=relative_name.size()) {
        const auto end=relative_name.find('/',start);
        validate_component(relative_name.substr(start,end==std::string_view::npos?relative_name.size()-start:end-start));
        if(end==std::string_view::npos)break;
        start=end+1;
    }
    auto relative = fs::path(std::u8string(relative_name.begin(), relative_name.end()));
    if(relative.has_root_path()||relative.empty())throw std::runtime_error("unsafe WOLF archive output path");
    auto current=root;
    for(const auto& part:relative){current/=part;if(fs::is_symlink(archive_io_path(current)))throw std::runtime_error("WOLF output link rejected");}
    return current;
}
} // namespace

std::string decode_cp932(std::span<const uint8_t> bytes) {
    return decode_name(bytes, 932);
}

void set_archive_name_decoder(ByteDecoder decoder) {
    archive_name_decoder = std::move(decoder);
}

WolfArchive WolfArchive::open(const fs::path& path) {
    std::ifstream input(path, std::ios::binary | std::ios::ate);
    if (!input) throw std::runtime_error("cannot open WOLF archive: " + utf8(path));
    const auto size = input.tellg();
    if (size < std::streampos(24) ||
        static_cast<std::uint64_t>(size) > (std::numeric_limits<std::size_t>::max)())
        throw std::runtime_error("WOLF archive is too small");
    // v3 has only 24 header bytes. Inspect the available prefix before allocating
    // storage for a potentially large file in an unsupported format.
    const auto file_size = static_cast<std::size_t>(size);
    const auto prefix_size = (std::min)(file_size, header_size);
    std::array<std::uint8_t, header_size> prefix{};
    input.seekg(0);
    if (!input.read(reinterpret_cast<char*>(prefix.data()), prefix_size))
        throw std::runtime_error("cannot read WOLF archive header");
    if (prefix[0] == 'D' && prefix[1] == 'X' && little16(prefix.data() + 2) == 8) {
        if (file_size < 1088 || file_size > v8::max_archive_bytes)
            throw std::runtime_error("DX v8 archive size out of supported range");
        WolfArchive archive;
        archive.bytes.resize(file_size);
        std::copy_n(prefix.begin(), prefix_size, archive.bytes.begin());
        if (!input.read(reinterpret_cast<char*>(archive.bytes.data() + prefix_size),
                        file_size - prefix_size))
            throw std::runtime_error("cannot read DX v8 WOLF archive");
        const auto cp = little32(archive.bytes.data() + 40);
        const auto flags = little32(archive.bytes.data() + 44);
        if (flags != (350u << 16))
            throw std::runtime_error("unsupported DX v8 archive crypt profile");
        if (cp != 932)
            throw std::runtime_error("unsupported DX v8 archive code page");
        std::array<std::uint8_t, 15> p{};
        std::copy_n(archive.bytes.data() + 49, 15, p.begin());
        v8::decode_addresses(archive.bytes.data(), p);
        const auto meta_len = std::size_t(little32(archive.bytes.data() + 4));
        const auto d_start = little64(archive.bytes.data() + 8);
        const auto n_start = little64(archive.bytes.data() + 16);
        const auto f_start = little64(archive.bytes.data() + 24);
        const auto dir_start = little64(archive.bytes.data() + 32);
        if (d_start < 64 || d_start > n_start || n_start >= file_size ||
            file_size - n_start > v8::max_metadata_bytes || meta_len > v8::max_metadata_bytes ||
            f_start > dir_start || dir_start > meta_len)
            throw std::runtime_error("invalid DX v8 metadata bounds");
        archive.version = 8;
        archive.archive_mode = "WOLF RPG 3.50+ (DX v8)";
        archive.data_start = d_start;
        archive.name_table_start = n_start;
        archive.v8_huffman_kb = archive.bytes[48];
        const auto outer = v8::derive_key(p, true);
        v8::xor_inplace(std::span(archive.bytes).subspan(64, file_size - 128), outer, 64);
        const auto blen = v8::body_len(p, file_size);
        if (blen > file_size - 64) throw std::runtime_error("DX v8 AES body outside archive");
        v8::WolfAes aes(p);
        aes.crypt(std::span(archive.bytes).subspan(64, blen));
        aes.crypt(std::span(archive.bytes).subspan(static_cast<std::size_t>(n_start)));
        archive.v8_inner_key = v8::derive_key(p, false);
        Bytes meta_enc(archive.bytes.begin() + static_cast<std::ptrdiff_t>(n_start),
                       archive.bytes.end());
        v8::xor_inplace(meta_enc, archive.v8_inner_key, 0);
        const auto meta_huf = v8::decode_huffman(meta_enc, v8::max_metadata_bytes);
        const auto meta = v8::decode_lz_bounded(meta_huf, v8::max_metadata_bytes);
        if (meta.size() != meta_len) throw std::runtime_error("DX v8 metadata length mismatch");
        const auto names = std::span<const std::uint8_t>(meta.data(), static_cast<std::size_t>(f_start));
        const auto files = std::span<const std::uint8_t>(
            meta.data() + f_start, static_cast<std::size_t>(dir_start - f_start));
        const auto dirs = std::span<const std::uint8_t>(
            meta.data() + dir_start, meta.size() - static_cast<std::size_t>(dir_start));

        struct DirWork { std::size_t dir; std::string parent; std::size_t depth; };
        std::vector<DirWork> stack{{0, {}, 0}};
        std::unordered_set<std::size_t> seen_dirs, seen_files;
        std::uint64_t total_decoded = 0;
        std::size_t record_count = 0;
        while (!stack.empty()) {
            auto cur = std::move(stack.back());
            stack.pop_back();
            if (cur.depth > v8::max_depth || !seen_dirs.insert(cur.dir).second)
                throw std::runtime_error("DX v8 directory cycle or depth limit");
            if (cur.dir % 32 != 0 || cur.dir > dirs.size() || dirs.size()-cur.dir < 32)
                throw std::runtime_error("DX v8 directory record out of range");
            const auto* d = dirs.data() + cur.dir;
            const auto count = little64(d + 16);
            const auto first = little64(d + 24);
            if (first % 72 != 0 || count > v8::max_entries ||
                record_count + count > v8::max_entries ||
                first > files.size() || count * 72 > files.size() - first)
                throw std::runtime_error("DX v8 file table out of range");
            record_count += static_cast<std::size_t>(count);
            for (std::uint64_t i = 0; i < count; ++i) {
                const auto at = static_cast<std::size_t>(first + i * 72);
                if (!seen_files.insert(at).second)
                    throw std::runtime_error("DX v8 duplicate file record");
                const auto* f = files.data() + at;
                const auto name_at = little64(f);
                if (name_at > names.size() || names.size()-name_at < 4)
                    throw std::runtime_error("DX v8 name record out of range");
                const auto padded = std::size_t(little16(names.data() + name_at)) * 4;
                if (padded*2 > names.size()-name_at-4)
                    throw std::runtime_error("DX v8 name payload out of range");
                const auto* raw = names.data() + name_at + 4 + padded;
                const auto* end = std::find(raw, raw + padded, std::uint8_t(0));
                if (end == raw + padded) throw std::runtime_error("DX v8 unterminated name");
                auto name = decode_name(std::span<const std::uint8_t>(raw, end), cp);
                auto entry_path = join_component(cur.parent,name);
                const auto attrs = little64(f + 8);
                const auto address = little64(f + 40);
                if ((attrs & 0x400u) != 0) throw std::runtime_error("DX v8 reparse entry");
                const bool is_dir = (attrs & 0x10u) != 0;
                if (is_dir) {
                    archive.archive_entries.push_back({entry_path, 0, 0, true});
                    archive.payloads.push_back(std::nullopt);
                    stack.push_back({static_cast<std::size_t>(address), std::move(entry_path), cur.depth + 1});
                    continue;
                }
                const auto dec_size = little64(f + 48);
                const auto lz_raw = little64(f + 56);
                const auto huf_raw = little64(f + 64);
                if (dec_size > v8::max_member_bytes ||
                    total_decoded + dec_size > v8::max_total_decoded_bytes)
                    throw std::runtime_error("DX v8 decoded member budget exceeded");
                total_decoded += dec_size;
                std::optional<std::uint32_t> lz_sz, huf_sz;
                if (lz_raw != UINT64_MAX) {
                    if (lz_raw > v8::max_member_bytes) throw std::runtime_error("DX v8 lz size budget");
                    lz_sz = static_cast<std::uint32_t>(lz_raw);
                }
                if (huf_raw != UINT64_MAX) {
                    if (huf_raw > v8::max_member_bytes) throw std::runtime_error("DX v8 huffman size budget");
                    huf_sz = static_cast<std::uint32_t>(huf_raw);
                }
                const auto intermediate = lz_sz.value_or(static_cast<std::uint32_t>(dec_size));
                const std::size_t edge = std::size_t(archive.v8_huffman_kb) * 1024;
                const std::size_t middle = (archive.v8_huffman_kb != 255 && intermediate > edge * 2)
                                               ? (intermediate - edge * 2)
                                               : 0;
                const std::size_t stored_sz = huf_sz ? (std::size_t(*huf_sz) + middle) : intermediate;
                if (address > n_start-d_start || stored_sz > n_start-d_start-address)
                    throw std::runtime_error("DX v8 member payload outside data region");
                archive.archive_entries.push_back({entry_path, static_cast<std::uint32_t>(dec_size),
                                                   static_cast<std::uint32_t>(stored_sz), false});
                archive.payloads.push_back(WolfArchive::FilePayload{
                    address, static_cast<std::uint32_t>(dec_size),
                    static_cast<std::uint32_t>(stored_sz), lz_sz.has_value(), lz_sz, huf_sz});
                archive.file_entries.push_back(archive.archive_entries.size() - 1);
            }
        }
        return archive;
    }
    if (prefix[0] == 'D' && prefix[1] == 'X' && little16(prefix.data() + 2) > 5)
        throw std::runtime_error("unsupported DX archive version " +
                                 std::to_string(little16(prefix.data() + 2)));
    const auto detected = detect_header(std::span(prefix).first(prefix_size), file_size);
    WolfArchive archive;
    archive.bytes.resize(file_size);
    std::copy_n(prefix.begin(), prefix_size, archive.bytes.begin());
    if (!input.read(reinterpret_cast<char*>(archive.bytes.data() + prefix_size),
                    file_size - prefix_size))
        throw std::runtime_error("cannot read WOLF archive");
    archive.version = detected.header.version;
    archive.key = detected.key;
    archive.archive_mode = detected.mode;
    archive.data_start = detected.header.data_start;
    archive.name_table_start = detected.header.name_table_start;

    const auto encrypted_tables = std::span<const std::uint8_t>(
        archive.bytes.data() + archive.name_table_start, detected.header.table_size);
    const auto tables = xor_bytes(encrypted_tables, archive.key,
                                  detected.header.version < 5 ? archive.name_table_start : 0);
    std::unordered_set<std::uint32_t> visited;
    std::uint64_t total_decoded=0;
    walk_directory(tables, detected.header, 0, {}, visited, archive.archive_entries,
                   archive.file_entries, archive.payloads,0,total_decoded);
    return archive;
}

std::vector<std::uint8_t> WolfArchive::read(std::string_view source_path) const {
    const auto path = normalize_path(source_path);
    const auto found = std::find_if(file_entries.begin(), file_entries.end(), [&](std::size_t index) {
        return archive_entries[index].path == path;
    });
    if (found == file_entries.end()) throw std::runtime_error("file not found in WOLF archive: " + path);
    return read_entry(*found);
}

std::vector<std::uint8_t> WolfArchive::read_entry(std::size_t index) const {
    if(index>=archive_entries.size()||index>=payloads.size())throw std::runtime_error("WOLF archive entry index out of range");
    const auto& path=archive_entries[index].path;
    const auto& payload = payloads[index];
    if (!payload) throw std::runtime_error("directory cannot be read as a file: " + path);
    const auto data_position = std::uint64_t(data_start) + payload->data_address;
    if (data_position > name_table_start || payload->stored_size > name_table_start - data_position)
        throw std::runtime_error("WOLF archive file payload is outside the archive: " + path);
    const auto encrypted = std::span<const std::uint8_t>(
        bytes.data() + data_position, payload->stored_size);
    if (version == 8) {
        Bytes decoded(encrypted.begin(), encrypted.end());
        v8::xor_inplace(decoded, v8_inner_key, payload->data_size);
        if (payload->huffman_size) {
            const auto h = std::size_t(*payload->huffman_size);
            const auto size = std::size_t(payload->lz_size.value_or(payload->data_size));
            const auto edge = std::size_t(v8_huffman_kb) * 1024;
            const auto expected = (v8_huffman_kb != 255) ? (std::min)(size, edge * 2) : size;
            if (h > decoded.size()) throw std::runtime_error("DX v8 huffman slice out of range: " + path);
            auto expanded = v8::decode_huffman(std::span(decoded).first(h), expected);
            if (v8_huffman_kb != 255 && size > edge * 2) {
                if (expanded.size() != edge * 2 || decoded.size() - h != size - edge * 2)
                    throw std::runtime_error("DX v8 partial huffman size mismatch: " + path);
                Bytes joined;
                joined.reserve(size);
                joined.insert(joined.end(), expanded.begin(), expanded.begin() + static_cast<std::ptrdiff_t>(edge));
                joined.insert(joined.end(), decoded.begin() + static_cast<std::ptrdiff_t>(h), decoded.end());
                joined.insert(joined.end(), expanded.begin() + static_cast<std::ptrdiff_t>(edge), expanded.end());
                decoded = std::move(joined);
            } else {
                if (expanded.size() != size)
                    throw std::runtime_error("DX v8 huffman member size mismatch: " + path);
                decoded = std::move(expanded);
            }
        }
        if (payload->lz_size) decoded = v8::decode_lz_bounded(decoded, payload->data_size);
        if (decoded.size() != payload->data_size)
            throw std::runtime_error("DX v8 member size mismatch: " + path);
        return decoded;
    }
    const auto key_position = version < 5 ? data_position : payload->data_size;
    const auto decoded = xor_bytes(encrypted, key, static_cast<std::size_t>(key_position));
    if (payload->compressed) return decode_lz(decoded, payload->data_size);
    if (decoded.size() != payload->data_size)
        throw std::runtime_error("uncompressed WOLF archive size mismatch: " + path);
    return decoded;
}

void WolfArchive::extract_to(const fs::path& output) const {
    if(fs::is_symlink(archive_io_path(output)))throw std::runtime_error("WOLF output directory link rejected");
    // Preflight path collisions before materializing the first file.
    std::unordered_set<std::string> written;
    for(const auto& entry:archive_entries){
        if(!written.insert(fold_archive_path(entry.path)).second)throw std::runtime_error("duplicate WOLF archive path");
        (void)safe_output_path(output,entry.path);
    }
    fs::create_directories(archive_io_path(output));
    for (std::size_t i=0;i<archive_entries.size();++i) {
        const auto& entry=archive_entries[i];
        const auto destination = archive_io_path(safe_output_path(output, entry.path));
        if (entry.directory) {
            fs::create_directories(destination);
            continue;
        }
        fs::create_directories(destination.parent_path());
        std::ofstream file(destination, std::ios::binary | std::ios::trunc);
        if (!file) throw std::runtime_error("cannot create extracted WOLF file: " + entry.path);
        const auto data = read_entry(i); // known index: no linear scan for each extracted file
        if (!data.empty())
            file.write(reinterpret_cast<const char*>(data.data()),
                       static_cast<std::streamsize>(data.size()));
        if (!file) throw std::runtime_error("cannot write extracted WOLF file: " + entry.path);
    }
}
} // namespace wolf
