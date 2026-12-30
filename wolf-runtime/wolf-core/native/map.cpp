// Modified by Yuri VNSVault (2026-12-31): bounded map and argument decoding. Upstream Apache-2.0 license retained.
#include "wolf.hpp"
#include <lz4.h>

#include <algorithm>
#include <bit>
#include <fstream>
#include <span>
#include <stdexcept>
#include <string_view>
#include <utility>

namespace wolf {
namespace {
constexpr uint32_t max_bytes = 64 * 1024 * 1024;
constexpr uint8_t map_prefix[] = {0,0,0,0,0,0,0,0,0,0,'W','O','L','F','M',0,0x55,0,0,0,0x67,0,0,0,0x69};
constexpr uint8_t db_prefix[] = {0,'W',0,0,'O','L','U','F','M',0,0xc4};
constexpr std::string_view notice_prefix("Extracting data from encrypted files violates the guidelines.\0", 62);

void strip_notice(std::vector<uint8_t>& data) {
    if (data.size() >= notice_prefix.size() &&
        std::equal(notice_prefix.begin(), notice_prefix.end(),
                   reinterpret_cast<const char*>(data.data()))) {
        data.erase(data.begin(), data.begin() + static_cast<std::ptrdiff_t>(notice_prefix.size()));
    }
}

uint32_t little(const uint8_t* b) {
    return b[0] | (uint32_t(b[1]) << 8) | (uint32_t(b[2]) << 16) | (uint32_t(b[3]) << 24);
}

struct MapPayload {
    std::vector<uint8_t> data;
    uint32_t version = 0;
};

MapPayload unpack_map(const fs::path& path) {
    std::ifstream in(path, std::ios::binary | std::ios::ate);
    if (!in) throw std::runtime_error("Cannot read map: " + utf8(path.filename()));
    const auto size = in.tellg();
    if (size < std::streampos(25)) throw std::runtime_error("Map header is truncated");
    // Reject oversized loose files before allocating or copying attacker-
    // declared input. The extra bytes cover the maximum format header/notice.
    if (size > std::streampos(max_bytes+33+notice_prefix.size()))
        throw std::runtime_error("Map file exceeds 64 MiB data limit");
    std::vector<uint8_t> file(static_cast<size_t>(size));
    in.seekg(0);
    if (!in.read(reinterpret_cast<char*>(file.data()), size))
        throw std::runtime_error("Cannot read map: " + utf8(path.filename()));
    strip_notice(file);
    if (file.size() < 25 ||
        !std::equal(std::begin(map_prefix), std::begin(map_prefix) + 16, file.begin()) ||
        (file[16] != 0 && file[16] != 0x55) || little(file.data() + 20) < 0x64)
        throw std::runtime_error("Invalid or unsupported map header: " + utf8(path.filename()));
    const auto version = little(file.data() + 20);
    if (version == 0x64) {
        if (file.size()-25>max_bytes) throw std::runtime_error("Legacy map data exceeds 64 MiB limit");
        return {{file.begin() + 25, file.end()}, version};
    }
    if (version < 0x65 || file.size() < 33)
        throw std::runtime_error("Unsupported map version: " + utf8(path.filename()));
    const auto raw = little(file.data() + 25);
    const auto packed = little(file.data() + 29);
    if (raw < 4 || raw > max_bytes || !packed || packed > max_bytes ||
        file.size() != 33ull + packed)
        throw std::runtime_error("Compressed map size mismatch");
    std::vector<uint8_t> data(raw);
    if (LZ4_decompress_safe(reinterpret_cast<const char*>(file.data() + 33),
                            reinterpret_cast<char*>(data.data()), int(packed), int(raw)) != int(raw))
        throw std::runtime_error("Invalid compressed map");
    return {std::move(data), version};
}

class Reader {
    std::span<const uint8_t> bytes;
    size_t pos = 0;
    uint32_t budget = 1'000'000;
    bool extended = false;

public:
    explicit Reader(std::span<const uint8_t> data, bool extended_format = false)
        : bytes(data), extended(extended_format) {}
    [[noreturn]] void fail(std::string_view reason) const {
        throw std::runtime_error(std::string(reason) + " at unpacked offset " + std::to_string(pos));
    }
    size_t left() const { return bytes.size() - pos; }
    std::span<const uint8_t> take(size_t n) {
        if (n > left()) fail("Truncated data");
        auto result = bytes.subspan(pos, n);
        pos += n;
        return result;
    }
    uint8_t byte() { return take(1)[0]; }
    uint32_t word() { return little(take(4).data()); }
    void expect(uint8_t value) {
        const auto actual = byte();
        if (actual != value)
            fail("Unexpected marker, expected " + std::to_string(value) +
                 ", got " + std::to_string(actual));
    }
    uint32_t records(uint32_t count) {
        if (count > budget) fail("Record limit exceeded");
        budget -= count;
        return count;
    }
    Args args(uint32_t n) {
        if (n>left()/sizeof(uint32_t)) fail("Truncated numeric arguments");
        Args result;
        result.reserve(n);
        for (uint32_t i = 0; i < n; ++i) result.push_back(std::bit_cast<std::int32_t>(word()));
        return result;
    }
    std::string text() {
        const auto n = word();
        if (!n || n > 1024 * 1024) fail("Bad string length");
        auto s = take(n - 1);
        expect(0);
        try {
            return decode_text(s);
        } catch (const std::exception&) {
            fail("Invalid text encoding");
        }
    }
    Route route() {
        Route result;
        auto settings = take(result.settings.size());
        std::copy(settings.begin(), settings.end(), result.settings.begin());
        for (auto n = records(word()); n; --n) {
            auto code = byte();
            result.steps.push_back({code, args(byte())});
            expect(1);
            expect(0);
        }
        return result;
    }
    Command command() {
        auto count = byte();
        if (!count) fail("Missing opcode");
        Command c;
        c.opcode = word();
        c.args = args(count - 1);
        c.indent = byte();
        for (auto n = records(byte()); n; --n) c.texts.push_back(text());
        auto flag = byte();
        if (flag == 1) c.route = route();
        else if (flag != 0) fail("Unknown route flag");
        if (extended) take(byte());
        return c;
    }
    Page page() {
        Page p;
        expect(0x79);
        p.chip = std::bit_cast<std::int32_t>(word());
        p.graphic = text();
        p.direction = byte();
        p.pattern = byte();
        p.opacity = byte();
        byte(); // blend
        p.trigger = byte();
        for (auto& c : p.conditions) c = byte();
        for (auto& v : p.variables) v = std::bit_cast<std::int32_t>(word());
        for (auto& v : p.thresholds) v = std::bit_cast<std::int32_t>(word());
        p.route = route();
        for (auto n = records(word()); n; --n) {
            auto c = command();
            c.source_index = p.commands.size();
            p.commands.push_back(std::move(c));
        }
        take(4); // page metadata
        p.shadow = byte();
        p.range_x = byte();
        p.range_y = byte();
        expect(0x7a);
        return p;
    }
    Event event() {
        Event e;
        expect(0x6f);
        if (word() != 12345) fail("Event signature mismatch");
        e.id = word();
        e.name = text();
        e.x = word();
        e.y = word();
        auto pages = records(word());
        take(4);
        while (pages--) e.pages.push_back(page());
        expect(0x70);
        return e;
    }
};
} // namespace

std::string utf8(const fs::path& path) {
    auto s = path.u8string();
    return {reinterpret_cast<const char*>(s.data()), s.size()};
}

Map read_map(const fs::path& path, bool full) {
    const auto payload = unpack_map(path);
    const auto& data = payload.data;
    Reader r(data, payload.version >= 0x67);
    r.text();
    Map map;
    map.tileset = r.word();
    map.width = r.word();
    map.height = r.word();
    map.event_count = r.word();
    if (payload.version >= 0x67) r.word(); // additional layer metadata
    map.layers = payload.version >= 0x67 ? r.word() : 3;
    const auto cells = std::uint64_t(map.width) * map.height;
    const bool omitted_tiles = r.left() >= 4 &&
        little(data.data() + (data.size() - r.left())) == 0xffffffffu;
    // Bound both tile storage (at most 64 MiB) and per-cell work such as
    // pathfinding, including maps with no tile payload to check against.
    constexpr uint32_t max_layers = 16;
    constexpr auto max_cells = max_bytes / sizeof(uint32_t) / max_layers;
    if (!cells || cells > max_cells || !map.layers || map.layers > max_layers || !r.left() ||
        (!omitted_tiles && cells > (r.left() - 1) / 4 / map.layers))
        r.fail("Invalid map dimensions");
    if (!full) return map;
    map.tiles.resize(static_cast<size_t>(cells * map.layers), 0);
    if (omitted_tiles) {
        r.word();
    } else {
        for (auto& tile : map.tiles) tile = r.word();
    }
    for (auto n = r.records(map.event_count); n; --n) map.events.push_back(r.event());
    r.expect(0x66);
    if (r.left()) r.fail("Trailing map data");
    return map;
}

static std::vector<uint8_t> raw_database(const fs::path& path) {
    const auto bytes = fs::file_size(path);
    if (!bytes || bytes > max_bytes) throw std::runtime_error("Invalid database size");
    std::vector<uint8_t> buffer(static_cast<size_t>(bytes));
    std::ifstream stream(path, std::ios::binary);
    if (!stream.read(reinterpret_cast<char*>(buffer.data()), buffer.size()))
        throw std::runtime_error("Incomplete database");
    strip_notice(buffer);
    return buffer;
}

static void database_header(Reader& r, uint8_t version) {
    for (size_t i = 0; i < std::size(db_prefix) - 1; ++i) r.expect(db_prefix[i]);
    r.expect(version);
}

static std::vector<uint8_t> decompress_lz4_tail(std::span<const uint8_t> bytes, size_t offset) {
    if (bytes.size() < offset + 8) throw std::runtime_error("Truncated LZ4 header");
    const auto raw = little(bytes.data() + offset);
    const auto packed = little(bytes.data() + offset + 4);
    if (raw < 4 || raw > max_bytes || !packed || packed > max_bytes ||
        bytes.size() != offset + 8ull + packed)
        throw std::runtime_error("Compressed size mismatch");
    std::vector<uint8_t> data(raw);
    if (LZ4_decompress_safe(reinterpret_cast<const char*>(bytes.data() + offset + 8),
                            reinterpret_cast<char*>(data.data()), int(packed), int(raw)) != int(raw))
        throw std::runtime_error("Invalid LZ4 block");
    return data;
}

static void decrypt_legacy_dat(std::vector<uint8_t>& bytes, std::array<size_t, 3> seeds) {
    constexpr size_t stride[] = {1, 2, 5};
    for (size_t stream = 0; stream < 3; ++stream) {
        uint32_t state = bytes[seeds[stream]];
        for (size_t i = 10; i < bytes.size(); i += stride[stream]) {
            state = 214013u * state + 2531011u;
            bytes[i] ^= uint8_t((state >> 28) & 7);
        }
    }
}

TileSet read_tileset(const fs::path& data, uint32_t index) {
    auto bytes = raw_database(asset(data, "BasicData/TileSetData.dat", ".dat"));
    if (bytes.size() < 16) throw std::runtime_error("Truncated tileset header");
    // Plain and encoded database wrappers both precede the version byte.
    // The encoded payload uses three interleaved legacy PRNG sequences.
    if (bytes.front()) {
        decrypt_legacy_dat(bytes, {0, 3, 9});
    } else {
        for (size_t i = 0; i < 10; ++i) {
            if (i == 6 && !bytes[i]) continue;
            if (bytes[i] != db_prefix[i]) throw std::runtime_error("Invalid tileset header");
        }
    }
    Reader r(bytes);
    r.take(10);
    const auto version = r.byte();
    if (version != 208 && version != 209 && version != 210 && version != 211)
        r.fail("Unsupported tileset version");
    auto count = r.records(r.word());
    if (index >= count) r.fail("Unknown tileset");
    TileSet selected;
    for (uint32_t i = 0; i < count; ++i) {
        TileSet set;
        set.slots = version == 208 ? 8 : version == 209 ? 16 : 32;
        r.text();
        set.base = r.text();
        for (size_t slot = 1; slot < set.slots; ++slot) set.automatic[slot] = r.text();
        r.expect(0xff);
        const auto tags = r.take(r.word());
        r.expect(0xff);
        auto n = r.records(r.word());
        if (n>r.left()/sizeof(uint32_t)) r.fail("Truncated tileset flags");
        if (i == index) {
            set.tags.assign(tags.begin(), tags.end());
            set.flags.resize(n);
            for (auto& value : set.flags) value = r.word();
            selected = std::move(set);
        } else r.take(n * 4);
    }
    r.expect(0xcf);
    if (r.left()) r.fail("Unexpected tileset trailer");
    return selected;
}

namespace {
void skip_strings(Reader& r) {
    for (auto n = r.records(r.word()); n; --n) r.text();
}
void skip_numbers(Reader& r) {
    r.take(4 * r.records(r.word()));
}

std::vector<Table> project_tables(const fs::path& path) {
    auto bytes = raw_database(path);
    Reader r(bytes);
    std::vector<Table> result;
    for (auto n = r.records(r.word()); n; --n) {
        auto& t = result.emplace_back();
        t.name = r.text();
        for (auto i = r.records(r.word()); i; --i) t.field_names.push_back(r.text());
        for (auto i = r.records(r.word()); i; --i) t.row_names.push_back(r.text());
        r.text(); // memo
        r.take(r.word());
        skip_strings(r);
        for (auto i = r.records(r.word()); i; --i) skip_strings(r);
        for (auto i = r.records(r.word()); i; --i) skip_numbers(r);
        t.defaults = r.args(r.records(r.word()));
    }
    if (r.left()) r.fail("Unexpected project trailer");
    return result;
}

std::vector<Table> read_tables(const fs::path& path, std::optional<std::vector<Table>> project) {
    auto raw_bytes = raw_database(path);
    if (raw_bytes.size() < 11) throw std::runtime_error("Missing database header");
    const bool encoded = raw_bytes.front() != 0;
    if (encoded) decrypt_legacy_dat(raw_bytes, {0, 3, 9});
    const auto version = raw_bytes[10];
    const bool compressed = !encoded && version == 0xc4;
    if (compressed && !std::equal(std::begin(db_prefix), std::end(db_prefix), raw_bytes.begin()))
        throw std::runtime_error("Invalid or unsupported header: " + utf8(path.filename()));
    const auto bytes = compressed ? decompress_lz4_tail(raw_bytes, 11) : std::move(raw_bytes);
    Reader r(bytes);
    if (!compressed) {
        if (encoded) {
            r.take(10);
            if (r.byte() != 0xc1) r.fail("Unsupported encoded database version");
        } else if (version == 0xc1 && bytes[6] == 0) {
            constexpr uint8_t legacy[] = {0,'W',0,0,'O','L',0,'F','M',0,0xc1};
            for (auto byte : legacy) r.expect(byte);
        } else database_header(r, 0xc2);
    }
    auto count = r.records(r.word());
    if (project && count != project->size()) r.fail("Database/project mismatch");
    auto result = project ? std::move(*project) : std::vector<Table>(count);
    for (size_t idx = 0; idx < result.size(); ++idx) {
        auto& t = result[idx];
        if (r.word() != 0xfffffffeu) r.fail("Invalid table header");
        const auto kind = r.word();
        t.row_mode = kind;
        if (kind == 2 && idx > 0) t.linked_state = int(idx - 1);
        if (kind >= 20000 && kind < 30000) t.linked_table = int(kind - 20000);
        if (kind >= 30000 && kind < 40000) t.linked_state = int(kind - 30000);
        const auto field_count = r.records(r.word());
        if (kind == 120000) r.text(); // WOLF 3.50+ CSV/external table path
        t.fields = r.args(field_count);
        uint32_t numeric = 0, strings = 0;
        for (auto id : t.fields) {
            if (id >= 1000 && id < 2000) ++numeric;
            else if (id >= 2000 && id < 3000) ++strings;
            else r.fail("Unknown database column");
        }
        for (auto rows = r.records(r.word()); rows; --rows) {
            t.numbers.push_back(r.args(numeric));
            auto& row = t.strings.emplace_back();
            for (uint32_t i = 0; i < strings; ++i) row.push_back(r.text());
        }
    }
    r.expect(version);
    if (r.left()) r.fail("Unexpected table trailer");
    return result;
}

std::vector<Table> tables(const fs::path& data, const std::string& base) {
    if (base != "BasicData/SysDatabase" && !fs::exists(data / (base + ".dat"))) return {};
    const auto path = asset(data, base + ".dat", ".dat");
    if (!fs::exists(data / (base + ".project"))) return read_tables(path, std::nullopt);
    return read_tables(path, project_tables(asset(data, base + ".project", ".project")));
}

std::vector<Common> common_events(const fs::path& data) {
    constexpr uint8_t prefix_93[] = {0,'W',0,0,'O','L','U','F','C',0,0x93};
    constexpr uint8_t prefix_cc[] = {0,'W',0,0,'O','L','U','F','C',0,0xcc};
    constexpr uint8_t legacy_prefix[] = {0,'W',0,0,'O','L',0,'F','C',0,0x8f};
    if (!fs::exists(data / "BasicData/CommonEvent.dat")) return {};
    const auto path = asset(data, "BasicData/CommonEvent.dat", ".dat");
    auto raw_bytes = raw_database(path);
    if (raw_bytes.size() < sizeof(legacy_prefix))
        throw std::runtime_error("Truncated common event header");
    const bool encoded = raw_bytes.front() != 0;
    if (encoded) decrypt_legacy_dat(raw_bytes, {0, 8, 6});
    const bool legacy = (encoded && raw_bytes[10] == 0x8f) ||
                        std::equal(raw_bytes.begin(), raw_bytes.begin() + sizeof(legacy_prefix),
                                   std::begin(legacy_prefix));
    const bool ver_93 = std::equal(raw_bytes.begin(), raw_bytes.begin() + sizeof(prefix_93),
                                   std::begin(prefix_93));
    const bool ver_cc = std::equal(raw_bytes.begin(), raw_bytes.begin() + sizeof(prefix_cc),
                                   std::begin(prefix_cc));
    if (!legacy && !ver_93 && !ver_cc)
        throw std::runtime_error("Invalid or unsupported header: CommonEvent.dat");
    auto bytes = legacy ? std::move(raw_bytes) : decompress_lz4_tail(raw_bytes, sizeof(prefix_93));
    Reader r(bytes, !legacy); // Both 0x93 and 0xcc include the per-command extension length.
    if (legacy) r.take(sizeof(legacy_prefix));
    std::vector<Common> result;
    for (auto n = r.records(r.word()); n; --n) {
        r.expect(0x8e);
        Common c;
        c.id = r.word();
        c.trigger = r.byte();
        c.condition_address = std::bit_cast<std::int32_t>(r.word());
        c.condition_value = std::bit_cast<std::int32_t>(r.word());
        c.numeric = r.byte();
        c.strings = r.byte();
        c.name = r.text();
        for (auto k = r.records(r.word()); k; --k) {
            auto cmd = r.command();
            cmd.source_index = c.program.size();
            c.program.push_back(std::move(cmd));
        }
        r.text();
        r.text(); // memo
        r.expect(0x8f);
        skip_strings(r);
        r.take(r.word());
        for (auto i = r.records(r.word()); i; --i) skip_strings(r);
        for (auto i = r.records(r.word()); i; --i) skip_numbers(r);
        skip_numbers(r);
        r.expect(0x90);
        r.word(); // color
        for (int i = 0; i < 100; ++i) r.text();
        r.expect(0x91);
        r.text();
        const auto tail = r.byte();
        if (tail == 0x92) {
            r.text();
            c.result = std::bit_cast<std::int32_t>(r.word());
            r.expect(0x92);
        } else if (tail == 0x91) {
            c.result = -1;
        } else {
            r.fail("Unexpected common event tail marker");
        }
        result.push_back(std::move(c));
    }
    r.expect(legacy ? 0x8f : 0x92);
    if (r.left()) r.fail("Unexpected common event trailer");
    return result;
}
} // namespace

GameData::GameData(const fs::path& data)
    : user(tables(data, "BasicData/DataBase")),
      state(tables(data, "BasicData/CDataBase")),
      system(tables(data, "BasicData/SysDatabase")), common(common_events(data)) {
    // Resolve links before growing any rows. A variable table can refer
    // to another variable table declared later in the same file.
    std::vector<size_t> counts(state.size());
    std::vector<uint8_t> marks(state.size());
    for (size_t i = 0; i < state.size(); ++i) {
        std::vector<size_t> chain;
        size_t count = 0;
        for (size_t j = i; ; ) {
            if (j >= state.size() || marks[j] == 1)
                throw std::runtime_error("Invalid variable database link");
            if (marks[j] == 2) { count = counts[j]; break; }
            chain.push_back(j);
            marks[j] = 1;
            const auto& table = state[j];
            if (table.linked_state >= 0) {
                j = size_t(table.linked_state);
                continue;
            }
            if (table.linked_table >= 0) count = user.at(table.linked_table).numbers.size();
            break;
        }
        for (auto it = chain.rbegin(); it != chain.rend(); ++it) {
            count = std::max(count,state[*it].numbers.size());
            counts[*it] = count;
            marks[*it] = 2;
        }
    }
    size_t remaining = 1000000;
    for (size_t i = 0; i < state.size(); ++i) {
        auto& t = state[i];
        const auto extra = counts[i] - t.numbers.size();
        if (!extra) continue;
        const auto fields = std::max<size_t>(1,t.fields.size());
        if (extra > remaining / fields) throw std::runtime_error("Linked tables too large");
        remaining -= extra * fields;
        const auto strings = size_t(std::count_if(t.fields.begin(),t.fields.end(),
                                                   [](int key) { return key >= 2000; }));
        Args defaults(t.fields.size()-strings);
        if (t.defaults.size() == t.fields.size()) {
            for (size_t field=0; field<t.fields.size(); ++field)
                if (t.fields[field] < 2000) defaults.at(t.fields[field]-1000) = t.defaults[field];
        }
        t.numbers.resize(counts[i],defaults);
        t.strings.resize(counts[i],std::vector<std::string>(strings));
    }
}

std::vector<Table> system_tables(const fs::path& path) {
    return read_tables(path, std::nullopt);
}

Startup read_startup(const fs::path& data, const std::vector<Table>& system) {
    if (system.size() <= 7 || system[7].numbers.empty() || system[7].numbers[0].size() < 3)
        throw std::runtime_error("Missing startup position in SysDatabase table 7");
    const auto& pos = system[7].numbers[0];
    if (pos[0] < 0 || size_t(pos[0]) >= system[0].strings.size() ||
        system[0].strings[pos[0]].empty() || pos[1] < 0 || pos[2] < 0)
        throw std::runtime_error("Invalid initial map or position");
    auto bytes = raw_database(asset(data, "BasicData/Game.dat", ".dat"));
    if (bytes.size() < 10) throw std::runtime_error("Truncated game header");
    const bool encoded = bytes.front() != 0;
    if (encoded) {
        auto try_seeds = [&](std::array<size_t,3> seeds) -> std::optional<std::vector<uint8_t>> {
            auto candidate = bytes;
            decrypt_legacy_dat(candidate, seeds);
            if (candidate.size() < 14) return std::nullopt;
            const auto length = uint32_t(candidate[10]) | (uint32_t(candidate[11]) << 8) |
                                (uint32_t(candidate[12]) << 16) | (uint32_t(candidate[13]) << 24);
            if (length < 8 || length > 200 || size_t(length) + 14 > candidate.size()) return std::nullopt;
            const auto type = candidate[14];
            if (type != 16 && type != 32 && type != 40 && type != 48) return std::nullopt;
            return candidate;
        };
        auto decoded = try_seeds({0, 8, 6});
        if (!decoded) decoded = try_seeds({0, 3, 9});
        if (!decoded) throw std::runtime_error("Unsupported encrypted Game.dat");
        bytes = std::move(*decoded);
    }
    Reader r(bytes);
    if (encoded) {
        r.take(10);
    } else {
        for (auto b : {0,87,0,0,79,76,0,70,77}) r.expect(uint8_t(b));
        const auto encoding = r.byte();
        if (encoding != 0 && encoding != 0x55) r.fail("Unsupported game header");
    }
    auto config = r.take(r.word());
    std::string hero;
    std::array<std::string,4> fonts;
    const auto strings = r.records(r.word());
    for (uint32_t i = 0; i < strings; ++i) {
        if (i == 7) hero = r.text();
        else if (i >= 3 && i <= 6) {
            try { fonts[i-3] = r.text(); }
            catch (const std::exception&) { fonts[i-3].clear(); }
        } else r.take(r.word());
    }
    r.take(8);
    auto count = r.records(r.word());
    auto words = r.take(count * 2);
    // Older games predate explicit size words; their logical canvas is 20x15 tiles.
    int width = 0, height = 0;
    if (count >= 18) {
        width = words[32] | (words[33] << 8);
        height = words[34] | (words[35] << 8);
    } else if (!config.empty() &&
               (config[0] == 16 || config[0] == 32 || config[0] == 40 || config[0] == 48)) {
        width = 20 * config[0];
        height = 15 * config[0];
    }
    if (!width || !height || width > 8192 || height > 8192) r.fail("Unsupported game resolution");
    const int version = count > 18 ? words[36] | (words[37] << 8) : 0;
    if (config.size() < 8 || (config[0] != 16 && config[0] != 32 && config[0] != 40 && config[0] != 48) ||
        (config[1] != 4 && config[1] != 8) || (config[7] != 3 && config[7] != 5))
        r.fail("Unsupported game sprite geometry");
    Startup startup{system[0].strings[pos[0]][0], pos[1], pos[2], width, height, version, pos[0],
                    config[0], config[1], config[7], std::move(hero)};
    startup.move_directions = config[2] == 8 ? 8 : 4;
    startup.fonts = std::move(fonts);
    startup.legacy_page_switch_erase = count <= 18;
    // Older Game.dat files predate the custom speed table. Game.exe keeps
    // its normal tile-size-proportional defaults in that case.
    const int speed_base = std::max(1, int(config[0]) / 16);
    for (size_t i = 0; i < startup.hero_speeds.size(); ++i) {
        startup.hero_speeds[i] = speed_base << i;
        startup.event_speeds[i] = speed_base << i;
    }
    if (count >= 15) {
        for (size_t i = 0; i < startup.hero_speeds.size(); ++i) {
            const auto offset = 2 + 4*i;
            startup.hero_speeds[i] = words[offset] | (words[offset+1] << 8);
            startup.event_speeds[i] = words[offset+2] | (words[offset+3] << 8);
        }
    }
    if (config.size() > 8 && config[8] == 0) startup.step_width = 1;
    return startup;
}

std::vector<std::string> map_paths(const fs::path& path) {
    auto tables = system_tables(path);
    if (tables.empty() || tables[0].fields.empty() || tables[0].fields.front() != 2000)
        throw std::runtime_error("Unsupported map table schema");
    std::vector<std::string> paths;
    for (auto& row : tables[0].strings) paths.push_back(std::move(row.at(0)));
    return paths;
}
} // namespace wolf
