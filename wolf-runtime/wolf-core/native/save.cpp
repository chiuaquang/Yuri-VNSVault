// Modified by Yuri VNSVault (2026-12-31): legacy expandable WCS table round-trips and title-map saves. Upstream Apache-2.0 license retained.
#include "world.hpp"
#include <lz4.h>

#include <algorithm>
#include <bit>
#include <fstream>
#include <random>
#include <stdexcept>
#include <utility>

namespace wolf {
namespace {
constexpr size_t max_bytes = 16*1024*1024;
constexpr size_t max_slots = 256;
constexpr uint32_t format = 0x01534357; // WCS, version 1. Not a native Game.exe save.
uint64_t hash_bytes(std::string_view data) {
    uint64_t hash = 14695981039346656037ull;
    for (unsigned char byte : data) hash = (hash ^ byte)*1099511628211ull;
    return hash;
}

struct Writer {
    std::vector<uint8_t> bytes;
    void word(uint32_t v) {
        if (bytes.size() > max_bytes-4) throw std::length_error("Save too large");
        for (int i=0; i<4; ++i) bytes.push_back(uint8_t(v >> (8*i)));
    }
    void size(size_t count) {
        if (count > max_bytes) throw std::length_error("Save field too large");
        word(uint32_t(count));
    }
    void text(const std::string& v) {
        size(v.size());
        if (v.size() > max_bytes-bytes.size()) throw std::length_error("Save too large");
        bytes.insert(bytes.end(),v.begin(),v.end());
    }
};

struct Reader {
    std::span<const uint8_t> bytes;
    uint32_t word() {
        if (bytes.size() < 4) throw std::runtime_error("Short save");
        uint32_t v = 0;
        for (int i=0; i<4; ++i) v |= uint32_t(bytes[i]) << (8*i);
        bytes = bytes.subspan(4);
        return v;
    }
    int number() { return std::bit_cast<int32_t>(word()); }
    uint32_t count(size_t limit) {
        auto n = word();
        if (n > limit) throw std::runtime_error("Invalid save count");
        return n;
    }
    std::string text() {
        const auto size = count(1<<20);
        if (size > bytes.size()) throw std::runtime_error("Short save string");
        std::string v(reinterpret_cast<const char*>(bytes.data()),size);
        bytes = bytes.subspan(size);
        return v;
    }
    void match(size_t n) {
        if (word() != n) throw std::runtime_error("Save layout mismatch");
    }
};

fs::path slot_file(const fs::path& directory, const std::string& key) {
    return directory / (std::to_string(hash_bytes(key)) + ".wcs");
}

uint32_t checksum(std::span<const uint8_t> data) {
    return uint32_t(hash_bytes({reinterpret_cast<const char*>(data.data()),data.size()}));
}
} // namespace

fs::path game_save_dir(const fs::path& base, const fs::path& game) {
    if (base.empty()) return {};
    auto root = fs::weakly_canonical(game);
    if (fs::is_regular_file(root)) root = root.parent_path();
    return base / std::to_string(hash_bytes(utf8(root)));
}

std::string World::save_key(int raw) {
    if (auto* name = string_variable(raw)) {
        auto key = *name;
        std::replace(key.begin(),key.end(),'\\','/');
        if (key.empty() || key.size()>1024 || key.front()=='/' ||
            key.find("..")!=std::string::npos || key.find(':')!=std::string::npos ||
            key.find('\0')!=std::string::npos) return {};
        return key;
    }
    const int slot = value(raw);
    if (slot < 0) return {};
    return "Save/SaveData" + std::string(slot<10 ? "0" : "") + std::to_string(slot) + ".sav";
}

bool World::fetch_slot(const std::string& key) try {
    if (save_dir.empty() || slots.contains(key)) return true;
    const auto file = slot_file(save_dir,key);
    if (!fs::exists(file)) return true;
    if (slots.size() >= max_slots || fs::is_symlink(file) || !fs::is_regular_file(file)) return false;
    const auto size = fs::file_size(file);
    if (size < 16 || size > max_bytes) return false;
    std::vector<uint8_t> bytes(static_cast<size_t>(size));
    std::ifstream in(file,std::ios::binary);
    if (!in.read(reinterpret_cast<char*>(bytes.data()),std::streamsize(size))) return false;
    Reader r{bytes};
    r.match(format);
    auto expected = r.word();
    if (expected != checksum(r.bytes) || r.text() != key) return false;
    SaveSlot slot;
    for (auto i=r.count(200000); i; --i) {
        const int address = r.number();
        if (!(address >= 2000000 && address < 3000000) &&
            !(address >= 9000000 && address < 9001000) &&
            !(address >= 1100000000 && address < 1200000000)) return false;
        slot.numbers.emplace(address,r.number());
    }
    for (auto i=r.count(100000); i; --i) {
        const int address = r.number();
        if (!(address >= 3000000 && address < 3100000) &&
            !(address >= 9900000 && address < 9901000) &&
            !(address >= 1100000000 && address < 1200000000)) return false;
        slot.texts.emplace(address,r.text());
    }
    slot.state.assign(r.bytes.begin(),r.bytes.end());
    slots.emplace(key,std::move(slot));
    return true;
} catch (const std::exception&) { return false; }

bool World::store_slot(const std::string& key, SaveSlot slot) try {
    if (key.empty() || (!slots.contains(key) && slots.size() >= max_slots) ||
        slot.numbers.size()>200000 || slot.texts.size()>100000) return false;
    Writer output;
    output.word(format);
    output.word(0);
    output.text(key);
    output.size(slot.numbers.size());
    for (const auto& [address,v] : slot.numbers) { output.word(address); output.word(v); }
    output.size(slot.texts.size());
    for (const auto& [address,v] : slot.texts) { output.word(address); output.text(v); }
    auto& bytes = output.bytes;
    if (slot.state.size() > max_bytes-bytes.size()) return false;
    bytes.insert(bytes.end(),slot.state.begin(),slot.state.end());
    if (!save_dir.empty()) {
        fs::create_directories(save_dir);
        if (fs::is_symlink(save_dir)) return false;
        const uint32_t sum = checksum(std::span<const uint8_t>(bytes).subspan(8));
        for (int i=0; i<4; ++i) bytes[4+i] = uint8_t(sum >> (8*i));
        const auto file = slot_file(save_dir,key);
        const auto tmp = save_dir / (std::to_string(std::random_device{}()) + ".tmp");
        if (fs::exists(tmp) || fs::is_symlink(tmp) || fs::is_symlink(file)) return false;
        std::ofstream out(tmp,std::ios::binary);
        if (!out) return false;
        out.write(reinterpret_cast<const char*>(bytes.data()),std::streamsize(bytes.size()));
        out.close();
        std::error_code error;
        if (out) fs::rename(tmp,file,error);
        if (!out || error) {
            fs::remove(tmp,error);
            return false;
        }
    }
    slots.insert_or_assign(key,std::move(slot));
    return true;
} catch (const std::exception&) { return false; }

bool World::read_save_db_cell(const SaveSlot& slot, int address,
                              int* num_out, std::string* str_out) const try {
    if (slot.state.empty()) return false;
    Reader r{slot.state};
    r.word(); // version
    r.number(); r.count(20000); r.count(20000); r.number(); // map, x, y, dir
    r.text(); // hero
    for (auto i = r.count(16); i; --i) r.text(); // followers
    for (int k = 0; k < 12; ++k) r.word(); // flags + tone[3]
    std::map<int, std::string> saved_sys_str;
    for (auto i = r.count(1000); i; --i) {
        const int id = r.count(999);
        saved_sys_str.emplace(id, r.text());
    }
    if (address >= 9900000 && address < 9901000) {
        if (!str_out) return false;
        const auto it = saved_sys_str.find(address - 9900000);
        *str_out = it != saved_sys_str.end() ? it->second : std::string{};
        return true;
    }
    if (address < 1100000000 || address >= 1200000000) return false;
    const size_t target_table = size_t(address / 1000000 % 100);
    const size_t target_row = size_t(address / 100 % 10000);
    const size_t target_field = size_t(address % 100);
    if (target_table >= db.state.size() || target_field >= db.state[target_table].fields.size())
        return false;
    const int key = db.state[target_table].fields[target_field];
    const bool is_str = key >= 2000;
    for (auto i = r.count(100000); i; --i) {
        r.text(); r.word();
        for (int k = 0; k < 10; ++k) r.number();
    }
    const size_t table_count = r.count(1000);
    for (size_t t = 0; t < table_count; ++t) {
        const size_t n_rows = r.count(100000);
        for (size_t row = 0; row < n_rows; ++row) {
            const size_t n_cols = r.count(10000);
            for (size_t col = 0; col < n_cols; ++col) {
                const int val = r.number();
                if (!is_str && t == target_table && row == target_row && col == size_t(key - 1000)) {
                    if (num_out) *num_out = val;
                    return true;
                }
            }
        }
        const size_t s_rows = r.count(100000);
        for (size_t row = 0; row < s_rows; ++row) {
            const size_t s_cols = r.count(10000);
            for (size_t col = 0; col < s_cols; ++col) {
                auto val = r.text();
                if (is_str && t == target_table && row == target_row && col == size_t(key - 2000)) {
                    if (str_out) *str_out = std::move(val);
                    return true;
                }
            }
        }
    }
    return false;
} catch (const std::exception&) { return false; }

bool World::game_save(const Command& cmd) try {
    const auto& args = cmd.args;
    if (args.size()!=2 || (args[0]!=0 && args[0]!=1)) return false;
    const auto key = save_key(args[1]);
    if (key.empty()) return false;
    if (args[0] == 0) {
        // A WOLF title is an actual map even while the host presents it as
        // a custom title screen. Named startup saves are legitimate; retain
        // the same private save envelope and never write source .sav files.
        if (place.map.width == 0 || place.map_id < 0) return false;
        SaveSlot slot;
        slot.numbers = globals;
        sync_runtime_system();
        for (const auto& [id,number] : sys) slot.numbers[9000000+id] = number;
        for (int id : {28,29,30,77,78,79,80,81,82})
            slot.numbers[9000000+id] = runtime_system_value(id);
        for (const auto& [id,text] : strings) slot.texts[3000000+id] = text;
        Writer out;
        out.word(config.version);
        out.word(place.map_id);
        const auto half = player_half();
        out.word(half.x); out.word(half.y); out.word(int(facing));
        out.text(hero);
        out.size(followers.size());
        for (const auto& file : followers) out.text(file);
        out.word(party_hidden); out.word(motion.opacity); out.word(motion.speed);
        out.word(motion.width); out.word(motion.pattern); out.word(int(motion.animate) | (motion.idle ? 2 : 0) | ((motion.animation_speed+1)<<2));
        out.word(motion.through); out.word(motion.fixed); out.word(motion.above);
        for (const int channel : effects.screen_tone()) out.word(channel);
        out.size(system_strings.size());
        for (const auto& [id,text] : system_strings) { out.word(id); out.text(text); }
        out.size(locals.size());
        for (const auto& [owner,values] : locals) {
            out.text(owner.first); out.word(owner.second);
            for (int number : values) out.word(number);
        }
        out.size(db.state.size());
        for (const auto& table : db.state) {
            out.size(table.numbers.size());
            for (const auto& row : table.numbers) {
                out.size(row.size());
                for (int v : row) out.word(v);
            }
            out.size(table.strings.size());
            for (const auto& row : table.strings) {
                out.size(row.size());
                for (const auto& v : row) out.text(v);
            }
        }
        out.size(common_values.size());
        for (const auto& [cid, vals] : common_values) {
            out.word(cid);
            for (int v : vals) out.word(v);
        }
        out.size(common_strings.size());
        for (const auto& [cid, strs] : common_strings) {
            out.word(cid);
            for (const auto& s : strs) out.text(s);
        }
        // Optional WCS tail. A fade is visual only, the event is already
        // inactive. Older slots that end after the common variables still load.
        if (!erased_events.empty() || motion.height_offset) {
            out.size(erased_events.size());
            for (const auto& entry : erased_events) out.word(entry.first);
        }
        if (motion.height_offset) out.word(motion.height_offset);
        slot.state = std::move(out.bytes);
        if (!store_slot(key,std::move(slot))) return false;
        ++games_saved;
        return true;
    }
    if (!fetch_slot(key)) return false;
    auto found = slots.find(key);
    if (found == slots.end()) return true; // loading an absent slot continues the caller
    const auto& slot = found->second;
    if (slot.state.empty()) return false;

    // Parse into independent state. Event programs come only from the game,
    // and a successful load never returns to the caller's instruction stack.
    Reader r{slot.state};
    r.match(config.version);
    const int map = r.number();
    const int x = r.count(20000), y = r.count(20000);
    const int direction = r.number();
    if (direction < 2 || direction > 8 || direction%2) return false;
    World restored(data,transfer(data,{-1,x/2,y/2,map}));
    restored.facing = Facing(direction);
    restored.motion.remainder = {x%2,y%2};
    restored.hero = r.text();
    for (auto i=r.count(16); i; --i) restored.followers.push_back(r.text());
    restored.party_hidden = r.count(1)!=0;
    restored.motion.opacity = r.count(255);
    restored.motion.speed = r.count(6);
    restored.motion.width = r.count(2);
    restored.motion.pattern = r.count(4);
    const int animation = r.count(31);
    restored.motion.animate = (animation & 1)!=0;
    restored.motion.idle = (animation & 2)!=0;
    restored.motion.idle_start = clock;
    if (animation >> 2) restored.motion.animation_speed = (animation >> 2)-1;
    restored.motion.through = r.count(1)!=0;
    restored.motion.fixed = r.count(1)!=0;
    restored.above_tiles = restored.motion.above = r.count(1)!=0;
    for (auto& channel : restored.effects.tone_to) channel = r.count(200);
    restored.effects.tone_from = restored.effects.tone_to;
    for (auto i=r.count(1000); i; --i) {
        const int id = r.count(999);
        restored.system_strings.emplace(id,r.text());
    }
    for (auto i=r.count(100000); i; --i) {
        auto name = r.text();
        const auto id = r.word();
        auto& values = restored.locals[{std::move(name),id}];
        for (auto& v : values) v = r.number();
    }
    r.match(restored.db.state.size());
    // Legacy mutable tables can grow while a game runs (including reset of
    // a not-yet-allocated row). Persist those rows instead of rejecting the
    // runtime's own WCS. Keep the current project schema and strict modern
    // layouts; bound total growth before allocating anything from the save.
    size_t growth_budget = 1000000;
    for (auto& table : restored.db.state) {
        const auto rows = r.count(1000000);
        const auto base = table.numbers.size();
        if (rows != base) {
            if (config.version >= 319 || rows < base || rows > 10000 ||
                table.strings.size() != base || table.fields.size() != table.defaults.size()) return false;
            size_t numeric_count = 0, string_count = 0;
            for (auto field : table.fields) {
                if (field >= 1000 && field < 1100) numeric_count = std::max(numeric_count,size_t(field-1000+1));
                else if (field >= 2000 && field < 2100) string_count = std::max(string_count,size_t(field-2000+1));
                else return false;
            }
            const size_t cells = std::max<size_t>(1, numeric_count + string_count);
            if (rows-base > growth_budget/cells) return false;
            growth_budget -= (rows-base)*cells;
            table.numbers.resize(rows,Args(numeric_count));
            table.strings.resize(rows,std::vector<std::string>(string_count));
        }
        for (auto& row : table.numbers) {
            r.match(row.size());
            for (auto& v : row) v = r.number();
        }
        r.match(table.strings.size());
        for (auto& row : table.strings) {
            r.match(row.size());
            for (auto& v : row) v = r.text();
        }
    }
    if (!r.bytes.empty()) {
        for (auto i = r.count(10000); i; --i) {
            const uint32_t cid = r.word();
            auto& vals = restored.common_values[cid];
            for (int& v : vals) v = r.number();
        }
        for (auto i = r.count(10000); i; --i) {
            const uint32_t cid = r.word();
            auto& strs = restored.common_strings[cid];
            for (auto& s : strs) s = r.text();
        }
    }
    if (!r.bytes.empty()) {
        const auto& events = restored.place.map.events;
        const auto count = r.count(events.size());
        for (size_t i = 0; i < count; ++i) {
            if (!restored.erased_events.try_emplace(r.word()).second) return false;
        }
        size_t matches = 0;
        for (const auto& event : events) matches += restored.erased_events.contains(event.id);
        if (matches != count) return false;
        if (!r.bytes.empty()) {
            restored.motion.height_offset = r.number();
            if (restored.motion.height_offset < -32767 || restored.motion.height_offset > 32767 ||
                !r.bytes.empty()) return false;
        }
    }
    int loaded_playtime = -1, loaded_millis = 0;
    for (const auto& [address,v] : slot.numbers) {
        if (address == 9000029) { loaded_playtime = v; continue; }
        if (address == 9000030) { loaded_millis = v; continue; }
        if (address>=9000000) restored.sys[address-9000000] = v;
        else restored.globals[address] = v;
    }
    for (const auto& [address,v] : slot.texts) restored.strings[address-3000000] = v;
    restored.save_dir = save_dir;
    restored.games_saved = games_saved;
    restored.games_loaded = games_loaded+1;
    restored.clock = restored.effects.now = clock;
    restored.choice_frame = choice_frame;
    if (loaded_playtime >= 0) {
        const int64_t saved_frames = int64_t(std::max(loaded_playtime, 0)) * 60 +
            int64_t(std::clamp(loaded_millis, 0, 999)) * 60 / 1000;
        restored.playtime_offset_frames = saved_frames - restored.playtime_frames();
    }
    restored.epoch_frame = epoch_frame;
    restored.host_epoch = host_epoch;
    restored.automatic_pages.clear();
    restored.check_automatic = true;
    restored.slots = std::move(slots);
    *this = std::move(restored);
    return true;
} catch (const std::exception&) { return false; }

namespace {
std::array<uint8_t, 128> native_mt_key(uint32_t seed) {
    std::array<uint32_t, 624> state{};
    state[0] = seed;
    for (size_t i = 1; i < 624; ++i)
        state[i] = 1812433253u * (state[i - 1] ^ (state[i - 1] >> 30)) + uint32_t(i);
    for (size_t i = 0; i < 624; ++i) {
        const uint32_t y = (state[i] & 0x80000000u) | (state[(i + 1) % 624] & 0x7fffffffu);
        state[i] = state[(i + 397) % 624] ^ (y >> 1) ^ ((y & 1u) ? 0x9908b0dfu : 0u);
    }
    std::array<uint8_t, 128> out{};
    for (size_t i = 0; i < 128; ++i) {
        uint32_t y = state[i];
        y ^= y >> 11;
        y ^= (y << 7) & 0x9d2c5680u;
        y ^= (y << 15) & 0xefc60000u;
        y ^= y >> 18;
        out[i] = uint8_t(y & 0xffu);
    }
    return out;
}

uint32_t native_seed(const uint8_t* h) {
    uint32_t s = (uint32_t(h[0]) << 16) | (uint32_t(h[1]) << 8) | uint32_t(h[5]);
    s ^= s << 13;
    s ^= s >> 17;
    s ^= s << 5;
    return s;
}
} // namespace

NativeSaveEnvelope decode_native_save(std::span<const uint8_t> input) {
    if (input.size() < 139 || input.size() > max_bytes)
        throw std::runtime_error("Native save format 3 size outside bounds");
    if (input[8] != 3 || input[6] != 85)
        throw std::runtime_error("Only native save format 3 with UTF-8 strings is supported");
    std::vector<uint8_t> bytes(input.begin(), input.end());
    const size_t a = 20 + size_t(bytes[11]) % 30;
    const size_t b = 80 + size_t(bytes[14]) % 40;
    for (size_t i = 0; i < 20; ++i) std::swap(bytes[a + i], bytes[b + i]);
    const auto key = native_mt_key(native_seed(bytes.data()));
    for (size_t i = 20; i < bytes.size(); ++i) bytes[i] ^= key[i % 128];
    const auto le32 = [&](size_t off) {
        return uint32_t(bytes[off]) | (uint32_t(bytes[off + 1]) << 8) |
               (uint32_t(bytes[off + 2]) << 16) | (uint32_t(bytes[off + 3]) << 24);
    };
    const size_t expanded = le32(20);
    const size_t compressed = le32(24);
    if (expanded > max_bytes || compressed != bytes.size() - 28)
        throw std::runtime_error("Invalid native save compressed sizes");
    std::vector<uint8_t> decoded(expanded);
    if (LZ4_decompress_safe(reinterpret_cast<const char*>(bytes.data() + 28),
                            reinterpret_cast<char*>(decoded.data()),
                            int(compressed), int(expanded)) != int(expanded))
        throw std::runtime_error("Invalid native save LZ4 payload");
    if (decoded.size() < 6 || decoded[0] != 25)
        throw std::runtime_error("Native save opening marker missing");
    const int16_t n = int16_t(uint16_t(decoded[1]) | (uint16_t(decoded[2]) << 8));
    if (n <= 0 || 5 + size_t(n) > decoded.size())
        throw std::runtime_error("Invalid native save identity length");
    const size_t end = 3 + size_t(n);
    if (decoded[end - 1] != 0 ||
        std::find(decoded.begin() + 3, decoded.begin() + ptrdiff_t(end - 1), 0) != decoded.begin() + ptrdiff_t(end - 1))
        throw std::runtime_error("Native save identity is not NUL-terminated");
    NativeSaveEnvelope env;
    env.identity.assign(reinterpret_cast<const char*>(decoded.data() + 3), size_t(n - 1));
    env.version = uint16_t(decoded[end]) | (uint16_t(decoded[end + 1]) << 8);
    if (env.version > 159)
        throw std::runtime_error("Native save version exceeds engine limit 159");
    env.snapshot.assign(decoded.begin() + ptrdiff_t(end + 2), decoded.end());
    std::copy_n(input.begin(), 20, env.header.begin());
    return env;
}

std::vector<uint8_t> encode_native_save(const NativeSaveEnvelope& env) {
    if (env.header[8] != 3 || env.header[6] != 85 || (env.version != 158 && env.version != 159))
        throw std::runtime_error("Native save encode requires UTF-8 format-3 version 158/159 header");
    if (env.identity.size() >= 32767 || env.identity.find('\0') != std::string::npos)
        throw std::runtime_error("Invalid native save identity");
    constexpr size_t max_plain = max_bytes - 100000;
    const size_t prefix = 6 + env.identity.size();
    if (prefix > max_plain || env.snapshot.size() > max_plain-prefix)
        throw std::runtime_error("Native save encoded size bound exceeded");
    std::vector<uint8_t> plain;
    plain.reserve(prefix + env.snapshot.size());
    plain.push_back(25);
    const auto id_len = uint16_t(env.identity.size() + 1);
    plain.push_back(uint8_t(id_len & 0xffu));
    plain.push_back(uint8_t((id_len >> 8) & 0xffu));
    plain.insert(plain.end(), env.identity.begin(), env.identity.end());
    plain.push_back(0);
    plain.push_back(uint8_t(env.version & 0xffu));
    plain.push_back(uint8_t((env.version >> 8) & 0xffu));
    plain.insert(plain.end(), env.snapshot.begin(), env.snapshot.end());
    if (plain.size() > max_bytes - 100000)
        throw std::runtime_error("Native save encoded size bound exceeded");
    const int bound = LZ4_compressBound(int(plain.size()));
    std::vector<uint8_t> compressed(size_t(bound > 0 ? bound : 0));
    const int written = LZ4_compress_default(reinterpret_cast<const char*>(plain.data()),
                                             reinterpret_cast<char*>(compressed.data()),
                                             int(plain.size()), bound);
    if (written <= 0) throw std::runtime_error("Native save LZ4 compression failed");
    compressed.resize(size_t(written));
    std::vector<uint8_t> bytes(env.header.begin(), env.header.end());
    auto push_le32 = [&](uint32_t v) {
        for (int i = 0; i < 4; ++i) bytes.push_back(uint8_t((v >> (8 * i)) & 0xffu));
    };
    push_le32(uint32_t(plain.size()));
    push_le32(uint32_t(compressed.size()));
    bytes.insert(bytes.end(), compressed.begin(), compressed.end());
    if (bytes.size() < 139)
        throw std::runtime_error("Native save encoded payload too short for format-3 swap");
    const auto key = native_mt_key(native_seed(bytes.data()));
    for (size_t i = 20; i < bytes.size(); ++i) bytes[i] ^= key[i % 128];
    const size_t a = 20 + size_t(bytes[11]) % 30;
    const size_t b = 80 + size_t(bytes[14]) % 40;
    for (size_t i = 0; i < 20; ++i) std::swap(bytes[a + i], bytes[b + i]);
    return bytes;
}
} // namespace wolf
