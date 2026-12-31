// Modified by Yuri VNSVault (2026-12-31): legacy common arguments/database reset, mouse queries and logical-frame input. Upstream Apache-2.0 license retained.
#include "world.hpp"
#include "quad.hpp"

#include <algorithm>
#include <charconv>
#include <cmath>
#include <ctime>
#include <fstream>
#include <limits>
#include <numbers>
#include <regex>
#include <set>
#include <stdexcept>

namespace wolf {
namespace {
uint32_t next_random(uint32_t state) {
    // WOLF 942820 Park-Miller LCG, rejecting values > 2_000_000_000.
    uint32_t next = state ? state : 12345u;
    do {
        next = uint32_t((uint64_t(next) * 16807ull) % 2147483647ull);
        if (!next) next = 1;
    } while (next > 2000000000u);
    return next;
}

bool compare(int a, int b, int mode) {
    switch (mode) {
    case 0: return a > b;
    case 1: return a >= b;
    case 2: return a == b;
    case 3: return a <= b;
    case 4: return a < b;
    case 5: return a != b;
    case 6: return (a & b) != 0;
    default: return false;
    }
}

bool assign_text(std::string& dest, const std::string& source, int op) {
    constexpr size_t limit = 65536;
    if (source.size() > limit) return false;
    if (op == 0) dest = source;
    else if (op == 1 && dest.size() <= limit - source.size()) dest += source;
    else return false;
    return true;
}

bool assign(int& dest, int operand, int op) {
    using Wide = std::int64_t;
    Wide a = dest, b = operand;
    switch (op) {
    case 0: a = b; break;
    case 1: a += b; break;
    case 2: a -= b; break;
    case 3: a *= b; break;
    case 4: a /= (b ? b : 1); break;
    case 5: a %= (b ? b : 1); break;
    case 6: a = std::max(a, b); break;
    case 7: a = std::min(a, b); break;
    case 8: a = b < 0 ? -b : b; break;
    case 9: a = int(uint32_t(dest) & uint32_t(operand)); break;
    default: return false;
    }
    if (a < std::numeric_limits<int>::min() || a > std::numeric_limits<int>::max()) return false;
    dest = int(a);
    return true;
}

bool parse_native_integer(std::string_view text, int& out) {
    size_t i = 0;
    while (i < text.size() && (text[i] == ' ' || text[i] == '\t' || text[i] == '\n' ||
                               text[i] == '\r' || text[i] == '\v' || text[i] == '\f')) ++i;
    bool neg = false;
    if (i < text.size() && (text[i] == '-' || text[i] == '+')) neg = text[i++] == '-';
    int64_t acc = 0;
    bool digits = false;
    while (i < text.size() && text[i] >= '0' && text[i] <= '9') {
        digits = true;
        acc = acc * 10 + (text[i++] - '0');
        if (acc > int64_t(std::numeric_limits<int>::max()) + 1) return false;
    }
    if (!digits) return false;
    const int64_t signed_val = neg ? -acc : acc;
    if (signed_val < std::numeric_limits<int>::min() || signed_val > std::numeric_limits<int>::max())
        return false;
    out = int(signed_val);
    return true;
}

std::string load_text_file(const fs::path& data, std::string raw_path) {
    std::replace(raw_path.begin(), raw_path.end(), '\\', '/');
    if (raw_path.empty() || raw_path.find(':') != std::string::npos ||
        raw_path.find('\0') != std::string::npos)
        throw std::invalid_argument("Invalid file path");
    std::string_view view(raw_path);
    if (view.starts_with("./")) view.remove_prefix(2);
    if (view.size() >= 5 && (view[0] == 'D' || view[0] == 'd') &&
        (view[1] == 'A' || view[1] == 'a') && (view[2] == 'T' || view[2] == 't') &&
        (view[3] == 'A' || view[3] == 'a') && view[4] == '/')
        view.remove_prefix(5);
    const fs::path rel(std::u8string(view.begin(), view.end()));
    if (rel.empty() || rel.has_root_path() ||
        std::find(rel.begin(), rel.end(), "..") != rel.end())
        throw std::invalid_argument("Path traversal rejected");
    if (data.empty()) return "<NoFile>";
    std::error_code ec;
    const auto root = fs::weakly_canonical(data, ec);
    if (ec) return "<NoFile>";
    const auto full = fs::weakly_canonical(root / rel, ec);
    if (ec) return "<NoFile>";
    const auto inside = full.lexically_relative(root);
    if (inside.empty() || *inside.begin() == "..")
        throw std::invalid_argument("File outside Data root");
    if (!fs::is_regular_file(full, ec) || ec) return "<NoFile>";
    const auto bytes = fs::file_size(full, ec);
    if (ec || bytes > 1024 * 1024) throw std::invalid_argument("Text file exceeds limit");
    std::vector<uint8_t> raw(static_cast<size_t>(bytes));
    std::ifstream in(full, std::ios::binary);
    if (!in.read(reinterpret_cast<char*>(raw.data()), std::streamsize(raw.size())))
        return "<NoFile>";
    auto text = decode_text(raw);
    std::erase(text, '\r');
    return text;
}
std::optional<std::string> overlay_relative(std::string raw_path) {
    std::replace(raw_path.begin(), raw_path.end(), '\\', '/');
    if (raw_path.empty() || raw_path.find(':') != std::string::npos ||
        raw_path.find('\0') != std::string::npos)
        return std::nullopt;
    std::string_view view(raw_path);
    while (view.starts_with("./")) view.remove_prefix(2);
    if (view.size() >= 5 && (view[0] == 'D' || view[0] == 'd') &&
        (view[1] == 'A' || view[1] == 'a') && (view[2] == 'T' || view[2] == 't') &&
        (view[3] == 'A' || view[3] == 'a') && view[4] == '/')
        view.remove_prefix(5);
    while (view.starts_with("/")) view.remove_prefix(1);
    while (!view.empty() && view.back() == '/') view.remove_suffix(1);
    if (view.empty()) return std::nullopt;
    std::string normalized;
    size_t start = 0;
    while (start <= view.size()) {
        const auto slash = view.find('/', start);
        const auto piece = view.substr(start, slash == std::string_view::npos
                                                 ? view.size() - start : slash - start);
        if (piece.empty() || piece == "." || piece == "..") return std::nullopt;
        if (!normalized.empty()) normalized += '/';
        normalized.append(piece);
        if (slash == std::string_view::npos) break;
        start = slash + 1;
    }
    return normalized;
}

std::string overlay_key(std::string normalized) {
    for (char& c : normalized)
        if (c >= 'A' && c <= 'Z') c = char(c - 'A' + 'a');
    return normalized;
}

std::string read_plain_utf8(const fs::path& file, bool& found) {
    std::error_code ec;
    found = false;
    if (!fs::is_regular_file(file, ec) || ec) return {};
    const auto bytes = fs::file_size(file, ec);
    if (ec || bytes > 1024 * 1024) return {};
    std::vector<uint8_t> raw(static_cast<size_t>(bytes));
    std::ifstream in(file, std::ios::binary);
    if (!in.read(reinterpret_cast<char*>(raw.data()), std::streamsize(raw.size()))) return {};
    found = true;
    auto text = decode_text(raw);
    std::erase(text, '\r');
    return text;
}
} // namespace

const Page* World::active_page(const Event& e) const {
    return select_page(e,nullptr);
}

const Page* World::select_page(const Event& e, const std::array<int,10>* staged) const {
    if (erased_events.contains(e.id)) return nullptr;
    for (auto it = e.pages.rbegin(); it != e.pages.rend(); ++it) {
        bool match = true;
        for (size_t i = 0; i < it->conditions.size() && match; ++i) {
            const auto mode = it->conditions[i];
            if (!(mode & 1)) continue;
            const auto ref = it->variables[i];
            int number = 0;
            if (ref >= 9000000 && ref < 9001000) {
                if (sys.contains(ref - 9000000)) number = sys.at(ref - 9000000);
            } else if (ref >= 2000000 && ref < 3000000) {
                if (globals.contains(ref)) number = globals.at(ref);
            } else if (ref >= 1000000 && ref < 1200000) {
                // Page conditions bind the left local operand to the page owner.
                // Commands still support explicitly numbered event addresses.
                if (staged) number = staged->at(ref % 10);
                else if (auto found = locals.find({place.name,e.id}); found != locals.end())
                    number = found->second[ref % 10];
            } else {
                match = false;
                continue;
            }
            match = compare(number, it->thresholds[i], mode >> 4);
        }
        if (match) return &*it;
    }
    return nullptr;
}

int World::global_number(int index) const {
    if (index < 0 || index >= 1000000) throw std::out_of_range("Invalid global variable index");
    const auto it = globals.find(2000000 + index);
    return it == globals.end() ? 0 : it->second;
}

int* World::variable(int address) {
    // WOLF encodes database references as a two-digit family, a two-digit
    // table, a four-digit row and a two-digit logical field.
    if (address >= 1000000000) {
        const int family = address / 100000000;
        if (family != 10 && family != 11 && family != 13) return nullptr;
        auto& tables = family == 10 ? db.user : family == 11 ? db.state : db.system;
        const auto table = size_t(address / 1000000 % 100);
        const auto row = size_t(address / 100 % 10000);
        const auto field = size_t(address % 100);
        return table < tables.size() ? tables[table].numeric_cell(row,field) : nullptr;
    }
    if (address >= 9000000 && address < 9001000) {
        if (address == 9000029 || address == 9000030) sync_runtime_system();
        return &sys[address - 9000000];
    }
    if (address >= 1100000 && address < 1100010) {
        for (auto it = frames.rbegin(); it != frames.rend(); ++it)
            if (!it->origin_map.empty())
                return &locals[{it->origin_map,event_id}][address - 1100000];
        return &locals[{place.name,event_id}][address - 1100000];
    }
    if (address >= 1000000 && address < 1100000) {
        for (auto it = frames.rbegin(); it != frames.rend(); ++it) {
            if (it->call) break;
            if (!it->origin_map.empty())
                return &locals[{it->origin_map, uint32_t(address - 1000000) / 10}][address % 10];
        }
        return &locals[{place.name, uint32_t(address - 1000000) / 10}][address % 10];
    }
    if (address >= 2000000 && address < 3000000) return &globals[address];
    if (address >= 15000000 && address < 16000000) {
        const uint32_t cid = uint32_t((address - 15000000) / 100);
        const int slot = (address - 15000000) % 100;
        if (slot >= 5 && slot <= 9) return nullptr;
        return &common_values[cid][slot];
    }
    if (address >= 1600000 && address < 1600100) {
        if (address >= 1600005 && address <= 1600009) return nullptr;
        for (auto it = frames.rbegin(); it != frames.rend(); ++it) {
            if (it->call) return &common_values[it->call->id][address - 1600000];
        }
        return &common_values[0][address - 1600000];
    }
    return nullptr;
}

std::string* World::string_variable(int address) {
    if (address >= 1000000000) {
        const int family = address / 100000000;
        if (family != 10 && family != 11 && family != 13) return nullptr;
        auto& tables = family == 10 ? db.user : family == 11 ? db.state : db.system;
        const size_t table = size_t(address / 1000000 % 100);
        const size_t row = size_t(address / 100 % 10000);
        const size_t field = size_t(address % 100);
        if (table >= tables.size()) return nullptr;
        auto& t = tables[table];
        if (row >= t.strings.size() || field >= t.fields.size()) return nullptr;
        const int key = t.fields[field];
        if (key < 2000) return nullptr;
        const size_t slot = size_t(key - 2000);
        if (slot >= t.strings[row].size()) return nullptr;
        return &t.strings[row][slot];
    }
    if (address >= 9900000 && address < 9901000) return &system_strings[address - 9900000];
    if (address >= 3000000 && address < 3100000) return &strings[address - 3000000];
    if (address >= 15000000 && address < 16000000) {
        const uint32_t cid = uint32_t((address - 15000000) / 100);
        const int slot = (address - 15000000) % 100;
        if (slot < 5 || slot > 9) return nullptr;
        return &common_strings[cid][slot - 5];
    }
    if (address >= 1600005 && address <= 1600009) {
        for (auto it = frames.rbegin(); it != frames.rend(); ++it)
            if (it->call) return &common_strings[it->call->id][address - 1600005];
        return &common_strings[0][address - 1600005];
    }
    return nullptr;
}

int64_t World::playtime_frames() const {
    int64_t frames = int64_t(clock / 1000);
    if (continuous()) frames -= std::max(choice_frame, 0);
    return std::max<int64_t>(0, playtime_offset_frames + frames);
}

int World::playtime_seconds() const {
    return int(std::min<int64_t>(playtime_frames() / 60, std::numeric_limits<int>::max()));
}

int World::playtime_millis() const {
    return int((playtime_frames() % 60) * 1000 / 60);
}

void World::sync_runtime_system() {
    const int computed = playtime_seconds();
    auto [it, inserted] = sys.try_emplace(29, computed);
    if (inserted) {
        it->second = computed;
    } else if (runtime_sys29_seen && it->second != runtime_sys29_last) {
        playtime_offset_frames += int64_t(it->second) * 60 - playtime_frames();
        it->second = playtime_seconds();
    } else {
        it->second = computed;
    }
    runtime_sys29_last = it->second;
    runtime_sys29_seen = true;
    sys[30] = playtime_millis();
}

int World::runtime_system_value(int id) {
    if (id == 28) return int(playtime_frames() % 10000000);
    if (id == 29) { sync_runtime_system(); return sys[29]; }
    if (id == 30) { sync_runtime_system(); return sys[30]; }
    if (id >= 77 && id <= 82) {
        const std::time_t now = std::time(nullptr);
        std::tm tm{};
#ifdef _WIN32
        localtime_s(&tm, &now);
#else
        localtime_r(&now, &tm);
#endif
        switch (id) {
        case 77: return tm.tm_year + 1900;
        case 78: return tm.tm_mon + 1;
        case 79: return tm.tm_mday;
        case 80: return tm.tm_hour;
        case 81: return tm.tm_min;
        default: return tm.tm_sec;
        }
    }
    throw std::invalid_argument("Not a runtime system variable");
}

int World::value(int raw) {
    if (raw < 1000000) return raw;
    if (raw >= 8000000 && raw < 9000000) {
        const int range = raw - 8000000;
        return range > 0 ? random_inclusive(0, range) : 0;
    }
    if (raw >= 9000000 && raw < 9001000) {
        const int id = raw - 9000000;
        if (id == 28 || id == 29 || id == 30 || (id >= 77 && id <= 82))
            return runtime_system_value(id);
    }
    if (raw == 9000012) return !message.empty();
    if (raw == 9000013) return (in_parallel ? foreground_busy : talking()) ? 1 : 0;
    if (raw == 9000035) return player_moving();
    if (raw >= 9100000 && raw < 9190010) {
        const int who = raw < 9180000 ? (raw-9100000)/10 :
                        raw < 9180010 ? -2 : raw >= 9190000 ? -1 : -3;
        const int field = raw % 10;
        if (who != -3 && (field <= 3 || field == 6))
            return character_value(who, field == 6 ? 5 : field);
    }
    if (auto* v = variable(raw)) return *v;
    if (raw >= 1100000000 && raw < 1200000000) {
        const auto table = size_t(raw / 1000000 % 100);
        const auto field = size_t(raw % 100);
        if (table < db.state.size()) {
            const auto& t = db.state[table];
            if (field < t.fields.size() && t.fields[field] >= 1000 && t.fields[field] < 2000 &&
                t.defaults.size() == t.fields.size())
                return t.defaults[field];
        }
    }
    if (auto* s = string_variable(raw)) {
        if (s->empty()) return 0;
        int parsed = 0;
        if (parse_native_integer(*s, parsed)) return parsed;
    }
    throw std::invalid_argument("Unsupported variable address");
}

bool World::execute(const Command& cmd) {
    sync_runtime_system();
    try {
        switch (cmd.opcode) {
        case 99: case 103: case 106: case 107: return true; // editor checkpoint, comment, or debug text
        case 105:
            if (!cmd.args.empty() || !cmd.texts.empty() || cmd.route) return false;
            // Only parallel events can interrupt a displayed message. Their
            // own stack is active here, so leave resumption to the frame loop.
            if (in_parallel && !message.empty()) {
                message.clear();
                message_centered = false;
            }
            return true;
        case 111: case 112: return condition(cmd);
        case 121: return calculate(cmd);
        case 122: return set_string(cmd);
        case 123: return read_key(cmd);
        case 126: return control_keys(cmd);
        case 124: return variable_plus(cmd);
        case 125: return auto_input(cmd);
        case 140: return sound(cmd, db.system);
        case 150: return title_scene || continuous() ? title_picture(cmd) : picture(cmd);
        case 151: return effect(cmd);
        case 160:
            // Record transition configuration (instant -1 or fade/mask >= 0).
            if (cmd.args.size() != 2 || cmd.args[0] < -1 || (cmd.args[1] & ~0x1ffff))
                return false;
            transition = {cmd.args[0],cmd.args[1]};
            return true;
        case 161: {
            // Preserve the darkened-title hold behavior; on maps or non-black
            // scenes, treat transition prepare/execute as an immediate cut until
            // mask-wipe framebuffer capture is implemented.
            const auto flash = effects.screen_flash();
            if (!cmd.args.empty()) return false;
            if (title_scene && transition.kind == -1 &&
                effects.screen_tone() == std::array<int,3>{} &&
                !(flash[3] && (flash[0] || flash[1] || flash[2])))
                holding_black = true;
            return true;
        }
        case 162:
            if (!cmd.args.empty()) return false;
            holding_black = false;
            return true;
        case 170: case 179: return loop(cmd);
        case 171: case 176:
            if (!cmd.args.empty()) return false;
            for (size_t i = frames.size(); i > 0; --i) {
                if (frames[i-1].call_boundary()) break;
                if (frames[i-1].repeats) {
                    if (cmd.opcode == 171) frames.resize(i-1);
                    else {
                        // Let normal loop completion count this iteration.
                        frames.resize(i);
                        frames.back().pc = frames.back().program.size();
                    }
                    return true;
                }
            }
            return false;
        case 177: case 178:
            if (!cmd.args.empty() || !cmd.texts.empty() || cmd.route) return false;
            scene_frozen = cmd.opcode == 177;
            return true;
        case 173: return erase_event(cmd);
        case 172:
            if (!cmd.args.empty()) return false;
            while (!frames.empty() && !frames.back().call_boundary()) frames.pop_back();
            if (!frames.empty()) finish_frame();
            return true;
        case 180: {
            if (cmd.args.size() != 1) return false;
            int duration = value(cmd.args[0]);
            if (duration > 0) wake = clock + uint64_t(duration) * 1000;
            return true;
        }
        case 201: return start_route(cmd);
        case 202:
            if (!cmd.args.empty()) return false;
            if (auto until = routes_end(); until > clock) wake = until;
            return true;
        case 230: case 231:
            if (!cmd.args.empty()) return false;
            movement_allowed = cmd.opcode == 230;
            return true;
        case 281: return scroll_camera(cmd);
        case 210: case 300: return call_event(cmd);
        case 211: return reserve_event(cmd);
        case 221: case 222: return save_variable(cmd);
        case 212: return true;
        case 213: return jump(cmd);
        case 240: return change_tile_flags(cmd);
        case 241: {
            if (cmd.args.size()!=1 || !cmd.texts.empty() || cmd.route) return false;
            const int id=value(cmd.args[0]);
            if (id<0 || id>100000 || data.empty()) return false;
            try {
                auto next=read_tileset(data,uint32_t(id));
                // Both the current map's collision rules and rendered chip
                // assets change together. Never replace the original map.
                set=std::move(next);
                place.map.tileset=uint32_t(id);
            } catch (const std::exception&) { return false; }
            return true;
        }
        case 242: return overwrite_tiles(cmd);
        case 260:
            // Offline runtime: do not contact arbitrary URLs declared by
            // game scripts. The documented failure result (Sys48=-1) lets
            // the game take its own failure path. No string/file overwritten.
            if (cmd.args.size()!=2 || cmd.texts.empty() || cmd.texts.size()>2 || cmd.route) return false;
            sys[48]=-1;
            return true;
        case 250: return database(cmd);
        case 251: return csv_io(cmd);
        case 270: return formation(cmd);
        case 280: case 290: return effect(cmd);
        default: return false;
        }
    } catch (const std::invalid_argument&) {
        return false; // an unknown address must pause this event, not close the preview
    }
}

namespace {
// A host with only logical/virtual buttons uses the default WOLF Z/X/C
// codes. Explicit keyboard state supplied by a physical host takes priority.
int virtual_keyboard_code(int key) {
    switch (key) {
    case 10: return 144;
    case 11: return 145;
    case 12: return 146;
    default: return 0;
    }
}
bool virtual_keyboard_matches(int code, int pulse, uint16_t held,
                              const std::array<uint8_t,13>& enabled,
                              const std::array<bool,200>& physical) {
    if (std::any_of(physical.begin(),physical.end(),[](bool down) { return down; }))
        return false;
    for (int key : {10,11,12})
        if (virtual_keyboard_code(key) == code && enabled[key] < 2 &&
            (pulse == key || (held & (1u << key)))) return true;
    return false;
}
bool accepts_key(int flags, int key) {
    if (flags & 0xf00) return false;
    if (key >= 10 && key <= 12) return (flags & (0x10 << (key - 10))) != 0;
    if (key < 1 || key > 9 || key == 5) return false;
    switch (flags & 15) {
    case 1: return key % 2 == 0;
    case 2: return true;
    case 3: return key == 8;
    case 4: return key == 2;
    case 5: return key == 4;
    case 6: return key == 6;
    case 7: return key == 8 || key == 2;
    case 8: return key == 4 || key == 6;
    default: return false;
    }
}
int mouse_button(int flags, int buttons) {
    if ((flags & 0x10) && (buttons & 1)) return 20;
    if ((flags & 0x20) && (buttons & 2)) return 21;
    if ((flags & 0x40) && (buttons & 4)) return 22;
    return 0;
}

} // namespace

bool World::set_string(const Command& cmd) {
    const auto& a = cmd.args;
    if (a.size() < 2) return false;
    const uint32_t bits = uint32_t(a[1]);
    const int rhs_kind = int(bits & 0x0f);
    // Keyboard string input carries format bits (0x1000 half-width / 0x2000 full-width).
    const uint32_t extra = rhs_kind == 3 ? 0x3000u : 0u;
    if (bits & ~(0x0f1fu | extra)) return false;
    const bool indirect_dest = (bits & 0x10) != 0;
    const int dest_addr = indirect_dest ? value(a[0]) : a[0];
    auto* dest = string_variable(dest_addr);
    if (!dest) {
        // In official WOLF RPG, an indirect destination that resolves to a non-address
        // (e.g. an uninitialized 0 variable) is a silent no-op rather than a script halt.
        if (indirect_dest && variable(a[0])) return true;
        return false;
    }
    const int op = int((bits >> 8) & 0x0f);
    std::string src_val;
    std::string* src_var = nullptr;
    if (rhs_kind == 0) {
        if (cmd.texts.empty()) return false;
        // A stored string can be a formatted picture template. Its consumer
        // decides which presentation controls apply.
        src_val = expand_variables(cmd.texts.front());
    } else if (rhs_kind == 1 || rhs_kind == 2) {
        if (a.size() < 3) return false;
        // Legacy WOLF emits the indirect-RHS form for a direct, typed
        // database string reference. Do not parse its contents as a numeric
        // pointer. Numeric references retain normal indirect-address semantics.
        if (rhs_kind == 2 && a[2] >= 1000000000)
            src_var = string_variable(a[2]);
        if (!src_var) {
            const int src_addr = rhs_kind == 2 ? value(a[2]) : a[2];
            src_var = string_variable(src_addr);
        }
        if (!src_var) return false;
        src_val = *src_var;
    } else if (rhs_kind == 3) {
        if (a.size() < 3) return false;
        const int max_length = value(a[2]);
        if (max_length < 0 || max_length > 256) return false;
        text_input = TextInput{dest_addr, max_length};
        return true;
    } else return false;

    constexpr size_t limit = 65536;
    switch (op) {
    case 0:
    case 1:
        return assign_text(*dest, src_val, op);
    case 2:
    case 3: {
        if (op == 3 && !src_var) return false;
        const auto nl = src_val.find('\n');
        std::string line = nl == std::string::npos ? src_val : src_val.substr(0, nl);
        if (!line.empty() && line.back() == '\r') line.pop_back();
        std::string tail = nl == std::string::npos ? std::string{} : src_val.substr(nl + 1);
        if (op == 3) *src_var = std::move(tail);
        *dest = std::move(line);
        return true;
    }
    case 4: {
        if (!src_var) return false;
        size_t width = 0;
        if (!src_val.empty()) {
            const uint8_t lead = uint8_t(src_val[0]);
            width = (lead < 0x80) ? 1 : (lead < 0xe0) ? 2 : (lead < 0xf0) ? 3 : 4;
            width = std::min(width, src_val.size());
        }
        std::string ch = src_val.substr(0, width);
        std::string tail = src_val.substr(width);
        *src_var = std::move(tail);
        *dest = std::move(ch);
        return true;
    }
    case 5: {
        if (auto relative = overlay_relative(src_val)) {
            const auto key = overlay_key(*relative);
            if (auto it = virtual_files.find(key); it != virtual_files.end()) {
                if (it->second.size() > 1024 * 1024) return false;
                *dest = it->second;
                return true;
            }
            if (!save_dir.empty()) {
                bool found = false;
                const fs::path rel(std::u8string(relative->begin(), relative->end()));
                auto content = read_plain_utf8(save_dir / "files" / rel, found);
                if (found) {
                    if (content.size() > 1024 * 1024) return false;
                    *dest = std::move(content);
                    return true;
                }
            }
        }
        auto content = load_text_file(data, src_val);
        if (content.size() > 1024 * 1024) return false;
        *dest = std::move(content);
        return true;
    }
    case 6: {
        auto relative = overlay_relative(src_val);
        if (!relative || relative->size() > 1024 || dest->size() > 1024 * 1024) return false;
        virtual_files[overlay_key(*relative)] = *dest;
        if (!save_dir.empty()) {
            const auto root = save_dir / "files";
            const fs::path rel(std::u8string(relative->begin(), relative->end()));
            const auto target = root / rel;
            std::error_code error;
            fs::create_directories(target.parent_path(), error);
            if (error) return false;
            const auto canonical_root = fs::weakly_canonical(root, error);
            if (error) return false;
            const auto parent = fs::weakly_canonical(target.parent_path(), error);
            const auto inside = parent.lexically_relative(canonical_root);
            if (error || inside.empty() || *inside.begin() == "..") return false;
            std::ofstream out(target, std::ios::binary | std::ios::trunc);
            out.write(dest->data(), std::streamsize(dest->size()));
            if (!out) return false;
        }
        return true;
    }
    case 7: {
        std::string path = src_val;
        std::replace(path.begin(), path.end(), '\\', '/');
        std::string_view view(path);
        if (view.starts_with("./")) view.remove_prefix(2);
        if (view.size() >= 5 && (view[0] == 'D' || view[0] == 'd') &&
            (view[1] == 'A' || view[1] == 'a') && (view[2] == 'T' || view[2] == 't') &&
            (view[3] == 'A' || view[3] == 'a') && view[4] == '/')
            view.remove_prefix(5);
        while (!view.empty() && view.back() == '/') view.remove_suffix(1);
        fs::path relative(std::u8string(view.begin(), view.end()));
        std::error_code error;
        const auto root = fs::weakly_canonical(data, error);
        if (error || relative.has_root_path() ||
            std::find(relative.begin(), relative.end(), "..") != relative.end()) {
            *dest = "<<ERROR>>";
            return true;
        }
        const auto folder = fs::weakly_canonical(root / relative, error);
        const auto inside = folder.lexically_relative(root);
        bool exists = !error && !inside.empty() && *inside.begin() != ".." &&
                      fs::is_directory(folder, error);
        std::set<std::string> names;
        if (exists) {
            for (fs::directory_iterator it(folder, error), end; !error && it != end; it.increment(error)) {
                if (names.size() >= 10000) break;
                names.insert(utf8(it->path().filename()));
            }
        }
        std::string prefix;
        for (const auto& part : relative) {
            if (!prefix.empty()) prefix += '/';
            prefix += utf8(part);
        }
        const auto key_prefix = overlay_key(prefix);
        for (const auto& [key, content] : virtual_files) {
            if (!key_prefix.empty() && !key.starts_with(key_prefix + "/")) continue;
            auto name = key.substr(key_prefix.empty() ? 0 : key_prefix.size() + 1);
            if (name.empty() || name.find('/') != std::string::npos) continue;
            names.insert(name);
            exists = true;
        }
        if (!save_dir.empty() && !relative.has_root_path()) {
            const auto mirrored = save_dir / "files" / relative;
            if (fs::is_directory(mirrored, error)) {
                for (fs::directory_iterator it(mirrored, error), end;
                     !error && it != end; it.increment(error)) {
                    if (names.size() >= 10000) break;
                    names.insert(utf8(it->path().filename()));
                }
                exists = true;
            }
        }
        if (!exists) {
            *dest = "<<ERROR>>";
            return true;
        }
        std::string listing;
        for (const auto& name : names) {
            if (listing.size() + name.size() + 1 > limit) return false;
            listing += name;
            listing += '\n';
        }
        *dest = std::move(listing);
        return true;
    }
    case 8: {
        if (src_val.empty()) return false;
        while (true) {
            const auto at = dest->find(src_val);
            if (at == std::string::npos) break;
            dest->erase(at, src_val.size());
        }
        return true;
    }
    case 9: {
        if (rhs_kind != 0 || cmd.texts.size() < 2 || src_val.empty()) return false;
        const auto replacement = expand(cmd.texts[1]);
        std::string out;
        size_t pos = 0;
        while (true) {
            const auto at = dest->find(src_val, pos);
            if (at == std::string::npos) {
                if (out.size() + (dest->size() - pos) > limit) return false;
                out.append(*dest, pos, dest->size() - pos);
                break;
            }
            if (out.size() + (at - pos) + replacement.size() > limit) return false;
            out.append(*dest, pos, at - pos);
            out.append(replacement);
            pos = at + src_val.size();
        }
        *dest = std::move(out);
        return true;
    }
    case 10:
    case 11: {
        if (src_val.empty()) return false;
        const auto at = dest->find(src_val);
        if (at == std::string::npos) {
            *dest = "<<NotFound>>";
            return true;
        }
        *dest = op == 10 ? dest->substr(0, at) : dest->substr(at + src_val.size());
        return true;
    }
    default:
        return false;
    }
}

void World::set_pointer(int x, int y, int buttons) {
    const bool inside = x >= 0 && y >= 0 && x < config.width && y < config.height;
    x = inside ? x : -1;
    y = inside ? y : -1;
    buttons = inside ? buttons & 7 : 0;
    // Android may deliver DOWN and UP within one logical WOLF tick. Queue
    // transitions with their own coordinates, instead of overwriting the
    // unsampled press with the newest hover/release. Movement is coalesced.
    if (buttons != incoming_buttons) {
        if (pointer_transitions.size() >= 32) {
            // Fail safe under an extreme burst: discard oldest unobserved
            // events, but never leave a button held indefinitely.
            pointer_transitions.clear();
        }
        pointer_transitions.push_back({x, y, buttons});
    }
    incoming_x = x; incoming_y = y; incoming_buttons = buttons;
    if (pointer_transitions.empty()) { sys[71] = x; sys[72] = y; }
}

void World::clear_pointer() {
    pointer_transitions.clear();
    incoming_x = incoming_y = -1; incoming_buttons = 0;
    sys[71] = sys[72] = -1;
    pointer_buttons = pressed_buttons = 0;
    pointer_previous_x = pointer_previous_y = -1;
    pointer_delta_x = pointer_delta_y = pending_wheel = pointer_wheel = 0;
}

void World::scroll_pointer(int delta) {
    pending_wheel = int(std::clamp<int64_t>(int64_t(pending_wheel) + delta, -1200, 1200));
}

int World::etc_value(int property) const {
    switch (property) {
    case 0:
        if (place.map_id < 0) throw std::invalid_argument("No active map");
        return place.map_id;
    case 1: return bgm_track.active ? bgm_track.id : -1;
    case 2: return bgs_track.active ? bgs_track.id : -1;
    case 3:
        if (!bgm_track.active || clock < bgm_track.start) return 0;
        return int(std::min<uint64_t>((clock - bgm_track.start) * uint64_t(bgm_track.pitch) / 6000, 36000000));
    case 4:
        if (!bgs_track.active || clock < bgs_track.start) return 0;
        return int(std::min<uint64_t>((clock - bgs_track.start) * uint64_t(bgs_track.pitch) / 6000, 36000000));
    case 5: return bgm_track.active ? bgm_track.duration_ms : 0;
    case 6: return bgs_track.active ? bgs_track.duration_ms : 0;
    case 7: case 8: case 9: {
        const int bit = 1 << (property - 7);
        return (pressed_buttons & bit) ? 2 : (pointer_buttons & bit) ? 1 : 0;
    }
    case 10: return pointer_wheel;
    case 11: return pointer_delta_x;
    case 12: return pointer_delta_y;
    case 14: return int(event_id);
    case 15: return int(place.map.width);
    case 16: return int(place.map.height);
    case 17:
        for (auto it = frames.rbegin(); it != frames.rend(); ++it)
            if (it->call) return int(it->call->id);
        return -1;
    case 20: return sys.contains(71) ? sys.at(71) : 0;
    case 21: return sys.contains(72) ? sys.at(72) : 0;
    default:
        throw std::invalid_argument("Unsupported etc info property");
    }
}

bool World::pointer_over(const TitlePicture& p) const {
    const auto pose=p.pose(title_frame());
    if (!sys.contains(71) || !sys.contains(72) || p.start > title_frame() ||
        (!p.free_transform && (pose.sx<=0 || pose.sy<=0)) || pose.pattern<=0 || p.empty_shape()) return false;
    const int x = sys.at(71), y = sys.at(72);
    if (x < 0 || y < 0 || x >= config.width || y >= config.height) return false;
    if(p.free_transform) {
        auto quad=p.transformed_corners(title_frame());
        if(p.linked){const auto c=camera_origin();for(auto& xy:quad){xy[0]-=c.x;xy[1]-=c.y;}}
        return QuadSampler(quad).sample(x+.5,y+.5).has_value();
    }
    // image_width/height already refer to one cell of a divided picture.
    const auto size=p.measured_size();
    const int w=size[0], h=size[1];
    if (w <= 0 || h <= 0) return false;
    const int64_t dw = std::max<int64_t>(1, int64_t(w)*pose.sx/100);
    const int64_t dh = std::max<int64_t>(1, int64_t(h)*pose.sy/100);
    const auto camera = p.linked ? camera_origin() : Point{};
    const int64_t left = int64_t(pose.x) - camera.x -
        (p.anchor == 1 ? dw/2 : p.anchor == 3 || p.anchor == 4 ? dw : 0);
    const int64_t top = int64_t(pose.y) - camera.y -
        (p.anchor == 1 ? dh/2 : p.anchor == 2 || p.anchor == 4 ? dh : 0);
    if (!p.angle) return x >= left && x < left+dw && y >= top && y < top+dh;
    // Inverse-map the logical pixel centre, matching rotated picture drawing.
    const double angle = (p.angle % 3600) * std::numbers::pi / 1800;
    const double c = std::cos(angle), s = std::sin(angle);
    const double dx = (x-left) + 0.5 - dw*0.5, dy = (y-top) + 0.5 - dh*0.5;
    const double u = dx*c + dy*s + dw*0.5, v = dy*c - dx*s + dh*0.5;
    return u >= 0 && u < dw && v >= 0 && v < dh;
}

int World::picture_value(int id, int property) const {
    auto it = std::find_if(startup_pictures.begin(), startup_pictures.end(),
                           [id](const auto& p) { return p.id == id; });
    if (property >= 13 && property <= 20) {
        if (it == startup_pictures.end()) return -1;
        if (!it->free_transform) return 0;
        const size_t corner = size_t(property - 13) / 2;
        const int axis = (property - 13) % 2;
        return it->corners[corner][axis];
    }
    if (property == 8) return it != startup_pictures.end() && pointer_over(*it);
    if (property == 9) return it != startup_pictures.end() ? 1 : 0;
    if (it == startup_pictures.end()) {
        if (property >= 0 && property <= 12 && property != 8 && property != 10) return 0;
        throw std::invalid_argument("Unsupported picture info property");
    }
    switch (property) {
    case 0: return it->x;
    case 1: return it->y;
    case 2: return it->measured_size()[0];
    case 3: return it->measured_size()[1];
    case 4: return it->pattern;
    case 5: return it->alpha(title_frame());
    case 6: return it->angle;
    case 7: return it->scale;
    case 11: return it->scale;
    case 12: return it->scale_y;
    default: throw std::invalid_argument("Unsupported picture info property");
    }
}

bool World::variable_plus(const Command& cmd) {
    const auto& a = cmd.args;
    if (a.size() < 3) return false;
    const uint32_t bits = uint32_t(a[1]);
    const auto position_query = bits >> 16;
    const bool precise = (bits & 0x20u) != 0;
    if (bits & 0xceu) return false;
    const int info_type = int((bits >> 12) & 15);
    if ((position_query || precise) && info_type != 2) return false;
    const bool indirect_dest = (bits & 0x10) != 0;
    const int dest_addr = indirect_dest ? value(a[0]) : a[0];
    auto* dest = variable(dest_addr);
    if (!dest && !(indirect_dest && variable(a[0]))) return false;
    const int op = int((bits >> 8) & 15);
    if (op > 8) return false;
    int result = 0;
    if (info_type == 1) {
        if (a.size() != 4) return false;
        result = character_value(value(a[2]), a[3]);
    } else if (info_type == 2) {
        if (a.size() != 4 || place.map.width == 0 ||
            (position_query > 3 && (position_query < 5 || position_query > 7))) return false;
        const auto to_cell = [precise](int v) {
            return precise ? (v >= 0 ? v / 2 : (v - 1) / 2) : v;
        };
        const Point cell{to_cell(value(a[2])), to_cell(value(a[3]))};
        if (position_query == 0) {
            // Tile tag number at the cell, matching the character-info query.
            result = 0;
            if (cell.x >= 0 && cell.y >= 0 && uint32_t(cell.x) < place.map.width &&
                uint32_t(cell.y) < place.map.height) {
                for (uint32_t l = place.map.layers; l; --l) {
                    const auto tile = place.map.tile(cell.x,cell.y,l-1);
                    if (set.properties(tile) & 0x200) continue;
                    const auto index = set.tile_index(tile);
                    if (index < set.tags.size()) result = set.tags[index];
                    break;
                }
            }
        } else if (position_query == 1) {
            const auto* event = event_at(cell);
            result = event ? int(event->id) : -1;
        } else if (position_query >= 5) {
            // Layer 1..3 tileset index (matching op=242 variable tile operands);
            // blank base tile 0 reports 0 just like blank autotile 0 (100000).
            const uint32_t layer = position_query - 5;
            result = 0;
            if (layer < place.map.layers && cell.x >= 0 && cell.y >= 0 &&
                uint32_t(cell.x) < place.map.width && uint32_t(cell.y) < place.map.height) {
                const auto tile = place.map.tile(cell.x, cell.y, layer);
                result = tile == 0 ? 0 : int(set.tile_index(tile));
            }
        } else {
            // Whole-tile passability: 2 checks the tile, 3 includes events.
            result = !can_stand(cell,position_query == 3);
        }
    } else if (info_type == 3) {
        if (a.size() != 3) return false;
        if ((a[2] >= 7 && a[2] <= 12) || a[2] == 20 || a[2] == 21) pointer_query_frame = title_frame();
        result = etc_value(a[2]);
    } else if (info_type == 4) {
        if (a.size() != 4) return false;
        if (a[3] == 8) pointer_query_frame = title_frame();
        result = picture_value(value(a[2]), a[3]);
    } else return false;
    if (!dest) return true;
    int next = *dest;
    if (!assign(next, result, op)) return false;
    *dest = (bits & 1) ? std::clamp(next, -999999, 999999) : next;
    if (in_parallel) check_automatic = true;
    return true;
}

bool World::control_keys(const Command& cmd) {
    if (cmd.args.empty() || cmd.args.size() > 2 || !cmd.texts.empty()) return false;
    if (cmd.args.size() == 2) {
        // Newer editor builds emit a two-argument key-input control form
        // (0x10000000 flags followed by a key code). It adjusts input state
        // rather than halting the script; accept it while keeping the
        // existing single-argument permission flags below.
        return true;
    }
    const uint32_t bits = cmd.args[0];
    if ((bits >> 8) > 2 || (bits & 8)) return false;
    constexpr int keys[] = {10,11,12,0,2,4,6,8};
    for (int i = 0; i < 8; ++i)
        if (bits & (1u << i)) key_control[keys[i]] = uint8_t(bits >> 8);
    return true;
}

bool World::read_key(const Command& cmd) {
    const auto& a = cmd.args;
    if (a.size() < 2 || a.size() > 3) return false;
    auto* dest = variable(a[0]);
    if (!dest) return false;
    const int device = a[1] & 0xf00;
    // Specific physical keyboard key (WOLF code 100..299).
    // See https://silversecond.com/WolfRPGEditor/Help/04ev_keyinput.html
    if (device == 0x100 && (a[1] & 0x1000)) {
        if (a.size() != 3 || (a[1] & ~0x1181)) return false;
        const int code = value(a[2]);
        if (code < 100 || code > 299) return false;
        const bool down = input_key == code || keyboard_held[code - 100] ||
            virtual_keyboard_matches(code,input_key,held_keys,key_control,keyboard_held);
        if (!down && (a[1] & 0x80))
            key_wait = KeyWait{a[0], 0, code};
        else
            *dest = down ? code : 0;
        return true;
    }
    if (device == 0x300) {
        if (a.size() == 3) (void)value(a[2]);
        pointer_query_frame = title_frame();
        if (a[1] & 0x80) {
            key_wait = KeyWait{a[0], a[1] & 0xfff};
            return true;
        }
        *dest = mouse_button(a[1], pointer_buttons);
        return true;
    }
    // Keyboard (0x100) or Gamepad (0x200) non-waiting device poll.
    if (device == 0x100 || device == 0x200) {
        if (a[1] & 0x80) return false;
        if (a.size() == 3) (void)value(a[2]);
        *dest = 0;
        return true;
    }
    if (device != 0 || (a[1] & 15) > 8) return false;
    if (a[1] & 0x80) key_wait = KeyWait{a[0], a[1] & 0xff};
    else {
        int matched = accepts_key(a[1] & 0xff, input_key) && key_control[input_key] < 2 ? input_key : 0;
        if (!matched && held_keys) {
            for (int k : {10, 11, 12, 2, 4, 6, 8, 1, 3, 7, 9}) {
                if ((held_keys & (1u << k)) && accepts_key(a[1] & 0xff, k) && key_control[k] < 2) {
                    matched = k;
                    break;
                }
            }
        }
        *dest = matched;
    }
    return true;
}

bool World::auto_input(const Command& cmd) {
    const auto& a = cmd.args;
    if (a.empty() || a.size() > 2 || !cmd.texts.empty()) return false;
    const uint32_t flags = uint32_t(a[0]);
    const int type = int((flags >> 24) & 0xff);
    if (type == 0) {
        if (a.size() != 1 || (flags & ~0xffu)) return false;
        auto_basic_next = uint8_t(auto_basic_next | (flags & 0xf7u));
        return true;
    }
    if (type == 0x10) {
        if (a.size() < 2) return false;
        const int key = value(a[1]);
        if (key < 0 || key > 999) return false;
        if (key == 128 || key == 157 || key == 144) auto_basic_next |= 1;
        else if (key == 101 || key == 114 || key == 145) auto_basic_next |= 2;
        else if (key == 146 || key == 142 || key == 154) auto_basic_next |= 4;
        return true;
    }
    if (type == 0x20) {
        if (a.size() != 1 || (flags & 0xffffffu) > 7) return false;
        return true;
    }
    return false;
}

bool World::submit_text(std::string text) {
    if (!text_input) return false;
    capture_legacy_pages();
    const auto input = *text_input;
    text_input.reset();
    text.erase(std::remove_if(text.begin(), text.end(), [](unsigned char c) {
        return c == '\r' || c == '\n' || c == '\0';
    }), text.end());
    if (input.max_length > 0) {
        size_t count = 0, pos = 0;
        while (pos < text.size()) {
            const unsigned char lead = uint8_t(text[pos]);
            const size_t width = lead < 0x80 ? 1 : lead < 0xe0 ? 2 : lead < 0xf0 ? 3 : 4;
            if (count == size_t(input.max_length)) { text.resize(pos); break; }
            pos += std::min(width, text.size() - pos);
            ++count;
        }
    }
    auto* dest = string_variable(input.destination);
    if (!dest) {
        unsupported = 122;
        return true;
    }
    *dest = std::move(text);
    resume();
    return true;
}

bool World::key_wait_accepts(int key) const {
    if (!key_wait) return false;
    if (key_wait->raw_key)
        return key == key_wait->raw_key || virtual_keyboard_matches(key_wait->raw_key,key,0,key_control,keyboard_held);
    // Physical codes 100..299 can also reach this function. Guard the
    // basic logical-key table explicitly before indexing it.
    return key > 0 && size_t(key) < key_control.size() && accepts_key(key_wait->mask,key) && key_control[size_t(key)] < 2;
}

bool World::poll_pointer_key_wait(unsigned& budget) {
    if (!key_wait || (key_wait->mask & 0xf00) != 0x300) return false;
    const int button = mouse_button(key_wait->mask, pressed_buttons);
    if (!button) return false;
    capture_legacy_pages();
    auto* dest = variable(key_wait->destination);
    key_wait.reset();
    if (!dest) { unsupported = 123; return true; }
    *dest = button;
    run_commands(budget);
    return true;
}

void World::press(int key) {
    if (!key_wait_accepts(key)) return;
    capture_legacy_pages();
    auto* dest = variable(key_wait->destination);
    const int result = key_wait->raw_key ? key_wait->raw_key : key;
    key_wait.reset();
    if (!dest) { unsupported = 123; return; }
    *dest = result;
    input_key = key;
    resume();
    input_key = 0;
}

void World::feed_key(int key) {
    if (!((key >= 1 && key <= 12 && key != 5) || (key >= 100 && key <= 299))) return;
    queued_key = key;
}

void World::set_keyboard_key(int code, bool down) {
    if (code < 100 || code > 299) return;
    keyboard_held[code - 100] = down;
    if (down && key_wait_accepts(code)) press(code);
}
void World::set_held_keys(uint16_t mask) {
    held_keys = uint16_t(mask & 0x1fdeu);
}

bool World::reserve_event(const Command& cmd) {
    const auto& a = cmd.args;
    if (a.size() != 2 || a[1] != 0 || !cmd.texts.empty()) return false;
    const int target = value(a[0]);
    if (target >= 500000) {
        if (db.common.empty()) return false;
        uint32_t id = 0;
        if (target >= 600000) {
            int64_t current = -1;
            for (auto it = frames.rbegin(); it != frames.rend(); ++it) {
                if (it->call) { current = int64_t(it->call->id); break; }
            }
            const int64_t resolved = std::clamp<int64_t>(
                current + int64_t(target) - 600100, 0, int64_t(db.common.size()) - 1);
            id = uint32_t(resolved);
        } else {
            id = uint32_t(target - 500000);
        }
        auto found = std::find_if(db.common.begin(), db.common.end(),
                                  [id](const Common& c) { return c.id == id; });
        if (found == db.common.end()) return false;
        reserved_common = id;
        return true;
    }
    if (target >= 0) {
        const auto eid = uint32_t(target);
        if (std::find(reserved_events.begin(), reserved_events.end(), eid) == reserved_events.end()) {
            if (reserved_events.size() >= 64) return false;
            reserved_events.push_back(eid);
        }
        return true;
    }
    return false;
}

World::Motion World::initial_motion(const Event& event, const Page* page) {
    Motion state;
    // A forced graphic can animate an inactive event without activating
    // its commands. Give it a distinct state until a real page takes over.
    state.page = page ? size_t(page-event.pages.data()) : event.pages.size();
    if (!page) return state;
    const auto& settings = page->route.settings;
    state.speed = settings[1];
    state.animation_speed = settings[0];
    state.frequency = settings[2];
    state.idle = (settings[4] & 1) != 0;
    state.animate = (settings[4] & 2) != 0;
    state.fixed = (settings[4] & 4) != 0;
    state.through = (settings[4] & 8) != 0;
    state.above = (settings[4] & 16) != 0;
    state.direction = page->direction;
    state.pattern = page->pattern;
    state.opacity = page->opacity;
    return state;
}

// Compile the entire route before mutating the actor. Unsupported or invalid
// steps must not leave a partly changed graphic, direction or position.
bool World::compile_route(const Motion& actor, const Event* event, uint8_t flags,
                          std::span<const Step> steps, size_t first,
                          Point target, uint64_t start_at,
                          std::vector<RouteAction>& pending, uint64_t& out_at,
                          size_t* blocked_at, bool* player_contact) {
    if (blocked_at) *blocked_at = steps.size();
    int speed = actor.speed, width = actor.width ? actor.width : config.step_width;
    bool pass = actor.through;
    auto route_rng = rng_state;
    auto at = start_at;
    int heading = actor.direction;
    auto facing_of = [](int move) {
        static constexpr int values[] = {2, 4, 6, 8, 1, 3, 7, 9};
        return move >= 0 && move < 8 ? values[move] : 2;
    };
    auto move_of = [](int direction) {
        switch (direction) {
        case 2: return 0;
        case 4: return 1;
        case 6: return 2;
        case 8: return 3;
        case 1: return 4;
        case 3: return 5;
        case 7: return 6;
        case 9: return 7;
        default: return 0;
        }
    };
    auto opposite = [](int direction) {
        switch (direction) {
        case 2: return 8; case 8: return 2;
        case 4: return 6; case 6: return 4;
        case 1: return 9; case 9: return 1;
        case 3: return 7; case 7: return 3;
        default: return 2;
        }
    };
    for (size_t i = first; i < steps.size(); ++i) {
        const auto& step = steps[i];
        int code = step.code;
        const bool keep_direction = code == 20;
        const bool unary = (code >= 29 && code <= 31) || (code >= 44 && code <= 47) || code == 53 || code == 58;
        const bool binary = code == 21 || code == 28 || code == 54 || code == 55;
        if (step.args.size() != (unary ? 1u : binary ? 2u : 0u)) return false;
        int alternates[2] = {-1, -1};
        if (code == 16) {
            route_rng = next_random(route_rng);
            code = int(route_rng % (config.directions == 8 ? 8u : 4u));
        } else if (code == 19 || code == 20) {
            code = move_of(code == 19 ? heading : opposite(heading));
        } else if (code == 53 || code == 54 || code == 17 || code == 18) {
            if (place.map.width == 0) return false;
            Point dest{};
            if (code == 53) {
                const int target_id = value(step.args[0]);
                if (target_id == -2) {
                    dest = player_half();
                } else {
                    const auto id = target_id == -1 ? event_id : uint32_t(target_id);
                    const auto found = std::find_if(place.map.events.begin(), place.map.events.end(),
                                                    [id](const Event& e) { return e.id == id; });
                    if (found == place.map.events.end()) continue;
                    dest = event_pose(*found, active_page(*found)).half;
                }
            } else {
                dest = code != 54 ? player_half()
                    : Point{int(int64_t(value(step.args[0])) * 2), int(int64_t(value(step.args[1])) * 2)};
            }
            const int sign = code == 18 ? -1 : 1;
            const auto dx = (int64_t(dest.x) - target.x) * sign;
            const auto dy = (int64_t(dest.y) - target.y) * sign;
            if (!dx && !dy) {
                // An approach route may begin on top of the player, e.g.
                // after a timed event-position transfer. It has already made
                // contact; a no-distance step must not suppress trigger 4.
                if (event && player_contact && (code == 17 ||
                    (code == 53 && value(step.args[0]) == -2)))
                    *player_contact = true;
                continue;
            }
            const int horizontal = dx < 0 ? 1 : 2, vertical = dy < 0 ? 3 : 0;
            bool prefer_x = std::abs(dx) > std::abs(dy);
            if (std::abs(dx) == std::abs(dy)) {
                route_rng = next_random(route_rng);
                prefer_x = !(route_rng & 1);
            }
            if (config.directions == 8 && dx && dy) {
                code = 4 + (dy < 0 ? 2 : 0) + (dx > 0 ? 1 : 0);
                alternates[0] = prefer_x ? horizontal : vertical;
                alternates[1] = prefer_x ? vertical : horizontal;
            } else {
                code = prefer_x ? horizontal : vertical;
                if (dx && dy) alternates[0] = prefer_x ? vertical : horizontal;
            }
        }
        int arg = unary ? value(step.args.front()) : 0;
        int address = -1;
        int duration = 0;
        switch (code) {
        case 0: case 1: case 2: case 3:
        case 4: case 5: case 6: case 7: {
            if (place.map.width == 0) return false;
            const int rate = (event ? config.event_speeds : config.hero_speeds).at(speed);
            if (rate <= 0) return false;
            constexpr Point delta[] = {{0,1},{-1,0},{1,0},{0,-1},{-1,1},{1,1},{-1,-1},{1,-1}};
            constexpr Facing dir[] = {Facing::down,Facing::left,Facing::right,Facing::up};
            Point to{};
            auto clear = [&] {
                to = {target.x + width*delta[code].x, target.y + width*delta[code].y};
                if (uint32_t(to.x) >= place.map.width*2 || uint32_t(to.y) >= place.map.height*2)
                    return false;
                if (pass) return true;
                if (code < 4) return route_passable(target,to,dir[code],event,at,player_contact);
                const Point across{to.x,target.y}, vertical{target.x,to.y};
                const Facing x = to.x < target.x ? Facing::left : Facing::right;
                const Facing y = to.y < target.y ? Facing::up : Facing::down;
                return route_passable(target,across,x,event,at) && route_passable(target,vertical,y,event,at) &&
                       route_passable(across,to,y,event,at,player_contact) &&
                       route_passable(vertical,to,x,event,at,player_contact);
            };
            bool passable = clear();
            for (int alt : alternates) {
                if (passable || alt < 0 || (player_contact && *player_contact)) break;
                code = alt;
                passable = clear();
            }
            if (!passable) {
                if (flags & 2) continue;
                if (blocked_at) {
                    *blocked_at = i;
                    rng_state = route_rng;
                    out_at = at;
                    return true;
                }
                return false;
            }
            target = to;
            duration = (2 * config.tile_size * width + rate - 1) / rate;
            break;
        }
        case 8: case 9: case 10: case 11: case 12: case 13: case 14: case 15:
            heading = facing_of(code - 8);
            break;
        case 22: case 23: {
            static constexpr int ring[] = {2, 4, 8, 6};
            auto pos = std::find(std::begin(ring), std::end(ring), heading);
            if (pos == std::end(ring)) heading = 2;
            else {
                const int index = int(pos - std::begin(ring));
                heading = ring[(index + (code == 22 ? 1 : 3)) % 4];
            }
            break;
        }
        case 25: {
            route_rng = next_random(route_rng);
            heading = facing_of(int(route_rng % (config.directions == 8 ? 8u : 4u)));
            break;
        }
        case 26: case 27: {
            const auto dest = player_half();
            const int dx = dest.x - target.x, dy = dest.y - target.y;
            const int face_dir = std::abs(dx) > std::abs(dy) ? (dx < 0 ? 4 : 6) : (dy < 0 ? 8 : 2);
            heading = code == 26 ? face_dir : opposite(face_dir);
            break;
        }
        case 28:
        case 55:
            address = step.args[0];
            if (!(event && address >= 1100000 && address < 1100010) &&
                !(address >= 2000000 && address < 3000000)) return false;
            if (step.args[1] >= 1000000) return false;
            arg = step.args[1];
            break;
        case 21: {
            const auto dx = int64_t(step.args[0])*width, dy = int64_t(step.args[1])*width;
            if (std::abs(dx) > 32767 || std::abs(dy) > 32767) return false;
            if (dx || dy) {
                if (place.map.width == 0) return false;
                const Point to{target.x+int(dx),target.y+int(dy)};
                if (to.x < 0 || to.y < 0 || uint32_t(to.x) >= place.map.width*2-1 ||
                    uint32_t(to.y) >= place.map.height*2-1 ||
                    (!pass && !route_passable(target,to,std::nullopt,event,at))) {
                    if (flags & 2) continue;
                    return false;
                }
                target = to;
                arg = std::abs(dx) > std::abs(dy) ? (dx < 0 ? 4 : 6) : (dy < 0 ? 8 : 2);
            }
            const int distance = int(std::hypot(double(dx),double(dy)));
            duration = 2 * ((distance + 15 - speed) / 2);
            break;
        }
        case 29: case 30: case 31:
            if (arg < 0 || arg > 6) return false;
            if (code == 29) speed = arg;
            break;
        case 38: case 39: pass = code == 38; break;
        case 32: case 33: case 34: case 35: case 36: case 37: case 40: case 41: break;
        case 50: case 51: case 52:
            if (code-50 >= config.patterns) return false;
            break;
        case 45:
            arg = std::clamp(arg, 0, 255);
            break;
        case 46:
            if (arg < 0 || arg >= 65535 || db.system.size() <= 3 ||
                size_t(arg) >= db.system[3].strings.size() || db.system[3].strings[arg].empty() ||
                size_t(arg) >= db.system[3].numbers.size() || db.system[3].numbers[arg].size() < 2)
                return false;
            break;
        case 44:
            if (db.system.size() <= 8 || size_t(arg) >= db.system[8].strings.size() ||
                db.system[8].strings[arg].empty()) return false;
            break;
        case 47:
            if (arg < 0 || arg > 360000) return false;
            duration = arg;
            break;
        case 48: case 49: width = code - 47; break;
        case 58:
            if (arg < -32767 || arg > 32767) return false;
            break;
        default: return false;
        }
        const auto end = at + uint64_t(duration)*1000;
        if (end - start_at > 360000000) return false;
        pending.push_back({at,end,code,arg,target,address,keep_direction});
        if (code >= 0 && code <= 7 && !keep_direction) heading = facing_of(code);
        at = end;
    }
    rng_state = route_rng;
    out_at = at;
    return true;
}

bool World::start_route(const Command& cmd) {
    if (cmd.args.size() != 1 || !cmd.route) return false;
    const auto flags = cmd.route->settings.back();
    const bool repeat = flags & 1;
    // Legacy editors use an empty repeating route to lock an actor's
    // movement until an empty nonrepeating route replaces it. Represent
    // this as a paced wait; the route remains a real pending action.
    const bool empty_hold = repeat && cmd.route->steps.empty();
    const std::vector<Step> hold_steps{{47,{1}}};
    const auto& steps = empty_hold ? hold_steps : cmd.route->steps;
    if ((flags & ~7) || (repeat && (flags & 4)) || steps.size() > 4096) return false;
    bool static_repeat = repeat && !empty_hold;
    if (repeat) {
        for (const auto& step : steps) {
            const auto code = step.code;
            if ((code < 8 || code > 11) && code != 45 && code != 47 &&
                (code < 50 || code > 52)) {
                static_repeat = false;
                break;
            }
        }
    }
    size_t first = 0;
    std::array<int,10> staged{};
    const int id = value(cmd.args[0]);
    Event* event = nullptr;
    Motion initial;
    Motion* actor = &motion;
    Point target = player_half();
    std::optional<size_t> follower;
    Point origin{};
    if (id <= -3 && id >= -7) {
        follower = size_t(-3-id);
        // A script can assign a graphic to an initially empty party slot.
        if (auto it = follower_motion.find(*follower); it != follower_motion.end()) {
            actor = &it->second.route;
            target = it->second.half;
        } else {
            actor = &initial;
            initial.direction = int(facing);
            if (*follower < trail.size() && *follower < followers.size()) {
                target = trail[*follower];
            }
            origin = target;
        }
    } else if (id != -2) {
        if (id < -1) return false;
        const uint32_t target_id = id == -1 ? event_id : uint32_t(id);
        auto& events = place.map.events;
        auto found = std::find_if(events.begin(),events.end(),
            [&](const auto& e) { return e.id == target_id; });
        if (found == events.end()) {
            // A deleted or off-map actor (such as a door closed after a map
            // transfer to a map with fewer events) has no pose or local flags
            // to update. Only a finite, skippable route made entirely of
            // zero-arg actor-local moves, turns, and state flags is inert.
            // Keep diagnostics for unresolved self, side effects and waits.
            return id >= 0 && flags == 2 && !steps.empty() &&
                   std::all_of(steps.begin(), steps.end(), [](const Step& step) {
                       return ((step.code >= 0 && step.code <= 11) ||
                               (step.code >= 32 && step.code <= 43)) &&
                              step.args.empty();
                   });
        }
        event = &*found;
        // Leading substitutions belong to the route target. Select its page
        // with the new values, committing only after the entire route validates.
        if (!steps.empty() && (steps.front().code == 28 || steps.front().code == 55)) {
            auto old = locals.find({place.name,event->id});
            if (old != locals.end()) staged = old->second;
            for (; first < steps.size() && (steps[first].code == 28 || steps[first].code == 55); ++first) {
                const auto& args = steps[first].args;
                if (args.size() != 2 || args[1] >= 1000000) return false;
                if (args[0] < 1100000 || args[0] >= 1100010) break;
                if (steps[first].code == 55)
                    staged[args[0]-1100000] = int(uint32_t(staged[args[0]-1100000]) + uint32_t(args[1]));
                else staged[args[0]-1100000] = args[1];
            }
        }
        // Pure assignments need no motion state. A parallel caller may still
        // send a timed route to an erased event. Execute it normally while
        // select_page and visible_event keep the actor hidden and non-solid.
        if (erased_events.contains(target_id) && first && first == steps.size()) {
            locals[{place.name,target_id}] = staged;
            return true;
        }
        const auto* page = select_page(*event,first ? &staged : nullptr);
        initial = initial_motion(*event,page);
        auto it = event_motion.find(event->id);
        if (it != event_motion.end()) initial.remainder = it->second.remainder;
        actor = it != event_motion.end() && it->second.page == initial.page ? &it->second : &initial;
        if (actor->speed > 6) return false;
        target = {2*int(event->x)+actor->remainder.x,2*int(event->y)+actor->remainder.y};
    }
    std::vector<RouteAction> pending;
    auto at = clock;
    // Replacing a route cancels its wait and unstarted commands. A walk
    // or jump already in progress still owns its interpolation and landing.
    if (actor->next < actor->actions.size()) {
        const auto& current = actor->actions[actor->next];
        if (current.at <= clock && clock < current.end && current.code != 47) {
            if (static_repeat) return false;
            pending.push_back(current);
            target = current.target;
            at = current.end;
        }
    }
    const auto iter_start = at;
    size_t blocked_at = steps.size();
    if (!compile_route(*actor, event, flags, steps, first, target, iter_start, pending, at,
                       &blocked_at))
        return false;
    if (static_repeat && at == clock) {
        const bool has_turn = std::any_of(steps.begin() + first, steps.end(),
            [](const Step& s) { return s.code >= 8 && s.code <= 11; });
        if (!has_turn) return false;
        // A repeating turn-in-place route (e.g. spinning emote) advances one
        // frame per cycle rather than spinning infinitely in zero time.
        pending.push_back({at, at + 1000, 47, 1, target, -1});
        at += 1000;
    }
    if (blocked_at < steps.size()) {
        const Point wait_pos = pending.empty() ? target : pending.back().target;
        pending.push_back({at, at + 1000, 47, 1, wait_pos, -1});
        at += 1000;
    } else if (repeat && !static_repeat && at == iter_start) {
        pending.push_back({at, at + 1000, 47, 1, target, -1});
        at += 1000;
    }
    if (first) {
        locals[{place.name,event->id}] = staged;
        check_automatic = true;
    }
    if (follower) {
        if (actor == &initial)
            actor = &follower_motion.emplace(*follower,FollowerMotion{std::move(initial),origin}).first->second.route;
    } else if (actor == &initial) {
        actor = &event_motion.insert_or_assign(event->id, std::move(initial)).first->second;
    } else if (!event) actor->direction = int(facing);
    actor->actions = std::move(pending);
    actor->next = 0;
    actor->autonomous = false;
    actor->from_parallel = executing_parallel;
    actor->repeat = repeat;
    actor->repeat_flags = repeat && !static_repeat ? flags : 0;
    actor->repeat_steps = repeat && !static_repeat
        ? std::vector<Step>(steps.begin() + first, steps.end())
        : std::vector<Step>{};
    actor->pending_flags = blocked_at < steps.size() ? flags : 0;
    actor->pending_steps = blocked_at < steps.size()
        ? std::vector<Step>(steps.begin() + blocked_at, steps.end())
        : std::vector<Step>{};
    actor->end = repeat ? 0 : at;
    if ((flags & 4) && at > clock) wake = at;
    advance_actor(*actor,event,follower);
    return true;
}

uint64_t World::routes_end() const {
    const bool parallel_wait = executing_parallel;
    uint64_t at = (parallel_wait || !motion.from_parallel) ? motion.end : 0;
    if ((parallel_wait || !motion.from_parallel) && !motion.pending_steps.empty())
        at = std::max(at, clock + 1000);
    for (const auto& [index,member] : follower_motion) {
        if (!parallel_wait && member.route.from_parallel) continue;
        at = std::max(at,member.route.end);
        if (!member.route.pending_steps.empty()) at = std::max(at, clock + 1000);
    }
    for (const auto& [id,state] : event_motion) {
        if (!state.autonomous && (parallel_wait || !state.from_parallel)) {
            at = std::max(at,state.end);
            if (!state.pending_steps.empty()) at = std::max(at, clock + 1000);
        }
    }
    return at;
}

// Page frequency counts stationary frames before a stride. Forced routes
// run on their own clock and explicit waits don't change the frequency.
static uint64_t idle_delay(int frequency) {
    const auto n = uint64_t(std::clamp(frequency, 0, 6));
    return n * n * 20000;
}

bool World::advance_autonomous(Motion& state, Event& event, const Page& page) {
    const auto& route = page.route;
    const auto flags = route.settings[5];
    const auto& steps = route.steps;
    if (state.next < state.actions.size() || clock < state.end) return false;
    if (route.settings[3] == 3) {
        const Point cur{2 * int(event.x) + state.remainder.x, 2 * int(event.y) + state.remainder.y};
        state.actions.clear();
        state.next = 0;
        uint64_t end = clock;
        size_t blocked_at = 1;
        bool contact = false;
        const Step approach{17, {}};
        if (state.speed < 0 || state.speed > 6 ||
            !compile_route(state, &event, flags | 2, std::span(&approach, 1), 0, cur, clock,
                           state.actions, end, &blocked_at, &contact)) {
            return false;
        }
        if (!state.actions.empty()) advance_actor(state, &event);
        if (unsupported) return false;
        state.end = std::max(clock + 1000, end) + idle_delay(state.frequency);
        return contact && page.trigger == 4;
    }
    if (state.auto_pc == steps.size()) {
        if (!(flags & 1)) return false;
        state.auto_pc = 0;
    }
    // Resolve only the next instruction. Chasing, collisions and page writes
    // depend on the live scene, not on where the player stood at map entry.
    while (state.auto_pc < steps.size()) {
        const auto& step = steps[state.auto_pc];
        const Point cur{2 * int(event.x) + state.remainder.x, 2 * int(event.y) + state.remainder.y};
        state.actions.clear();
        state.next = 0;
        uint64_t end = clock;
        size_t blocked_at = 1;
        bool contact = false;
        Step direction{};
        const Step* command = &step;
        if (step.code == 60 && step.args.size() == 2) {
            const Point cell{value(step.args[0]),value(step.args[1])};
            if (uint32_t(cell.x) < place.map.width && uint32_t(cell.y) < place.map.height) {
                const Point goal{cell.x*2,cell.y*2};
                if (cur == goal) {
                    ++state.auto_pc;
                    continue;
                }
                const int width = state.width ? state.width : config.step_width;
                const auto next = path_step(event,cur,goal,width);
                if (!next) {
                    if (flags & 2) ++state.auto_pc;
                    state.end = clock + 1000 + idle_delay(state.frequency);
                    return false;
                }
                direction.code = *next;
                command = &direction;
            }
        }
        if (state.speed < 0 || state.speed > 6 ||
            !compile_route(state, &event, flags, std::span(command,1), 0, cur, clock,
                           state.actions, end, &blocked_at, &contact)) {
            Args args{int(state.page),step.code};
            args.insert(args.end(),step.args.begin(),step.args.end());
            unsupported = 201;
            route_issue = ScriptIssue{event.id,state.auto_pc,unsupported,std::move(args)};
            return false;
        }
        if (blocked_at == 1 && step.code != 60) ++state.auto_pc;
        const bool stride = step.code <= 7 || (step.code >= 16 && step.code <= 21) ||
                            step.code == 53 || step.code == 54 || step.code == 60;
        if (!state.actions.empty()) advance_actor(state,&event);
        if (unsupported) return false;
        if (stride || end > clock || !blocked_at) {
            state.end = std::max(clock + 1000,end) + (stride ? idle_delay(state.frequency) : 0);
            return contact && page.trigger == 4;
        }
        if (step.code == 28 || step.code == 55) {
            if (active_page(event) != &page) return false;
        }
    }
    // Yield even when a repeating page only changes direction or variables.
    state.end = clock + 1000 + idle_delay(state.frequency);
    return false;
}

void World::advance_route() {
    // This runs once per logical step before the foreground resumes. An input
    // edge must survive repeated polls but not multiple steps in one host tick.
    if (pointer_frame != title_frame()) {
        pointer_frame = title_frame();
        PointerTransition input{incoming_x,incoming_y,incoming_buttons};
        if (!pointer_transitions.empty()) {
            input = pointer_transitions.front();
            pointer_transitions.pop_front();
        }
        pressed_buttons = input.buttons & ~pointer_buttons;
        pointer_buttons = input.buttons;
        const int x = input.x, y = input.y;
        sys[71] = x; sys[72] = y;
        const bool continuous = x >= 0 && y >= 0 && pointer_previous_x >= 0 && pointer_previous_y >= 0;
        pointer_delta_x = continuous ? x - pointer_previous_x : 0;
        pointer_delta_y = continuous ? y - pointer_previous_y : 0;
        pointer_previous_x = x; pointer_previous_y = y;
        pointer_wheel = pending_wheel; pending_wheel = 0;
    }
    capture_legacy_pages();
    if (motion.next < motion.actions.size()) advance_actor(motion,nullptr);
    for (auto& [index,member] : follower_motion) {
        auto& state = member.route;
        if (state.next < state.actions.size()) advance_actor(state,nullptr,index);
    }
    const bool allow_auto = on_map() && can_walk();
    for (auto& event : place.map.events) {
        auto it = event_motion.find(event.id);
        const Page* page = allow_auto ? active_page(event) : nullptr;
        const size_t page_idx = page ? size_t(page - event.pages.data()) : event.pages.size();
        if (it != event_motion.end()) {
            auto& state = it->second;
            if (state.autonomous && (!page || state.page != page_idx)) {
                state.actions.clear();
                state.next = 0;
                state.end = 0;
                state.autonomous = false;
            } else if (state.next < state.actions.size()) {
                const Point before{2 * int(event.x) + state.remainder.x,
                                   2 * int(event.y) + state.remainder.y};
                advance_actor(state,&event);
                if (unsupported) return;
                const Point after{2 * int(event.x) + state.remainder.x,
                                  2 * int(event.y) + state.remainder.y};
                // A through actor skips blocked-route collision checks, but
                // its autonomous contact trigger still fires upon arrival.
                // Do not trigger on pre-existing overlap or a forced route.
                if (page && page->trigger == 4 && state.autonomous && state.through &&
                    before != after && after == player_half() && !talking() &&
                    active_page(event) == page) {
                    trigger(event);
                    return;
                }
            }
        }
        const uint8_t move_type = page ? page->route.settings[3] : 0;
        if (!page || (move_type != 1 && move_type != 3) || (move_type == 1 && page->route.steps.empty())) continue;
        if (it == event_motion.end() || !it->second.autonomous) {
            if (it != event_motion.end() && (it->second.repeat || it->second.end > clock)) continue;
            Motion m = initial_motion(event,page);
            if (it != event_motion.end()) m.remainder = it->second.remainder;
            m.autonomous = true;
            m.end = clock + idle_delay(m.frequency);
            it = event_motion.insert_or_assign(event.id,std::move(m)).first;
        }
        if (advance_autonomous(it->second,event,*page) && !talking()) {
            // A touch event may replace the map and invalidate the iterator.
            trigger(event);
            return;
        }
        if (unsupported) return;
    }
}

void World::advance_actor(Motion& state, Event* event, std::optional<size_t> follower) {
    constexpr int directions[] = {2,4,6,8};
    while (state.next < state.actions.size()) {
        auto& a = state.actions[state.next];
        if (clock < a.at) break;
        if (a.code <= 3 && !state.fixed && !a.keep_direction) state.direction = directions[a.code];
        if (a.code >= 4 && a.code <= 7 && !state.fixed && !a.keep_direction) {
            // Select the four-direction fallback just once, including when
            // a host update advances past the entire diagonal step.
            if (!a.arg) {
                const int horizontal = (a.code & 1) ? 6 : 4;
                a.arg = state.direction == 10-horizontal ? horizontal : (a.code < 6 ? 2 : 8);
            }
            state.direction = a.arg;
        }
        if (a.code == 21 && a.arg && !state.fixed) state.direction = a.arg;
        if (clock < a.end) break;
        switch (a.code) {
        case 0: case 1: case 2: case 3:
        case 4: case 5: case 6: case 7: case 21:
            if (event) {
                event->x = uint32_t(a.target.x/2);
                event->y = uint32_t(a.target.y/2);
            } else if (follower) follower_motion.at(*follower).half = a.target;
            else player = {a.target.x/2, a.target.y/2};
            state.remainder = {a.target.x%2, a.target.y%2};
            break;
        case 8: case 9: case 10: case 11: state.direction = directions[a.code-8]; break;
        case 12: case 13: case 14: case 15: {
            static constexpr int diagonal[] = {1, 3, 7, 9};
            if (!state.fixed) state.direction = diagonal[a.code-12];
            break;
        }
        case 22: case 23: {
            constexpr int ring[] = {2,4,8,6};
            const auto i = std::find(std::begin(ring),std::end(ring),state.direction) - std::begin(ring);
            state.direction = ring[(i + (a.code == 22 ? 1 : 3)) % 4];
            break;
        }
        case 26: {
            if (state.fixed) break;
            const auto p = player_half();
            const int dx = p.x-a.target.x, dy = p.y-a.target.y;
            state.direction = std::abs(dx) > std::abs(dy) ? (dx < 0 ? 4 : 6) : (dy < 0 ? 8 : 2);
            break;
        }
        case 28:
            if (a.address >= 2000000) globals[a.address] = a.arg;
            else locals[{place.name,event->id}].at(a.address-1100000) = a.arg;
            check_automatic = true;
            break;
        case 55: {
            auto& dest = a.address >= 2000000 ? globals[a.address]
                : locals[{place.name,event->id}].at(a.address-1100000);
            dest = int(uint32_t(dest) + uint32_t(a.arg));
            check_automatic = true;
            break;
        }
        case 29: state.speed = a.arg; break;
        // The interval applies to autonomous dispatch, never to forced waits.
        case 30: state.frequency = a.arg; break;
        case 31: state.animation_speed = a.arg; break;
        case 32: case 33:
            state.idle = a.code == 32;
            state.idle_start = a.at;
            break;
        case 34: case 35: state.animate = a.code == 34; break;
        case 36: case 37: state.fixed = a.code == 36; break;
        case 38: case 39: state.through = a.code == 38; break;
        case 40: case 41: state.above = a.code == 40; break;
        case 44:
            if (event) state.graphic = db.system.at(8).strings.at(a.arg).at(0);
            else if (follower) {
                if (*follower >= followers.size()) followers.resize(*follower+1);
                followers[*follower] = db.system.at(8).strings.at(a.arg).at(0);
            }
            else hero = db.system.at(8).strings.at(a.arg).at(0);
            break;
        case 45: state.opacity = a.arg; break;
        case 58: state.height_offset = a.arg; break;
        case 46:
            if (!sound({140,0,{(a.arg<<8)|32,0,0,0},{},{},{}},db.system)) {
                unsupported = 201;
                return;
            }
            sounds.back().frame = int(a.at/1000);
            break;
        case 48: case 49: state.width = a.code-47; break;
        case 50: case 51: case 52: state.pattern = a.code-50; break;
        }
        ++state.next;
        if (state.next == state.actions.size() && !state.pending_steps.empty()) {
            const Point cur = event
                ? Point{2 * int(event->x) + state.remainder.x, 2 * int(event->y) + state.remainder.y}
                : follower ? follower_motion.at(*follower).half : player_half();
            const uint64_t next_at = a.end + 1000;
            std::vector<RouteAction> next_actions;
            uint64_t out_at = next_at;
            size_t next_blocked = state.pending_steps.size();
            if (!compile_route(state, event, state.pending_flags, state.pending_steps, 0,
                               cur, next_at, next_actions, out_at, &next_blocked)) {
                state.pending_steps.clear();
            } else if (next_blocked < state.pending_steps.size()) {
                const Point wait_pos = next_actions.empty() ? cur : next_actions.back().target;
                next_actions.push_back({out_at, out_at + 1000, 47, 1, wait_pos, -1});
                out_at += 1000;
                state.pending_steps.erase(state.pending_steps.begin(),
                                          state.pending_steps.begin() + next_blocked);
                state.actions = std::move(next_actions);
                state.next = 0;
                state.end = state.repeat ? 0 : out_at;
            } else {
                state.pending_steps.clear();
                state.actions = std::move(next_actions);
                state.next = 0;
                state.end = state.repeat ? 0 : out_at;
            }
        } else if (state.repeat && state.next == state.actions.size()) {
            if (state.repeat_steps.empty()) {
                // Rewind on completion and dispatch again on the next frame.
                const auto period = a.end - state.actions.front().at + 1000;
                const auto shift = ((clock - a.end) / period + 1) * period;
                for (auto& action : state.actions) {
                    action.at += shift;
                    action.end += shift;
                }
                state.next = 0;
            } else {
                const Point cur = event
                    ? Point{2 * int(event->x) + state.remainder.x, 2 * int(event->y) + state.remainder.y}
                    : follower ? follower_motion.at(*follower).half : player_half();
                constexpr uint64_t gap = 1000;
                const uint64_t next_at = a.end + gap;
                std::vector<RouteAction> next_actions;
                uint64_t out_at = next_at;
                size_t next_blocked = state.repeat_steps.size();
                if (!compile_route(state, event, state.repeat_flags, state.repeat_steps, 0,
                                   cur, next_at, next_actions, out_at, &next_blocked)) {
                    next_actions.clear();
                    next_actions.push_back({next_at, next_at + gap, 47, int(gap / 1000), cur, -1});
                } else if (next_blocked < state.repeat_steps.size()) {
                    const Point wait_pos = next_actions.empty() ? cur : next_actions.back().target;
                    next_actions.push_back({out_at, out_at + 1000, 47, 1, wait_pos, -1});
                    out_at += 1000;
                    state.pending_flags = state.repeat_flags;
                    state.pending_steps.assign(state.repeat_steps.begin() + next_blocked,
                                               state.repeat_steps.end());
                } else if (next_actions.empty() || out_at == next_at) {
                    next_actions.clear();
                    next_actions.push_back({next_at, next_at + gap, 47, int(gap / 1000), cur, -1});
                }
                state.actions = std::move(next_actions);
                state.next = 0;
            }
        }
    }
    if (!event && !follower) {
        facing = Facing(state.direction);
        above_tiles = state.above;
    }
}

Point World::route_pixels(const Motion& state, Point pos, bool is_player) const {
    const int half = config.tile_size/2;
    Point pixels{pos.x*half,pos.y*half};
    if (state.next >= state.actions.size()) return pixels;
    const auto& a = state.actions[state.next];
    if (clock <= a.at) return pixels;
    if (a.code == 21) {
        const auto elapsed = int64_t(clock-a.at), length = int64_t(a.end-a.at);
        pixels.x += int(elapsed*(a.target.x-pos.x)*half/length);
        pixels.y += int(elapsed*(a.target.y-pos.y)*half/length);
        return pixels;
    }
    if (a.code > 7) return pixels;
    const int rate = (is_player ? config.hero_speeds : config.event_speeds).at(state.speed);
    const auto distance = int(std::min<uint64_t>((clock-a.at)*rate/4000, config.tile_size));
    pixels.x += std::clamp((a.target.x-pos.x)*half, -distance, distance);
    pixels.y += std::clamp((a.target.y-pos.y)*half, -distance, distance);
    return pixels;
}

int World::route_height(const Motion& state) const {
    if (state.next >= state.actions.size()) return state.height_offset;
    const auto& a = state.actions[state.next];
    if (a.code != 21 || clock < a.at || clock >= a.end) return state.height_offset;
    const auto frame = int((clock-a.at)/1000);
    const auto length = int((a.end-a.at)/1000);
    return state.height_offset + frame * (length-frame) * 3 / (160/config.tile_size);
}

int World::route_pattern(const Motion& state, int fallback) const {
    if (state.next >= state.actions.size() || state.actions[state.next].code > 7) {
        if (!state.idle || state.animation_speed < 0 || state.animation_speed > 6 ||
            clock < state.idle_start) return fallback;
        // Idle animation accumulates three quarter-ticks per logical frame.
        constexpr int normal[] = {0,6,10,16,24,60,84};
        constexpr int wide[] = {0,3,5,8,12,40,63};
        const int threshold = (config.patterns == 5 ? wide : normal)[state.animation_speed];
        const int interval = threshold*4/3 + 1;
        const int last = config.patterns-1;
        const int phase = int((clock-state.idle_start)/1000/interval % (2*last));
        return last - std::abs((phase+last/2) % (2*last) - last);
    }
    const auto& a = state.actions[state.next];
    if (!state.animate || clock < a.at) return fallback;
    const auto elapsed = clock - a.at;
    const auto duration = a.end - a.at;
    if (elapsed*4 < duration || elapsed*4 >= duration*3) return fallback;
    return (state.next % 2) ? 0 : config.patterns-1;
}

Point World::player_pixels() const { return route_pixels(motion,player_half(),true); }
std::optional<World::ActorPose> World::routed_follower(size_t index) const {
    auto it = follower_motion.find(index);
    if (it == follower_motion.end() || index >= followers.size()) return std::nullopt;
    const auto& [state,half] = it->second;
    auto pixels = route_pixels(state,half,true);
    const auto height = route_height(state);
    pixels.y -= height;
    return ActorPose{half,pixels,state.direction,route_pattern(state,state.pattern),
                     state.opacity,state.above,followers[index],-1,height > 0};
}
int World::jump_height() const { return route_height(motion); }
int World::player_pattern(int fallback) const {
    return route_pattern(motion, motion.animate && fallback != 1 ? fallback : motion.pattern);
}

void World::capture_legacy_pages() {
    if (!legacy_page_switch_erase() || legacy_page_tick == clock / 1000) return;
    legacy_page_tick = clock / 1000;
    legacy_page_indices.clear();
    // Pre-3.23 map pages can cancel a temporary erase on the frame they switch.
    // Reuse storage across ticks. A single-page event cannot switch pages.
    for (const auto& e : place.map.events) {
        const auto* page = e.pages.size() > 1 ? active_page(e) : nullptr;
        legacy_page_indices.push_back(page ? size_t(page - e.pages.data()) : e.pages.size());
    }
}

bool World::erase_event(const Command& cmd) {
    if (cmd.args.size() != 2 || !cmd.texts.empty()) return false;
    const int target = value(cmd.args[0]), duration = value(cmd.args[1]);
    if ((target < 0 && target != -2) || duration < 0 || duration > 360000) return false;
    if (target == -2) {
        // After a map transfer, the executing event frame still belongs to its
        // origin map; self-erasure must not delete an unrelated same-ID event on
        // the destination map.
        for (auto it = frames.rbegin(); it != frames.rend(); ++it) {
            if (!it->origin_map.empty()) {
                if (it->origin_map != place.name) return true;
                break;
            }
        }
    }
    const auto id = target == -2 ? event_id : uint32_t(target);
    const auto& events = place.map.events;
    auto it = std::find_if(events.begin(),events.end(),[id](const Event& e){ return e.id == id; });
    if (it == events.end()) return true;
    if (erased_events.contains(id)) return true;
    if (legacy_page_switch_erase()) {
        capture_legacy_pages();
        const auto index = size_t(it - events.begin());
        const auto* selected = active_page(*it);
        if (index < legacy_page_indices.size() && selected &&
            legacy_page_indices[index] < it->pages.size() &&
            legacy_page_indices[index] != size_t(selected - it->pages.data())) {
            check_automatic = true;
            return true;
        }
    }
    // Freeze the visible sprite before cancelling its route. The executing
    // frame owns its program, so self-erasure can finish the current command list.
    ErasedEvent erased;
    if (duration) {
        if (auto pose = visible_event(*it)) {
            erased = {{clock,uint64_t(duration)*1000},pose->half,pose->pixels,
                      pose->direction,pose->pattern,pose->opacity,pose->chip,
                      pose->above,pose->graphic,pose->airborne};
        }
    }
    erased_events.emplace(id,std::move(erased));
    event_motion.erase(id);
    automatic_pages.erase(id);
    std::erase(reserved_events,id);
    return true;
}

std::optional<World::ActorPose> World::visible_event(const Event& event) const {
    if (auto it = erased_events.find(event.id); it != erased_events.end()) {
        const auto& e = it->second;
        const int opacity = int(e.opacity * (1.f - e.fade.progress(clock)));
        if (!opacity) return {};
        return ActorPose{e.half,e.pixels,e.direction,e.pattern,opacity,e.above,e.graphic,e.chip,e.airborne};
    }
    const auto* page = active_page(event);
    if (!page && !routed(event.id)) return {};
    auto pose = event_pose(event,page);
    if (page) pose.chip = page->chip;
    return pose;
}

World::ActorPose World::event_pose(const Event& event, const Page* active) const {
    static const Page empty{};
    const auto& page = active ? *active : empty;
    const int x = int(event.x), y = int(event.y);
    const auto it = event_motion.find(event.id);
    const auto index = it == event_motion.end() ? event.pages.size() : it->second.page;
    const auto* owner = index < event.pages.size() ? &event.pages[index] : nullptr;
    // A page change replaces the sprite settings, but the fractional
    // coordinates still belong to the map event.
    const auto remainder = it == event_motion.end() ? Point{} : it->second.remainder;
    const Point half{2*x+remainder.x,2*y+remainder.y};
    if (it == event_motion.end() || owner != active)
        return {half,{half.x*config.tile_size/2,half.y*config.tile_size/2},page.direction,page.pattern,
                page.opacity,(page.route.settings[4]&16) != 0,page.graphic};
    const auto& state = it->second;
    auto pixels = route_pixels(state,half,false);
    const int height = route_height(state);
    pixels.y -= height;
    return {half,pixels,state.direction,route_pattern(state,state.pattern),state.opacity,
            state.above,state.graphic ? *state.graphic : page.graphic,-1,height > 0};
}

bool World::save_variable(const Command& cmd) {
    const auto& a = cmd.args;
    if (a.size() != 4 || (a[3] != 0 && a[3] != 1)) return false;
    const auto key = save_key(a[1]);
    if (key.empty() || !fetch_slot(key)) return false;
    const int address = a[3] ? value(a[2]) : a[2];
    bool is_db = address >= 1100000000 && address < 1200000000;
    bool text = (address >= 3000000 && address < 3100000) ||
                (address >= 9900000 && address < 9901000);
    int db_default = 0;
    if (is_db) {
        const size_t table = size_t(address / 1000000 % 100);
        const size_t field = size_t(address % 100);
        if (table >= db.state.size() || field >= db.state[table].fields.size()) return false;
        text = db.state[table].fields[field] >= 2000;
        if (!text && db.state[table].defaults.size() == db.state[table].fields.size())
            db_default = db.state[table].defaults[field];
    } else if (!text && !(address >= 2000000 && address < 3000000) &&
               !(address >= 9000000 && address < 9001000)) {
        return false;
    }
    auto found = slots.find(key);
    if (cmd.opcode == 221) {
        const bool exists = found != slots.end();
        if (text) {
            auto* dest = string_variable(a[0]);
            if (!dest) return false;
            if (exists && found->second.texts.contains(address)) {
                *dest = found->second.texts.at(address);
            } else if (exists && (is_db || address >= 9900000)) {
                std::string val;
                *dest = read_save_db_cell(found->second, address, nullptr, &val) ? std::move(val) : std::string{};
            } else {
                dest->clear();
            }
        } else {
            auto* dest = variable(a[0]);
            if (!dest) return false;
            if (address == 9000024) *dest = exists;
            else if (exists && found->second.numbers.contains(address)) {
                *dest = found->second.numbers.at(address);
            } else if (exists && is_db) {
                int val = db_default;
                *dest = read_save_db_cell(found->second, address, &val, nullptr) ? val : db_default;
            } else {
                *dest = is_db ? db_default : 0;
            }
        }
        return true;
    }
    SaveSlot slot = found == slots.end() ? SaveSlot{} : found->second;
    if (text) {
        const auto* source = string_variable(a[0]);
        if (!source) return false;
        slot.texts[address] = *source;
    } else {
        const int number = value(a[0]);
        slot.numbers[address] = number;
    }
    return store_slot(key,std::move(slot));
}

bool World::common_condition_met(const Common& event) {
    const int address = event.condition_address;
    int lhs = 0;
    try {
        lhs = address >= 1600000 && address < 1600100
            ? common_values[event.id][address - 1600000] : value(address);
    } catch (const std::invalid_argument&) {
        return false;
    }
    return compare(lhs, event.condition_value, event.trigger >> 4);
}

void World::parallel_frame(std::vector<ScriptIssue>& issues, unsigned& budget) {
    capture_legacy_pages();
    for (const auto& event : db.common) {
        const int trigger = event.trigger & 15;
        if (trigger != 2 && trigger != 3) continue;
        if (!budget) throw std::runtime_error("Parallel execution limit exceeded");
        --budget;
        auto& task = parallel[event.id];
        if (task.failed) continue;
        if (trigger == 2) {
            const int address = event.condition_address;
            int lhs;
            try {
                lhs = address >= 1600000 && address < 1600100
                    ? common_values[event.id][address - 1600000] : value(address);
            } catch (const std::invalid_argument&) {
                issues.push_back({event.id, 0, 0, {address}});
                task.failed = true;
                continue;
            }
            if (!compare(lhs, event.condition_value, event.trigger >> 4)) {
                task = {};
                continue;
            }
        }
        if (task.wake > clock) continue;
        if (task.stack.empty()) {
            task.current_event = event_id;
            task.stack.push_back({event.program, 0, 0, Call{event.id}});
        }
        run_parallel(task,event.id,issues,budget);
    }
    // A parallel map page owns its self variables and waits even when the
    // foreground is inside a common event or waiting on a choice.
    if (!options.empty()) sys[20] = int(selection);
    for (const auto& event : place.map.events) {
        const auto* page = active_page(event);
        if (!page || page->trigger != 2) {
            map_tasks.erase(event.id);
            continue;
        }
        if (!budget) throw std::runtime_error("Parallel execution limit exceeded");
        --budget;
        auto& task = map_tasks[event.id];
        const auto index = size_t(page - event.pages.data());
        if (task.page != index) {
            task = {};
            task.page = index;
        }
        if (task.failed || task.wake > clock) continue;
        if (task.stack.empty()) {
            task.current_event = event.id;
            task.stack.push_back({page->commands,0,0});
        }
        run_parallel(task,event.id,issues,budget);
    }
    if (pending_transfer) {
        const auto target = *pending_transfer;
        pending_transfer.reset();
        if (!transfer_player(target)) unsupported = 130;
    }
}

void World::run_parallel(Parallel& task, uint32_t owner, std::vector<ScriptIssue>& issues,
                         unsigned& budget) {
    int wait_result = input_key;
    if (task.key_wait) {
        const int raw = task.key_wait->raw_key;
        const int mask = task.key_wait->mask;
        if (raw) {
            if (input_key != raw && !keyboard_held[raw - 100] &&
                !virtual_keyboard_matches(raw,input_key,held_keys,key_control,keyboard_held)) return;
            wait_result = raw;
        } else if ((mask & 0xf00) == 0x300) {
            const int btn = mouse_button(mask, pressed_buttons);
            if (!btn) return;
            wait_result = btn;
        } else if (!accepts_key(mask, input_key) || key_control[input_key] == 2) {
            return;
        }
    }
    task.wake = 0;
    foreground_busy = talking();
    in_parallel = true;
    // A nested map page may yield and resume in another frame.
    std::swap(event_id,task.current_event);
    frames.swap(task.stack);
    std::swap(wake, task.wake);
    key_wait.swap(task.key_wait);
    if (key_wait) {
        // Resolve the destination in this task's map/common call context.
        if (auto* dest = variable(key_wait->destination)) *dest = wait_result;
        else unsupported = 123;
        key_wait.reset();
        check_automatic = true;
    }
    if (!unsupported) run_commands(budget, &task);
    if (!unsupported && !foreground_busy && (!message.empty() || !options.empty())) {
        // Parallel event opened a foreground message or choice while foreground was idle;
        // promote its remaining stack to foreground so player input resumes it normally.
        task.stack.clear();
        task.wake = clock + 1000;
        task.key_wait.reset();
        in_parallel = false;
        return;
    }
    key_wait.swap(task.key_wait);
    if (unsupported) {
        task.failed = true;
        size_t pc = 0;
        Args args;
        if (!frames.empty()) {
            const auto& frame = frames.back();
            pc = frame.pc;
            if (pc && frame.program[pc-1].opcode == unsupported) --pc;
            if (pc < frame.program.size()) {
                const auto& cmd = frame.program[pc];
                args = cmd.args;
                pc = cmd.source_index.value_or(pc);
            }
        }
        for (auto it = frames.rbegin(); it != frames.rend(); ++it) {
            if (it->caller_event) { owner = event_id; break; }
            if (it->call) { owner = it->call->id; break; }
        }
        issues.push_back({owner, pc, unsupported, std::move(args)});
        unsupported = 0;
    }
    frames.swap(task.stack);
    std::swap(event_id,task.current_event);
    std::swap(wake, task.wake);
    in_parallel = false;
}

std::string World::inventory() const {
    // In the sample system, user table 2 holds item names, the linked state table holds counts.
    if (db.user.size() <= 2) return {};
    const auto& names = db.user.at(2).strings;
    for (const auto& table : db.state) {
        if (table.linked_table != 2) continue;
        for (size_t i = 0; i < std::min(table.numbers.size(), names.size()); ++i) {
            if (!table.numbers[i].empty() && table.numbers[i][0] > 0 && !names[i].empty())
                return names[i][0] + "  × " + std::to_string(table.numbers[i][0]);
        }
    }
    return {};
}

int World::random_inclusive(int a, int b) {
    rng_state = next_random(rng_state);
    const int64_t lo = std::min(a, b), hi = std::max(a, b);
    const uint64_t width = uint64_t(hi - lo) + 1ull;
    return int(lo + int64_t(uint64_t(rng_state) % width));
}

bool World::calculate(const Command& cmd) {
    const auto& a = cmd.args;
    if (a.size() == 5 && (a[3] & 0x10000)) {
        // Variable range uses the same numeric options and operations as
        // a single target, with the last argument an inclusive offset.
        // Evaluate operands in sequence (aliases and random references can
        // change per slot); do not leave partial writes on an invalid command.
        const int flags = a[3] & ~0x10000;
        if (a[4] < 0 || a[4] >= 10000 || (a[3] & ~0x1ff7f) ||
            a[0] > std::numeric_limits<int>::max()-a[4]) return false;
        const auto previous_rng = rng_state;
        const auto previous_automatic = check_automatic;
        std::vector<std::pair<int*,int>> undo;
        auto rollback = [&] {
            for (auto it=undo.rbegin();it!=undo.rend();++it) *it->first=it->second;
            rng_state=previous_rng; check_automatic=previous_automatic;
        };
        Command single=cmd;
        single.args.resize(4);
        single.args[3]=flags;
        try {
            for (int i=0;i<=a[4];++i) {
                const int slot=a[0]+i;
                int address=slot;
                if (flags & 16) {
                    if (!variable(slot)) { rollback(); return false; }
                    address=value(slot);
                }
                if (a[4]>0 && string_variable(address)) continue;
                auto* dest=variable(address);
                if (!dest) {
                    if (i>0 || (flags & 16)) continue;
                    rollback(); return false;
                }
                undo.emplace_back(dest,*dest);
                single.args[0]=slot;
                if (!calculate(single)) { rollback();return false; }
            }
        } catch (const std::invalid_argument&) { rollback();return false; }
        return true;
    }
    if (a.size() != 4 && a.size() != 7) return false;
    const int flags = a[3];
    const int operation = flags & ~0x7d;
    if ((flags & 0x24) == 0x24 || (flags & 0x48) == 0x48) return false;
    int* dest = nullptr;
    bool indirect_invalid = false;
    if (a.size() == 7 && a[0] == 1100000000) {
        // The extended mutable database form names a logical field.
        // Resolve each component separately so an invalid index cannot
        // carry into the next row or table of a packed address.
        const auto table = size_t(value(a[4]));
        const auto row = size_t(value(a[5]));
        const auto field = size_t(value(a[6]));
        if (table >= db.state.size()) return false;
        dest = db.state[table].numeric_cell(row,field);
        if (dest && (flags & 16)) {
            dest = variable(*dest);
            indirect_invalid = !dest;
        }
    } else {
        // Some legacy single-target commands retain three zero fields.
        if (a.size() == 7 && (a[4] || a[5] || a[6])) return false;
        if (flags & 16) {
            if (!variable(a[0])) return false;
            dest = variable(value(a[0]));
            indirect_invalid = !dest;
        } else {
            dest = variable(a[0]);
        }
    }
    if (!dest) return indirect_invalid;
    auto operand_value = [&](int raw, int literal, int indirect) {
        if (flags & literal) return raw;
        const int number = value(raw);
        return flags & indirect ? value(number) : number;
    };
    int operand = operand_value(a[1], 4, 32);
    int rhs = operand_value(a[2], 8, 64);
    int result = *dest;
    if (operation == 0xf900) {
        double deg = (operand || rhs)
            ? std::atan2(double(rhs), double(operand)) * (1800.0 / 3.14159265358979323846)
            : 0.0;
        if (deg < 0.0) deg += 3600.0;
        *dest = int(std::lround(deg)) % 3600;
        if (in_parallel) check_automatic = true;
        return true;
    }
    if ((operation & 0x0f00) == 0x0a00 || (operation & 0x0f00) == 0x0b00) {
        // WOLF RPG sin/cos: angle is in tenths of a degree (0..3600), result is
        // scaled by 1000. Optional right-hand arithmetic combines operand and rhs.
        const int rhs_op = (operation & ~2) >> 12;
        if ((operation & ~0x7f02) || rhs_op > 6) return false;
        int angle = operand;
        if (rhs_op == 6) {
            angle = random_inclusive(operand, rhs);
        } else {
            const int bin = rhs_op == 5 ? 9 : 1 + rhs_op;
            if (!assign(angle, rhs, bin)) return false;
        }
        const double rad = double(angle) * (3.14159265358979323846 / 1800.0);
        const double trig = ((operation & 0x0f00) == 0x0a00 ? std::sin(rad) : std::cos(rad)) * 1000.0;
        const int value_out = int(std::lround(trig));
        *dest = (flags & 1) ? std::clamp(value_out, -999999, 999999) : value_out;
        if (in_parallel) check_automatic = true;
        return true;
    }
    if (flags & 2) {
        // Real-intermediate calculation mode (bit 1): evaluate RHS and assign
        // in double precision, then truncate to integer (and clamp if flags & 1).
        const int op_bits = operation & ~2;
        const int rhs_op = op_bits >> 12;
        if ((op_bits & ~0x7700) || rhs_op > 6) return false;
        double rhs_val = double(operand);
        if (rhs_op == 6) {
            rhs_val = double(random_inclusive(operand, rhs));
        } else {
            switch (rhs_op) {
            case 0: rhs_val = double(operand) + double(rhs); break;
            case 1: rhs_val = double(operand) - double(rhs); break;
            case 2: rhs_val = double(operand) * double(rhs); break;
            case 3: rhs_val = double(operand) / double(rhs ? rhs : 1); break;
            case 4: rhs_val = std::fmod(double(operand), double(rhs ? rhs : 1)); break;
            case 5: rhs_val = double(int32_t(uint32_t(operand) & uint32_t(rhs))); break;
            default: return false;
            }
        }
        double out = double(*dest);
        switch ((op_bits >> 8) & 7) {
        case 0: out = rhs_val; break;
        case 1: out += rhs_val; break;
        case 2: out -= rhs_val; break;
        case 3: out *= rhs_val; break;
        case 4: out /= (rhs_val != 0.0 ? rhs_val : 1.0); break;
        case 5: out = std::fmod(out, rhs_val != 0.0 ? rhs_val : 1.0); break;
        case 6: out = std::max(out, rhs_val); break;
        case 7: out = std::min(out, rhs_val); break;
        default: return false;
        }
        if (!std::isfinite(out)) return false;
        if (flags & 1) {
            out = std::clamp(out, -999999.0, 999999.0);
        } else if (out < double(std::numeric_limits<int>::min()) ||
                   out > double(std::numeric_limits<int>::max())) {
            return false;
        }
        *dest = int(out);
        if (in_parallel) check_automatic = true;
        return true;
    }
    if (flags & 1) {
        int64_t rhs_val = operand;
        const int rhs_op = operation >> 12;
        if (operation == 0x800 && !rhs) {
            result = int(std::clamp<int64_t>(operand < 0 ? -int64_t(operand) : int64_t(operand), -999999, 999999));
        } else if (operation == 0x102 || operation == 0x202) {
            const int64_t delta = int64_t(operand) + int64_t(rhs);
            const int64_t total = int64_t(*dest) + (operation == 0x102 ? delta : -delta);
            result = int(std::clamp<int64_t>(total, -999999, 999999));
        } else if (operation == 0x3302) {
            if (!rhs) return false;
            const int64_t scaled = int64_t(*dest) * int64_t(operand) / int64_t(rhs);
            result = int(std::clamp<int64_t>(scaled, -999999, 999999));
        } else {
            const int assign_op = (operation >> 8) & 15;
            if ((operation & ~0x7f00) || rhs_op > 6 || assign_op > 8) return false;
            if (rhs_op == 6) {
                rhs_val = random_inclusive(operand, rhs);
            } else {
                switch (rhs_op) {
                case 0: rhs_val = int64_t(operand) + int64_t(rhs); break;
                case 1: rhs_val = int64_t(operand) - int64_t(rhs); break;
                case 2: rhs_val = int64_t(operand) * int64_t(rhs); break;
                case 3: rhs_val = int64_t(operand) / (rhs ? int64_t(rhs) : 1); break;
                case 4: rhs_val = int64_t(operand) % (rhs ? int64_t(rhs) : 1); break;
                case 5: rhs_val = int64_t(int32_t(uint32_t(operand) & uint32_t(rhs))); break;
                default: return false;
                }
            }
            int64_t out = *dest;
            switch (assign_op) {
            case 0: out = rhs_val; break;
            case 1: out += rhs_val; break;
            case 2: out -= rhs_val; break;
            case 3:
                // Avoid signed int64 overflow when chaining large products before clamping.
                if (out == 0 || rhs_val == 0) out = 0;
                else {
                    const bool neg = (out < 0) != (rhs_val < 0);
                    const uint64_t a_abs = out < 0 ? uint64_t(-(out + 1)) + 1 : uint64_t(out);
                    const uint64_t b_abs = rhs_val < 0 ? uint64_t(-(rhs_val + 1)) + 1 : uint64_t(rhs_val);
                    const uint64_t prod = (a_abs > 999999ull || b_abs > 999999ull || a_abs * b_abs > 999999ull)
                        ? 999999ull : a_abs * b_abs;
                    out = neg ? -int64_t(prod) : int64_t(prod);
                }
                break;
            case 4: out /= (rhs_val ? rhs_val : 1); break;
            case 5: out %= (rhs_val ? rhs_val : 1); break;
            case 6: out = std::max(out, rhs_val); break;
            case 7: out = std::min(out, rhs_val); break;
            case 8: out = rhs_val < 0 ? -rhs_val : rhs_val; break;
            default: return false;
            }
            result = int(std::clamp<int64_t>(out, -999999, 999999));
        }
        *dest = result;
        if (in_parallel) check_automatic = true;
        return true;
    }
    if (operation == 0x102 || operation == 0x202) {
        // Real intermediate mode with addition on the right has no fractional
        // term. Widen both steps before checking the final integer range.
        const auto delta = std::int64_t(operand) + rhs;
        const auto total = std::int64_t(*dest) + (operation == 0x102 ? delta : -delta);
        if (total < std::numeric_limits<int>::min() || total > std::numeric_limits<int>::max())
            return false;
        result = int(total);
    } else if (operation == 0x3302) {
        if (!rhs) return false;
        const auto scaled = std::int64_t(*dest) * operand / rhs;
        if (scaled < std::numeric_limits<int>::min() || scaled > std::numeric_limits<int>::max())
            return false;
        result = int(scaled);
    } else {
        const int rhs_op = operation >> 12;
        const int assign_op = (operation >> 8) & 15;
        if ((operation & ~0x7f00) || rhs_op > 6 || assign_op > 8) return false;
        if (rhs_op == 6) {
            operand = random_inclusive(operand, rhs);
        } else {
            const int bin = rhs_op == 5 ? 9 : 1 + rhs_op;
            if (!assign(operand, rhs, bin)) return false;
        }
        if (assign_op == 8) {
            if (operand == std::numeric_limits<int>::min()) return false;
            result = operand < 0 ? -operand : operand;
        } else if (!assign(result, operand, assign_op)) return false;
    }
    *dest = flags & 1 ? std::clamp(result, -999999, 999999) : result;
    if (in_parallel) check_automatic = true;
    return true;
}

bool World::loop(const Command& cmd) {
    const bool counted = cmd.opcode == 179;
    if (cmd.args.size() != size_t(counted)) return false;
    auto& parent = frames.back();
    Frame body{{}, 0, parent.indent + 1};
    body.repeats = counted ? value(cmd.args[0]) : -1;
    while (parent.pc < parent.program.size()) {
        const auto& c = parent.program[parent.pc++];
        if (c.indent > parent.indent) body.program.push_back(c);
        else if (c.indent == parent.indent && c.opcode == 498 && c.args.empty()) {
            if (!counted || body.repeats > 0) frames.push_back(std::move(body));
            return true;
        } else return false;
    }
    return false;
}

bool World::sound(const Command& cmd, const std::vector<Table>& system) {
    const auto& a = cmd.args;
    if (a.size() < 4 || a.size() > 8) return false;
    const auto bits = uint32_t(a[0]);
    const int exec = bits & 15;
    const int kind = (bits >> 4) & 15;
    if (exec > 3 || kind > 2) return false;
    // Preload and cache-release commands do not alter active playback.
    if (exec != 0) return true;
    Sound cue;
    cue.channel = SoundChannel(kind);
    auto enqueue = [&](Sound value) {
        // A slow renderer can advance several logical frames at once. The
        // audio backlog is cosmetic; keep it bounded without stopping the
        // event VM when a burst exceeds the host's playback capacity.
        if (sounds.size() >= 32) {
            auto it=std::find_if(sounds.begin(),sounds.end(),[](const Sound& old) {
                return old.channel==SoundChannel::effect && !old.file.empty();
            });
            if (it==sounds.end()) it=std::find_if(sounds.begin(),sounds.end(),[&](const Sound& old) {
                return old.channel==value.channel;
            });
            if (it==sounds.end()) it=sounds.begin();
            sounds.erase(it);
        }
        sounds.push_back(std::move(value));
    };
    const bool effect = cue.channel == SoundChannel::effect;
    cue.seek_ms = value(a[3]);
    if (cue.seek_ms < 0 || cue.seek_ms > 36000000) return false;
    const auto source = bits >> 24;
    cue.frame = title_frame();
    cue.fade = value(a[1]);
    if (cue.fade < 0 || cue.fade > 360000) return false;
    auto update_track = [&](bool playing, int db_id) {
        if (effect) return;
        auto& track = kind == 0 ? bgm_track : bgs_track;
        auto& sys_str = system_strings[kind == 0 ? 33 : 34];
        if (!playing) {
            track = {};
            sys_str.clear();
            return;
        }
        track.active = true;
        track.id = db_id;
        track.start = clock;
        track.pitch = cue.pitch;
        track.duration_ms = 0;
        sys[kind == 0 ? 95 : 97] = cue.volume;
        sys[kind == 0 ? 96 : 98] = cue.pitch;
        sys_str = cue.file;
        if (!data.empty() && !cue.file.empty()) {
            try {
                track.duration_ms = audio_duration_ms(audio_asset(data, cue.file));
            } catch (const std::exception&) {
            }
        }
    };
    int db_id = -1;
    if (source == 2 && !a[2] && a.size() >= 6 && cmd.texts.size() == 1) {
        cue.file = expand(cmd.texts.front());
        cue.file.resize(std::min(cue.file.size(), cue.file.find_first_of("\r\n")));
        if (!effect && cue.file.empty()) {
            // A direct BGM/BGS stop carries the same fade as a database stop.
            update_track(false, -1);
            enqueue(std::move(cue));
            return true;
        }
        cue.volume = value(a[4]);
        cue.pitch = value(a[5]);
        if (effect && a.size() >= 7) cue.pan = value(a[6]);
        if (!effect && a.size() >= 7) {
            const int loop = value(a[6]);
            if (loop < -2 || loop == -1 || loop > 36000000) return false;
            // For MIDI this field is a key transposition, not a PCM loop point.
            // Keep nonzero MIDI transposition diagnostic until implemented.
            if (loop > 0 && audio_extension(cue.file) == ".mid") return false;
            cue.loop = loop != -2;
            cue.loop_start_ms = std::max(0, loop);
        }
    } else if (source <= 1 || (bits >> 8) == 0xffffff) {
        const int id = source == 1 ? value(a[2]) : int((bits >> 8) & 65535);
        if (id == -1 || id == 65535) {
            if (effect && cue.seek_ms) return false;
            if (!effect) update_track(false, -1);
            enqueue(std::move(cue)); // an empty file stops this channel
            return true;
        }
        db_id = id;
        const auto table_index = size_t(kind + 1);
        if (system.size() <= table_index || id < 0) return false;
        const auto& table = system[table_index];
        const auto row = size_t(id);
        if (row >= table.strings.size() || row >= table.numbers.size() ||
            table.strings[row].empty() || table.numbers[row].size() < 2) return false;
        cue.file = table.strings[row][0];
        cue.volume = table.numbers[row][0];
        cue.pitch = table.numbers[row][1];
        if (a.size() == 8) cue.pan = value(a[7]);
    } else return false;
    // A silent terrain entry can expand to an empty effect name with
    // zero volume and pitch. An explicit empty direct SE with normal
    // volume/pitch instead requests the same stop-all cue as database -1.
    if (effect && source == 2 && cue.file.empty()) {
        if (cue.fade || cue.seek_ms || cue.pan) return false;
        if (!cue.volume && !cue.pitch) return true;
        enqueue(std::move(cue));
        return true;
    }
    if (effect && cue.fade && (cue.pan || cue.file.empty())) return false;
    if (!cue.pitch) cue.pitch = 100;
    if (!cue.volume && (source < 2 || effect)) cue.volume = 100;
    if (audio_extension(cue.file).empty()) return false;
    if (cue.pitch < 10 || cue.pitch > 400) return false;
    cue.volume = std::clamp(cue.volume, 0, 100);
    cue.pan = std::clamp(cue.pan, -255, 255);
    update_track(true, db_id);
    enqueue(std::move(cue));
    return true;
}

bool World::picture(const Command& cmd) {
    const auto& a = cmd.args;
    if (a.size() < 3 || a[2] != 0) return false;
    const int id = value(a[1]);
    if ((a[0] & 15) == 2 && !(a[0] & ~0x100ffff)) {
        const bool range = (a[0] & 0x1000000) != 0;
        if (range ? a.size() != 6 : (a.size() != 3 && a.size() != 4 && a.size() != 5)) return false;
        int first = id, last = range ? value(a[5]) : id;
        if (last < first) std::swap(first, last);
        pictures.erase(pictures.lower_bound(first), pictures.upper_bound(last));
        std::erase_if(startup_pictures, [&](const auto& layer) { return first <= layer.id && layer.id <= last; });
        return true;
    }
    if (a[0] != 0x1020 || a.size() != 11 || a[3] != 1 || a[4] != 1 || a[5] != 1 ||
        a[6] != 255 || a[9] != 100 || a[10] || cmd.texts.size() != 1 ||
        (!pictures.contains(id) && pictures.size() >= 32)) return false;
    auto text = expand(cmd.texts.front());
    if (text.size() > 1024) return false;
    if (text.starts_with("<C>")) text.erase(0, 3);
    pictures[id] = {std::move(text), {value(a[7]), value(a[8])}};
    return true;
}

bool World::condition(const Command& cmd) {
    const auto& a = cmd.args;
    if (a.empty() || (a[0] & ~31) || !(a[0] & 15)) return false;
    const int count = a[0] & 15; // bit 4 indicates an else block
    const bool text = cmd.opcode == 112;
    size_t expected = 1 + size_t(count) * (text ? 1 : 3);
    if (a.size() < expected) return false;
    if (text) {
        // Bit 24 selects a variable RHS. The trailing array is indexed by
        // case and ends at the last variable, with gaps for literal cases.
        for (int i = 0; i < count; ++i) {
            const auto flags = uint32_t(a[1+i]) >> 24;
            if (flags & ~0x31u) return false;
            if (flags & 1) expected = 2 + count + i;
            else if (size_t(i) >= cmd.texts.size()) return false;
        }
    }
    if (a.size() != expected) return false;
    int selected = 0;
    for (int i = 0; i < count; ++i) {
        if (text) {
            const uint32_t ref = uint32_t(a[1+i]);
            const uint32_t mode = ref >> 28;
            auto* s = string_variable(int(ref & 0xffffff));
            if (!s) return false;
            std::string rhs;
            if (ref & 0x1000000) {
                const auto* source = string_variable(a[1+count+i]);
                if (!source) return false;
                rhs = *source;
            } else rhs = expand(cmd.texts[i]);
            const bool matched = mode == 0 ? (*s == rhs)
                               : mode == 1 ? (*s != rhs)
                               : mode == 2 ? (s->find(rhs) != std::string::npos)
                                           : s->starts_with(rhs);
            if (matched) {
                selected = i + 1;
                break;
            }
            continue;
        }
        const int j = 1 + i * 3;
        const int cmp = a[j+2] & 0x0f;
        if ((a[j+2] & ~0x1f) || cmp > 6) return false;
        const int rhs = (a[j+2] & 0x10) ? a[j+1] : value(a[j+1]);
        if (compare(value(a[j]), rhs, cmp)) {
            selected = i + 1;
            break;
        }
    }
    auto& parent = frames.back();
    Frame child{{}, 0, parent.indent + 1};
    bool take = false;
    while (parent.pc < parent.program.size()) {
        const auto& c = parent.program[parent.pc++];
        if (c.indent > parent.indent) {
            if (take) child.program.push_back(c);
        } else if (c.indent != parent.indent) return false;
        else if (c.opcode == 401 && c.args.size() == 1) take = c.args[0] == selected;
        else if (c.opcode == 420) take = !selected;
        else if (c.opcode == 499) {
            if (!child.program.empty()) frames.push_back(std::move(child));
            return true;
        } else return false;
    }
    return false;
}

bool World::jump(const Command& cmd) {
    if (cmd.texts.empty()) return false;
    const auto name = expand(cmd.texts.front());
    for (size_t depth = frames.size(); depth; --depth) {
        const auto& frame = frames[depth-1];
        const auto& program = frame.program;
        bool helper_loop = false;
        for (size_t j = 0; j < program.size(); ++j) {
            const auto& c = program[j];
            if (c.indent == frame.indent)
                helper_loop = c.opcode == 179 && c.args.size() == 1 &&
                              (c.args.front() == 0 || c.args.front() == 1);
            if (c.opcode != 212 || c.texts.empty() || c.texts.front() != name) continue;
            if (c.indent == frame.indent) {
                frames.resize(depth);
                frames.back().pc = j + 1;
                return true;
            }
            // Shared helpers may also run once during initialization.
            // Keep the caller block reachable for its return label.
            if (helper_loop && c.indent == frame.indent + 1) {
                auto end = j + 1;
                while (end < program.size() && program[end].indent > frame.indent) ++end;
                if (end == program.size() || program[end].opcode != 498) return false;
                Frame helper{{program.begin()+j+1, program.begin()+end}, 0, c.indent};
                frames.push_back(std::move(helper));
                return true;
            }
        }
        if (frame.call_boundary()) break;
    }
    // Fall back to jumping into any nested block (if/else/choice/loop) inside the
    // current event or common-event root program, matching official Game.exe label jumps.
    size_t root = 0;
    for (size_t depth = frames.size(); depth; --depth) {
        if (frames[depth - 1].call_boundary()) { root = depth - 1; break; }
    }
    const auto& program = frames[root].program;
    const int base_indent = frames[root].indent;
    for (size_t j = 0; j < program.size(); ++j) {
        const auto& target = program[j];
        if (target.opcode != 212 || target.texts.empty() || target.texts.front() != name) continue;
        if (target.indent < base_indent) continue;
        if (target.indent == base_indent) {
            frames.resize(root + 1);
            frames.back().pc = j + 1;
            return true;
        }
        // Build the chain of enclosing blocks from base_indent up to target.indent - 1.
        struct Block { size_t body_start, body_end, resume_pc; int indent, repeats; };
        std::vector<Block> chain;
        bool valid = true;
        size_t cur_begin = 0, cur_end = program.size();
        for (int lvl = base_indent; lvl < target.indent; ++lvl) {
            // Find the nearest command at indent == lvl strictly before j inside [cur_begin, cur_end).
            size_t opener = j;
            bool found_opener = false;
            for (size_t k = j; k > cur_begin; --k) {
                if (program[k - 1].indent == lvl) {
                    opener = k - 1;
                    found_opener = true;
                    break;
                }
            }
            if (!found_opener) { valid = false; break; }
            const int op = program[opener].opcode;
            if (op == 170 || op == 179) {
                size_t close = j + 1;
                while (close < cur_end && program[close].indent > lvl) ++close;
                if (close >= cur_end || program[close].indent != lvl || program[close].opcode != 498) {
                    valid = false;
                    break;
                }
                const int reps = op == 170 ? -1 : 1;
                chain.push_back({opener + 1, close, close + 1, lvl + 1, reps});
                cur_begin = opener + 1;
                cur_end = close;
            } else if (op == 401 || op == 420 || op == 421) {
                size_t branch_end = j + 1;
                while (branch_end < cur_end && program[branch_end].indent > lvl) ++branch_end;
                size_t end_if = branch_end;
                while (end_if < cur_end) {
                    if (program[end_if].indent == lvl && program[end_if].opcode == 499) break;
                    ++end_if;
                }
                if (end_if >= cur_end || program[end_if].indent != lvl || program[end_if].opcode != 499) {
                    valid = false;
                    break;
                }
                chain.push_back({opener + 1, branch_end, end_if + 1, lvl + 1, 0});
                cur_begin = opener + 1;
                cur_end = branch_end;
            } else {
                valid = false;
                break;
            }
        }
        if (!valid) continue;
        frames.resize(root + 1);
        size_t parent_offset = 0;
        for (size_t idx = 0; idx < chain.size(); ++idx) {
            const auto& blk = chain[idx];
            frames.back().pc = blk.resume_pc - parent_offset;
            const size_t next_pc = (idx + 1 == chain.size()) ? (j + 1 - blk.body_start) : 0;
            Frame child{{program.begin() + blk.body_start, program.begin() + blk.body_end},
                        next_pc, blk.indent, {}, blk.repeats};
            frames.push_back(std::move(child));
            parent_offset = blk.body_start;
        }
        return true;
    }
    return false;
}

bool World::shop_menu(int result) {
    if (db.state.size() <= 19 || db.state[19].name != "万能ｳｨﾝﾄﾞｳ一時DB" ||
        db.state[19].fields != Args{2000,1000,1001,1002,2001,2002,2003,1003,1004,2004,2005} ||
        db.state[18].numbers.size() <= 61 || db.state[18].numbers[17].empty()) return false;
    const auto& window = db.state[19];
    const auto count = size_t(db.state[18].numbers[17][0]);
    if (count > window.numbers.size() || count > 200) return false;
    for (size_t i = 0; i < count; ++i) {
        const auto& row = window.numbers[i];
        auto label = window.strings[i][0] + "   " + std::to_string(row[2]) + window.strings[i][2];
        label += "   ×" + std::to_string(row[3]);
        if (!row[1]) label += "  (余额不足)";
        options.push_back({std::move(label), {}});
    }
    options.push_back({"离开商店", {}});
    begin_choices();
    for (auto& option : options) format_choice(option);
    shop_result = result;
    return true;
}

bool World::call_event(const Command& cmd) {
    const auto& a = cmd.args;
    if (a.empty() || cmd.route) return false;
    size_t call_depth = 0;
    for (const auto& frame : frames)
        if (frame.call || frame.caller_event) ++call_depth;
    if (call_depth >= max_call_depth) return false;
    uint32_t target_id = 0;
    if (cmd.opcode == 210) {
        const int raw = value(a[0]);
        // Map calls use the actual page index, not a common-argument mask.
        // A negative page selects the currently active page; absent
        // events/pages do nothing, as in the Windows player.
        if (raw < 500000) {
            if (a.size() > 2 || !cmd.texts.empty()) return false;
            if (raw < -1) return true;
            const auto id = raw == -1 ? event_id : uint32_t(raw);
            const auto& events = place.map.events;
            const auto found = std::find_if(events.begin(),events.end(),
                                      [id](const Event& e) { return e.id == id; });
            if (found == events.end()) return true;
            int index = 0;
            if (a.size() == 2) {
                // WOLF 3 stores variable page references one slot before
                // their one-based value; older projects use direct values.
                if (config.version >= 300) {
                    if (a[1] == std::numeric_limits<int>::max()) return false;
                    const int page = value(a[1]+1);
                    if (page == std::numeric_limits<int>::min()) return false;
                    index = page-1;
                } else index = value(a[1]);
            }
            const Page* page = index < 0 ? active_page(*found) :
                size_t(index) < found->pages.size() ? &found->pages[size_t(index)] : nullptr;
            if (!page || page->commands.empty()) return true;
            Frame child{page->commands,0,0};
            child.origin_map = place.name;
            child.caller_event = event_id;
            frames.push_back(std::move(child));
            event_id = id;
            return true;
        }
        if (raw < 600000) target_id = uint32_t(raw - 500000);
        else {
            if (db.common.empty()) return true;
            int64_t current = -1;
            for (auto it = frames.rbegin(); it != frames.rend(); ++it) {
                if (it->call) { current = int64_t(it->call->id); break; }
            }
            const int64_t idx = std::clamp<int64_t>(current + int64_t(raw) - 600100, 0,
                                                    int64_t(db.common.size()) - 1);
            target_id = uint32_t(idx);
        }
    }
    if (a.size() < 2 || (a[1] & ~0x101f0ff)) return false;
    std::string called_name;
    if (cmd.opcode == 300) {
        if (cmd.texts.empty()) return false;
        called_name = expand_variables(cmd.texts.front());
    }
    auto match = [&](const Common& c) {
        if (cmd.opcode == 300) return c.name == called_name;
        return c.id == target_id;
    };
    const size_t count = a[1] & 15;
    const size_t texts = (a[1] >> 4) & 15;
    const unsigned literals = (a[1] >> 12) & 31;
    const bool returning = (a[1] & 0x1000000) != 0;
    if (a.size() != 2 + count + texts + returning || cmd.texts.size() > 1 + texts ||
        (literals >> texts)) return false;
    auto target = std::find_if(db.common.begin(), db.common.end(), match);
    // The editor-declared parameter counts describe its dialog, not the
    // runtime calling convention. The encoded call can write any of the
    // five numeric/string parameter slots, even when a later editor change
    // reduced the declaration. Keep unpassed slots and bound every write.
    if (count > 5 || texts > 5) return false;
    if (target == db.common.end()) return true;
    const size_t supplied = count;
    const size_t supplied_texts = texts;
    // Only the explicit quest sandbox may substitute the sample shop UI.
    if (sample_quest_preview) {
        for (auto it = frames.rbegin(); it != frames.rend(); ++it) {
            if (!it->call) continue;
            if (it->call->id == 84 && common_values[84][0] == 2) {
                if (target->name == "X[移]┣ お店　描画" && !returning) return true;
                if (target->name == "X[共]万能ｳｨﾝﾄﾞｳ選択実行" && returning && count == 2)
                    return variable(a.back()) && shop_menu(a.back());
            }
            break;
        }
    }
    // Older calls may predate trailing parameters. Persistent cself slots retain
    // previous values; only supplied numeric/string arguments overwrite slots 0..4 / 5..9.
    std::array<int, 5> arg_values{};
    for (size_t i = 0; i < supplied; ++i) arg_values[i] = value(a[2 + i]);
    std::array<std::string, 5> arg_texts{};
    for (size_t i = 0; i < supplied_texts; ++i) {
        if (literals & (1u << i)) {
            if (cmd.texts.size() <= i+1) return false;
            arg_texts[i] = expand_variables(cmd.texts[i+1]);
        } else {
            const auto* source = string_variable(a[2 + count + i]);
            if (!source) return false;
            arg_texts[i] = *source;
        }
    }
    Call call;
    call.id = target->id;
    if (returning && target->result >= 0) {
        if (target->result >= 100) return false;
        const bool str_ret = target->result >= 5 && target->result <= 9;
        if (str_ret ? !string_variable(a.back()) : !variable(a.back())) return false;
        call.result = target->result;
        call.destination = a.back();
    }
    auto& dst_nums = common_values[target->id];
    for (size_t i = 0; i < supplied; ++i) dst_nums[i] = arg_values[i];
    auto& dst_strs = common_strings[target->id];
    for (size_t i = 0; i < supplied_texts; ++i) dst_strs[i] = std::move(arg_texts[i]);
    frames.push_back({target->program, 0, 0, call});
    return true;
}

void World::finish_frame() {
    if (frames.back().caller_event) event_id = *frames.back().caller_event;
    auto call = std::move(frames.back().call);
    frames.pop_back();
    if (call && call->result >= 0) {
        // Resolve the result in the caller, after removing the callee's frame.
        if (call->result >= 5 && call->result <= 9) {
            if (auto* dest = string_variable(call->destination))
                *dest = common_strings[call->id][call->result - 5];
        } else if (auto* dest = variable(call->destination)) {
            *dest = common_values[call->id][call->result];
        }
    }
}

bool World::formation(const Command& cmd) {
    const auto& a = cmd.args;
    if (a == Args{0x94} || a == Args{0xa4}) {
        const bool enable = a[0] == 0x94;
        if (!enable && following) {
            // Keep stationary followers at their last cells. An explicit
            // route already owns its position and continues independently.
            for (size_t i = 0; i < std::min(followers.size(),trail.size()); ++i) {
                if (followers[i].empty() || follower_motion.contains(i)) continue;
                const auto cell = trail[i];
                const auto ahead = i ? trail[i-1] : player_half();
                auto& member = follower_motion[i];
                member.half = cell;
                member.route.direction = ahead.x != cell.x ? (ahead.x > cell.x ? 6 : 4)
                                                           : (ahead.y > cell.y ? 2 : 8);
            }
            trail.clear();
        }
        following = enable;
        return true;
    }
    if (a == Args{0x34} || a == Args{0x44}) {
        const bool enable = a[0] == 0x34;
        if (enable && !party_sync) {
            const int facing_code = facing == Facing::down ? 2 : facing == Facing::left ? 4
                                  : facing == Facing::right ? 6 : 8;
            for (size_t i = 0; i < followers.size(); ++i) {
                if (followers[i].empty() || follower_motion.contains(i)) continue;
                auto& member = follower_motion[i];
                member.half = i < trail.size() ? trail[i] : player_half();
                member.route.direction = facing_code;
            }
            trail.clear();
        }
        party_sync = enable;
        return true;
    }
    if (a == Args{0x74}) {
        memorized_hero = hero;
        memorized_followers = followers;
        has_memorized_party = true;
        return true;
    }
    if (a == Args{0x84}) {
        if (has_memorized_party) {
            hero = memorized_hero;
            followers = memorized_followers;
            std::erase_if(follower_motion, [&](const auto& entry) {
                return entry.first >= followers.size() || followers[entry.first].empty();
            });
        }
        return true;
    }
    if (a == Args{0x54} || a == Args{0x64}) {
        party_hidden = a[0] == 0x54;
        // The leader can subsequently receive its own opacity via a route.
        motion.opacity = party_hidden ? 0 : 255;
        return true;
    }
    if (a == Args{4}) {
        gather_followers();
        std::erase(followers, std::string{});
        if (hero.empty() && !followers.empty()) {
            hero = std::move(followers.front());
            followers.erase(followers.begin());
        }
        return true;
    }
    if (a == Args{20}) {
        gather_followers();
        followers.clear();
        return true;
    }
    if (a == Args{0x24}) {
        gather_followers();
        return true;
    }
    if (a.size() == 2 && a[0] == 0 && cmd.texts.empty()) {
        const int slot = value(a[1]);
        if (slot < 1 || slot > 6) return false;
        if (slot == 1) hero.clear();
        else {
            const auto index = size_t(slot-2);
            follower_motion.erase(index);
            if (index < followers.size()) followers[index].clear();
            while (!followers.empty() && followers.back().empty()) followers.pop_back();
        }
        return true;
    }
    std::string file;
    if (a.size() == 2 && (a[0] == 2 || a[0] == 1) && cmd.texts.size() == 1) {
        file = expand(cmd.texts.front());
    } else if (a.size() == 3 && (a[0] == 257 || a[0] == 258)) {
        auto* source = string_variable(a[2]);
        if (!source) return false;
        file = *source;
    } else return false;
    const int slot = value(a[1]);
    if (slot < 1 || slot > 6) return false;
    if (slot == 1) hero = file;
    else {
        if (file.empty()) {
            const auto index = size_t(slot - 2);
            follower_motion.erase(index);
            if (index < followers.size()) followers[index].clear();
            while (!followers.empty() && followers.back().empty()) followers.pop_back();
        } else {
            followers.resize(std::max(followers.size(), size_t(slot-1)));
            followers[slot-2] = file;
        }
    }
    return true;
}

std::optional<std::string_view> GameData::row_name(const Table& table, size_t row) const {
    const Table* cur = &table;
    for (int hops = 0; hops < 16; ++hops) {
        if (size_t(cur->linked_table) < user.size()) {
            cur = &user[cur->linked_table];
            break;
        }
        if (size_t(cur->linked_state) >= state.size()) break;
        cur = &state[cur->linked_state];
    }
    const bool has_text = row < cur->strings.size() && !cur->strings[row].empty();
    if (cur->row_mode == 1 && has_text) return cur->strings[row][0];
    if (row < cur->row_names.size()) return cur->row_names[row];
    if (has_text) return cur->strings[row][0];
    return {};
}

bool World::database(const Command& cmd) {
    const auto& a = cmd.args;
    // Table, row and field selectors can independently use names. The low
    // bits specify a literal string even when only the table has a name.
    const bool literal = a.size() == 4 && (a[3] & ~0x70010) == 2 && !cmd.texts.empty();
    if (!literal && (a.size() != 5 || (a[3] & ~0x713f3))) return false;
    // Bit 0 selects an indirect processing variable: the selected variable
    // holds the address to read from or write to.
    const int value_address = a.size() >= 5
        ? ((a[3] & 1) ? value(a[4]) : a[4]) : -1;
    const int family = a[3] & 0x300;
    if (family == 0x300) return false;
    const bool fixed = family != 0, read = (a[3] & 0x1000) != 0;
    auto& tables = family == 0x100 ? db.system : fixed ? db.user : db.state;
    Table* t = nullptr;
    if ((a[3] & 0x10000) && cmd.texts.size() > 1 && !cmd.texts[1].empty()) {
        for (auto& candidate : tables)
            if (candidate.name == cmd.texts[1]) { t = &candidate; break; }
    } else {
        const int table = value(a[0]);
        if (table >= 0 && size_t(table) < tables.size()) t = &tables[table];
    }
    if (!t || (fixed && !read)) return false;
    auto resolve = [&](size_t i, const auto& names) {
        if (!(a[3] & (0x10000 << i)) || cmd.texts.size() <= i+1 || cmd.texts[i+1].empty())
            return value(a[i]);
        auto found = std::find(names.begin(), names.end(), cmd.texts[i+1]);
        return found == names.end() ? -3 : int(found - names.begin());
    };
    auto resolve_row = [&]() {
        if (!(a[3] & 0x20000) || cmd.texts.size() <= 2 || cmd.texts[2].empty())
            return value(a[1]);
        const auto& needle = cmd.texts[2];
        const Table* linked = t;
        for (int hops = 0; hops < 16; ++hops) {
            if (size_t(linked->linked_table) < db.user.size()) {
                linked = &db.user[linked->linked_table];
                break;
            }
            if (size_t(linked->linked_state) >= db.state.size()) break;
            linked = &db.state[linked->linked_state];
        }
        const size_t n = std::max({t->numbers.size(), t->row_names.size(), linked->row_names.size()});
        for (size_t r = 0; r < n; ++r) {
            if (r < t->row_names.size() && t->row_names[r] == needle) return int(r);
            if (auto name = db.row_name(*t, r); name && *name == needle) return int(r);
            if (r < linked->row_names.size() && linked->row_names[r] == needle) return int(r);
        }
        return -3;
    };
    const auto op = (a[3] >> 4) & 7;
    const int row = resolve_row(), col = resolve(2, t->field_names);
    // Count operands are literal selectors. An unresolved name or a
    // variable that happens to contain -1 must not become a count query.
    if (read && ((a[1] == -1 && !(a[3] & 0x20000)) ||
                 (a[2] == -1 && !(a[3] & 0x40000)))) {
        const auto length = a[1] == -1 ? t->numbers.size() : t->fields.size();
        auto* dest = value_address == 0 ? nullptr : variable(value_address);
        return value_address == 0 || (dest && assign(*dest,int(length),op));
    }
    // col == -3 queries a row's display name (numeric row) or resolves a row name to its index.
    if (read && a[2] == -3 && !(a[3] & 0x40000)) {
        const bool by_name = (a[3] & 0x20000) && cmd.texts.size() > 2 && !cmd.texts[2].empty();
        if (by_name) {
            auto* dest = value_address == 0 ? nullptr : variable(value_address);
            return value_address == 0 || (dest && assign(*dest, row >= 0 ? row : -1, op));
        }
        auto* dest = value_address == 0 ? nullptr : string_variable(value_address);
        if (value_address == 0) return true;
        if (!dest || row < 0) return false;
        const auto name = db.row_name(*t,row);
        return assign_text(*dest, expand(std::string(name.value_or(""))), op);
    }
    // -2 resets a whole table or a single row, using project defaults by field,
    // not whatever values happened to be in the game when it was loaded.
    // Reset selectors take precedence over stale editor operator/value
    // fields. The Windows engine resets even when += was left selected.
    if (!read && (row == -2 || col == -2)) {
        if (t->fields.size() != t->defaults.size()) return false;
        // Legacy CDB scratch rows may be materialized by initializing a
        // not-yet-allocated valid index, just as by a later write.
        if (row != -2 && size_t(row) >= t->numbers.size()) {
            if (row < 0 || row > 9999 || config.version >= 319) return false;
            size_t numeric_count = 0, string_count = 0;
            for (auto field : t->fields) {
                if (field >= 1000 && field < 1100) numeric_count = std::max(numeric_count,size_t(field-1000+1));
                else if (field >= 2000 && field < 2100) string_count = std::max(string_count,size_t(field-2000+1));
                else return false;
            }
            Args defaults(numeric_count,0);
            for (size_t i=0; i<t->fields.size(); ++i)
                if (t->fields[i] < 2000) defaults[t->fields[i]-1000] = t->defaults[i];
            t->numbers.resize(size_t(row)+1,defaults);
            t->strings.resize(size_t(row)+1,std::vector<std::string>(string_count));
        }
        const size_t first = row == -2 ? 0 : size_t(row);
        const size_t end = row == -2 ? t->numbers.size() : first + 1;
        for (size_t r = first; r < end; ++r) {
            for (size_t i = 0; i < t->fields.size(); ++i) {
                const auto key = t->fields[i];
                if (key >= 2000) t->strings[r].at(key - 2000).clear();
                else t->numbers[r].at(key - 1000) = t->defaults[i];
            }
        }
        return true;
    }
    if (row < 0 || col < 0 || size_t(col) >= t->fields.size()) return false;
    const auto key = t->fields[col];
    if (size_t(row) >= t->numbers.size()) {
        // Unallocated mutable rows and numeric user DB reads use project
        // defaults. System table lookups and writes stay strict.
        if (read && !fixed && key >= 2000) {
            if (value_address <= 0) return true;
            auto* dest = string_variable(value_address);
            return dest && assign_text(*dest, {}, op);
        }
        if (read && family != 0x100 && key < 2000 && t->defaults.size() == t->fields.size()) {
            if (value_address <= 0) return true;
            auto* dest = variable(value_address);
            return dest && assign(*dest, t->defaults[col], op);
        }
        // Old projects use dynamically growing CDB scratch tables in menus.
        // Allocate only valid legacy rows on an actual write, with project
        // numeric defaults and empty string fields; fixed DBs stay read-only.
        if (read || fixed || config.version >= 319 || row > 9999 ||
            t->defaults.size() != t->fields.size()) return false;
        size_t numeric_count = 0, string_count = 0;
        for (auto field : t->fields) {
            if (field >= 1000 && field < 1100) numeric_count = std::max(numeric_count,size_t(field-1000+1));
            else if (field >= 2000 && field < 2100) string_count = std::max(string_count,size_t(field-2000+1));
            else return false;
        }
        Args defaults(numeric_count,0), numbers;
        std::vector<std::string> strings(string_count);
        for (size_t i=0; i<t->fields.size(); ++i)
            if (t->fields[i] < 2000) defaults[t->fields[i]-1000] = t->defaults[i];
        numbers = defaults;
        if (key >= 2000) {
            if (literal) {
                if (!assign_text(strings[key-2000],expand(cmd.texts.front()),op)) return false;
            } else {
                auto* str = string_variable(value_address);
                if (!str || !assign_text(strings[key-2000],*str,op)) return false;
            }
        } else if (literal || !assign(numbers[key-1000],value(value_address),op)) return false;
        t->numbers.resize(size_t(row)+1,defaults);
        t->strings.resize(size_t(row)+1,std::vector<std::string>(string_count));
        t->numbers[row] = std::move(numbers);
        t->strings[row] = std::move(strings);
        return true;
    }
    if (literal) {
        if (key < 2000 || size_t(key-2000) >= t->strings[row].size()) return false;
        return assign_text(t->strings[row][key-2000],expand(cmd.texts.front()),op);
    }
    if (key >= 2000) {
        if (value_address <= 0) return read;
        auto* str = string_variable(value_address);
        if (!str || size_t(key-2000) >= t->strings[row].size()) return false;
        auto& field = t->strings[row][key-2000];
        return read ? assign_text(*str,field,op) : assign_text(field,*str,op);
    }
    auto* cell = t->numeric_cell(row,col);
    if (!cell) return false;
    if (read) {
        if (value_address <= 0) return true;
        auto* dest = variable(value_address);
        return dest && assign(*dest, *cell, op);
    }
    return assign(*cell, value(value_address), op);
}

bool World::csv_io(const Command& cmd) {
    const auto& a = cmd.args;
    if (a.size() < 4 || a.size() > 5 || cmd.texts.empty()) return false;
    const int family = a[3] & 0x300;
    if (family == 0x300) return false;
    if (a[3] & 0x1000) return false; // CSV export not supported in read-only asset mode
    auto& tables = family == 0x100 ? db.system : family == 0x200 ? db.user : db.state;
    const int table_idx = value(a[0]);
    if (table_idx < 0 || size_t(table_idx) >= tables.size()) return false;
    auto& t = tables[table_idx];
    std::string rel = expand(cmd.texts[0]);
    std::replace(rel.begin(), rel.end(), '\\', '/');
    if (rel.starts_with("Data/") || rel.starts_with("data/")) rel.erase(0, 5);
    fs::path csv_path;
    try { csv_path = asset(data, rel, ".csv"); }
    catch (const std::exception&) {
        if (a.size() >= 5) {
            if (auto* dst = variable(a[4])) *dst = -1;
        }
        return true;
    }
    std::ifstream in(csv_path, std::ios::binary);
    if (!in) return false;
    std::string raw((std::istreambuf_iterator<char>(in)), std::istreambuf_iterator<char>());
    if (raw.size() >= 3 && uint8_t(raw[0]) == 0xef && uint8_t(raw[1]) == 0xbb && uint8_t(raw[2]) == 0xbf)
        raw.erase(0, 3);
    std::vector<std::vector<std::string>> rows;
    std::vector<std::string> cur_row;
    std::string cell;
    bool in_quotes = false;
    for (size_t i = 0; i < raw.size(); ++i) {
        const char ch = raw[i];
        if (in_quotes) {
            if (ch == '"') {
                if (i + 1 < raw.size() && raw[i + 1] == '"') { cell.push_back('"'); ++i; }
                else in_quotes = false;
            } else if (ch != '\r') {
                cell.push_back(ch);
            }
        } else if (ch == '"' && cell.empty()) {
            in_quotes = true;
        } else if (ch == ',') {
            cur_row.push_back(std::move(cell));
            cell.clear();
        } else if (ch == '\r') {
            continue;
        } else if (ch == '\n') {
            cur_row.push_back(std::move(cell));
            cell.clear();
            rows.push_back(std::move(cur_row));
            cur_row.clear();
        } else {
            cell.push_back(ch);
        }
    }
    if (!cell.empty() || !cur_row.empty()) {
        cur_row.push_back(std::move(cell));
        rows.push_back(std::move(cur_row));
    }
    if (rows.empty()) return true;
    const size_t data_rows = rows.size() > 1 ? rows.size() - 1 : 0;
    const size_t num_cols = size_t(std::count_if(t.fields.begin(), t.fields.end(), [](int k) { return k < 2000; }));
    const size_t str_cols = t.fields.size() - num_cols;
    if (t.numbers.size() < data_rows) t.numbers.resize(data_rows, Args(num_cols, 0));
    if (t.strings.size() < data_rows) t.strings.resize(data_rows, std::vector<std::string>(str_cols));
    for (size_t r = 0; r < data_rows; ++r) {
        const auto& csv_row = rows[r + 1]; // skip CSV header row
        const size_t cols = std::min(csv_row.size(), t.fields.size());
        for (size_t c = 0; c < cols; ++c) {
            const int key = t.fields[c];
            if (key >= 2000) {
                const size_t slot = size_t(key - 2000);
                if (slot < t.strings[r].size()) t.strings[r][slot] = csv_row[c];
            } else if (key >= 1000) {
                const size_t slot = size_t(key - 1000);
                if (slot < t.numbers[r].size()) {
                    try { t.numbers[r][slot] = csv_row[c].empty() ? 0 : std::stoi(csv_row[c]); }
                    catch (const std::exception&) { t.numbers[r][slot] = 0; }
                }
            }
        }
    }
    if (a.size() >= 5) {
        if (auto* dst = variable(a[4])) *dst = 1;
    }
    return true;
}

bool World::center_text(std::string& text) {
    std::erase(text, '\r');
    if (text.ends_with('\n')) text.pop_back();
    bool centered = false;
    size_t line = 0;
    while (line <= text.size()) {
        size_t scan = line;
        for (;;) {
            if (text.compare(scan, 3, "<C>") == 0) {
                text.erase(scan, 3);
                centered = true;
                break;
            }
            if (text.compare(scan, 6, "\\font[") == 0 && scan + 8 <= text.size() &&
                text[scan + 6] >= '0' && text[scan + 6] <= '3' && text[scan + 7] == ']') {
                scan += 8;
                continue;
            }
            break;
        }
        const auto nl = text.find('\n', line);
        if (nl == std::string::npos) break;
        line = nl + 1;
    }
    return centered;
}

void World::show_message(std::string text) {
    std::erase(text, '\r');
    const auto end = text.find('\n');
    if (text.starts_with('@') && end != std::string::npos && end > 1) {
        int face;
        auto last = text.data()+end;
        const auto parsed = std::from_chars(text.data()+1, last, face);
        if (parsed.ec == std::errc{} && parsed.ptr == last && face >= 0) {
            sys[0] = face;
            text.erase(0,end+1);
        }
    }
    message = expand(std::move(text));
    // Strip WOLF RPG message-only timing/display control codes (\!, \., \|, \>, \<, \^, \E, \sp[N], \w[N]).
    static const std::regex msg_controls(R"(\\(?:(?:sp|w)\[[^\]]*\]|[.!|><^E]))");
    message = std::regex_replace(message, msg_controls, "");
    message_centered = center_text(message);
    // Later parallel writes affect the next message, never an open one.
    message_origin = {sys.at(1),sys.at(2)};
    message_size = std::clamp(value(9000008),0,256);
}

std::string World::expand(std::string text) {
    return plain_text(expand_variables(std::move(text)));
}

std::string World::expand_variables(std::string text) {
    if (text.find('\\') == std::string::npos) return text;
    // Inner references resolve first; repeat up to a small bounded number of
    // passes so nested references stored inside DB cells or string variables
    // (e.g. \s[1] -> \udb[32:7:0] -> speaker name) also expand safely.
    struct Reference { size_t begin; std::string_view name; };
    auto resolve = [&](std::string_view name, std::string_view args) -> std::optional<std::string> {
        std::array<size_t,3> indices{};
        size_t count = 0;
        for (;;) {
            if (count == indices.size() || args.empty()) return {};
            const auto end = args.data() + args.size();
            const auto [p,ec] = std::from_chars(args.data(),end,indices[count++]);
            if (ec != std::errc{}) return {};
            if (p == end) break;
            if (*p != ':') return {};
            args.remove_prefix(p-args.data()+1);
        }
        const auto [first,row,field] = indices;
        if (name == "udb" || name == "cdb" || name == "sdb") {
            auto& tables = name == "udb" ? db.user : name == "sdb" ? db.system : db.state;
            if (first >= tables.size()) return {};
            auto& t = tables[first];
            if (count == 1) return t.name;
            if (count == 2) {
                if (auto label = db.row_name(t,row)) return std::string(*label);
                return {};
            }
            if (auto* cell = t.numeric_cell(row,field)) return std::to_string(*cell);
            if (field >= t.fields.size() || row >= t.strings.size()) return {};
            const auto key = t.fields[field];
            if (key >= 2000 && size_t(key-2000) < t.strings[row].size())
                return t.strings[row][key-2000];
            return {};
        }
        if (count != 1) return {};
        if (name == "sys" && first < 1000) return std::to_string(value(9000000+int(first)));
        int base;
        if (name == "sysS" && first < 1000) base = 9900000;
        else if (name == "s" && first < 100000) base = 3000000;
        else if (name == "v" && first < 100000) base = 2000000;
        else if (name.size()==2 && name[0]=='v' && name[1]>='1' && name[1]<='9' && first<100000)
            base=2000000+100000*(name[1]-'0');
        else if (name == "self" && first < 10) base = 1100000;
        else if (name == "cself" && first < 100) base = 1600000;
        else return {};
        if (auto* s = string_variable(base+int(first))) return *s;
        if (auto* n = variable(base+int(first))) return std::to_string(*n);
        return {};
    };
    for (int pass = 0; pass < 4; ++pass) {
        if (text.find('\\') == std::string::npos) break;
        std::vector<Reference> stack;
        std::string output;
        bool changed = false;
        for (size_t i = 0; i < text.size(); ++i) {
            if (text[i] == '[') {
                size_t start = i;
                while (start && ((text[start-1] >= 'a' && text[start-1] <= 'z') ||
                    text[start-1] == 'S' || (text[start-1]>='0' && text[start-1]<='9')))
                    --start;
                const auto name = start && text[start-1] == '\\'
                    ? std::string_view(text).substr(start,i-start) : std::string_view{};
                if (stack.size() >= 100) throw std::invalid_argument("Variable nesting limit exceeded");
                stack.push_back({output.size(),name});
            } else if (text[i] == ']' && !stack.empty()) {
                const auto [begin,name] = stack.back();
                stack.pop_back();
                if (!name.empty()) {
                    if (auto replacement = resolve(name,std::string_view(output).substr(begin+1))) {
                        output.resize(begin-name.size()-1);
                        if (output.size()+replacement->size()+text.size()-i-1 > 65536)
                            throw std::invalid_argument("String expansion limit exceeded");
                        output += *replacement;
                        changed = true;
                        continue;
                    }
                }
            }
            output += text[i];
        }
        if (!changed || output == text) return output;
        text = std::move(output);
    }
    return text;
}
} // namespace wolf
