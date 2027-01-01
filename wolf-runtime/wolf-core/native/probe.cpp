#include "world.hpp"
#include <sstream>
#include "desktop_data.hpp"
#include <nlohmann/json.hpp>
#include <algorithm>
#include <iostream>

using nlohmann::json;
namespace fs = std::filesystem;

namespace wolf {
NLOHMANN_DEFINE_TYPE_NON_INTRUSIVE(Step, code, args)
NLOHMANN_DEFINE_TYPE_NON_INTRUSIVE(Route, settings, steps)
NLOHMANN_DEFINE_TYPE_NON_INTRUSIVE(Command, opcode, indent, args, texts, route)
NLOHMANN_DEFINE_TYPE_NON_INTRUSIVE(Page, graphic, trigger, route, commands)
NLOHMANN_DEFINE_TYPE_NON_INTRUSIVE(Event, id, name, x, y, pages)

json inspect_map(const fs::path& path, bool full) {
    auto map = read_map(path, full);
    json result = {{"width", map.width}, {"height", map.height},
                   {"events", map.event_count}, {"layers", map.layers}};
    if (full) {
        size_t pages = 0, commands = 0;
        for (const auto& e : map.events) {
            pages += e.pages.size();
            for (const auto& p : e.pages) commands += p.commands.size();
        }
        result["page_count"] = pages;
        result["command_count"] = commands;
        result["event_data"] = map.events;
    }
    return result;
}

json inspect_runtime(const fs::path& data) {
    GameData db(data);
    json opcodes = json::object();
    size_t count = 0;
    for (const auto& event : db.common) {
        for (const auto& cmd : event.program) {
            auto code = std::to_string(cmd.opcode);
            opcodes[code] = opcodes.value(code, 0) + 1;
            ++count;
        }
    }
    return {{"user_tables", db.user.size()}, {"state_tables", db.state.size()},
            {"system_tables", db.system.size()},
            {"common_events", db.common.size()}, {"common_commands", count},
            {"opcodes", opcodes}};
}

json inspect_startup(const fs::path& data) {
    const auto title = read_title(data);
    auto report = inspect_runtime(data);
    report["map"] = title.startup.map;
    report["position"] = {title.startup.x, title.startup.y};
    report["resolution"] = {title.startup.width, title.startup.height};
    report["menu_frame"] = title.menu_frame;
    report["selection"] = title.selection;
    report["choice_position"] = {title.menu_x,title.menu_y};
    auto art = [](const WindowImage& entry) {
        return json{{"file",entry.file},{"frames",entry.frames}};
    };
    report["window_art"] = {{"pause",art(title.window_art.pause)},{"frame",art(title.window_art.frame)},
                            {"cursor",art(title.window_art.cursor)}};
    report["deferred"] = title.deferred;
    report["parallel_issues"] = json::array();
    for (const auto& issue : title.parallel_issues)
        report["parallel_issues"].push_back({{"common",issue.common_id},{"pc",issue.pc},
                                             {"opcode",issue.opcode},{"args",issue.args}});
    report["fog"] = title.fog.file;
    for (const auto& sound : title.sounds)
        report["audio"].push_back({{"file",sound.file},{"frame",sound.frame},
                                    {"channel",int(sound.channel)},{"volume",sound.volume},
                                    {"pitch",sound.pitch}});
    for (const auto& choice : title.choices)
        report["choices"].push_back({{"text",choice.label},{"rgb",choice.color}});
    return report;
}

json inspect_choice(const fs::path& data, const std::string& request) {
    const auto title = read_title(data);
    std::istringstream input(request);
    size_t index;
    if (!(input >> index)) throw std::runtime_error("Missing choice index");
    auto vm = World::choose_title(title, index);
    json out = {{"frames",json::array()}, {"sounds",json::array()}};
    int elapsed = 0;
    for (;;) {
        int key = 0;
        if (!input.eof() && input.peek() == ':') {
            input.get();
            if (!(input >> key) || key < 1 || key > 12 || key == 5)
                throw std::runtime_error("Invalid WOLF key code");
        }
        vm.advance_title(elapsed, key);
        json ids = json::array(), alpha = json::array();
        for (auto& p : vm.layers()) {
            ids.push_back(p.id);
            alpha.push_back(p.alpha(vm.title_frame()));
            if (!p.file.empty() && p.file.front() != '<') picture_asset(data, p.file);
        }
        for (const auto& cue : vm.sounds) {
            if (!cue.file.empty()) audio_asset(data, cue.file);
            out["sounds"].push_back({cue.frame-title.menu_frame,int(cue.channel),cue.file.empty(),cue.fade});
        }
        vm.sounds.clear();
        const auto half = vm.player_half();
        out["frames"].push_back({{"frame",vm.title_frame()-title.menu_frame},{"ids",ids},
                                  {"player_half",{half.x,half.y}},{"direction",int(vm.facing)},
                                  {"centered",vm.message_centered},{"face",vm.face_id()},
                                  {"tone",vm.effects.screen_tone()},{"map",vm.place.map_id},
                                  {"has_hero",!vm.hero.empty()},{"player_opacity",vm.player_opacity()},{"talking",vm.talking()},
                                  {"party_hidden",vm.party_hidden},{"saved",vm.games_saved},{"loaded",vm.games_loaded},
                                  {"jump",vm.jump_height()},{"moving",vm.player_moving()},
                                  {"message",!vm.message.empty()},
                                  {"alpha",alpha},{"key_wait",vm.awaiting_key()},
                                  {"waiting",vm.waiting()},{"event",vm.current_event()}});
        if (!vm.message.empty()) {
            out["frames"].back()["text_origin"] = {vm.message_origin.x, vm.message_origin.y, vm.message_size};
            const auto offset = vm.pause_offset();
            out["frames"].back()["pause_offset"] = {offset.x,offset.y};
        }
        if (!vm.options.empty()) {
            const auto point = vm.choice_origin();
            out["frames"].back()["choice_position"] = {point.x,point.y};
            out["frames"].back()["choice_size"] = vm.choice_size();
        }
        for (const auto& layer : vm.layers()) {
            if (layer.window_width)
                out["frames"].back()["windows"][std::to_string(layer.id)] =
                    {layer.x,layer.y,layer.window_width,layer.window_height};
        }
        for (const auto& e : vm.place.map.events) {
            if (!vm.routed(e.id)) continue;
            const auto* page = vm.active_page(e);
            if (!page) continue;
            const auto pose = vm.event_pose(e,*page);
            out["frames"].back()["actors"][std::to_string(e.id)] = {
                {"direction",pose.direction},{"half",{pose.half.x,pose.half.y}},
                {"pixels",{pose.pixels.x,pose.pixels.y}},{"opacity",pose.opacity}};
        }
        if (vm.unsupported || !vm.talking() || input.eof()) break;
        int next;
        if (input.get() != ',' || !(input >> next) || next <= elapsed || next > 36000 ||
            out["frames"].size() >= 128) throw std::runtime_error("Invalid choice frame");
        elapsed = next;
    }
    out["unsupported"] = vm.unsupported;
    out["quit"] = vm.quit_requested;
    out["return_title"] = vm.title_requested;
    out["parallel_issues"] = json::array();
    for (const auto& issue : vm.parallel_issues)
        out["parallel_issues"].push_back({{"common",issue.common_id},{"pc",issue.pc},
                                           {"opcode",issue.opcode},{"args",issue.args}});
    if (const auto issue = vm.issue()) {
        out["issue"] = {{"owner",issue->common_id},{"pc",issue->pc},{"args",issue->args}};
    }
    if (vm.on_map()) {
        const auto& dest = vm.place;
        out["destination"] = {{"id",dest.map_id},{"x",vm.player.x},{"y",vm.player.y},
            {"size",{dest.map.width,dest.map.height}},{"tileset",dest.map.tileset},
            {"events",dest.map.events.size()},{"slots",vm.set.slots},{"tile_size",vm.config.tile_size}};
        for (const auto tile : dest.map.tiles) vm.set.properties(tile);
        out["destination"]["tiles_checked"] = dest.map.tiles.size();
    }
    return out;
}

json inspect_title(const fs::path& data) {
    const auto title = read_title(data);
    json result = {{"image", utf8(title.image.filename())}, {"choices", json::array()}};
    for (const auto& choice : title.choices) {
        auto b = preview_branch(data, choice);
        json item = {{"label", choice.label}, {"messages", b.messages},
                     {"common_call", b.common_call}, {"quit", b.quit}};
        if (b.target) {
            const auto& t = *b.target;
            item["target"] = {{"name", t.name}, {"x", t.x}, {"y", t.y},
                              {"tiles", t.map.tiles}, {"events", t.map.events}};
        }
        result["choices"].push_back(std::move(item));
    }
    return result;
}

json inspect_archive(const fs::path& path) {
    const auto archive = wolf::WolfArchive::open(path);
    json sample = json::array();
    std::size_t files = 0, directories = 0;
    for (const auto& entry : archive.entries()) {
        if (entry.directory) {
            ++directories;
            continue;
        }
        ++files;
        if (sample.size() < 24)
            sample.push_back({{"path", entry.path}, {"bytes", entry.size},
                              {"stored_bytes", entry.stored_size}});
    }
    json result = {{"bytes", fs::file_size(path)}, {"status", "ok"},
                   {"mode", archive.mode()}, {"archive_version", archive.archive_version()},
                   {"files", files}, {"directories", directories}, {"sample", sample}};
    const auto game_file = std::find_if(archive.entries().begin(), archive.entries().end(),
                                       [](const auto& entry) { return entry.path == "BasicData/Game.dat"; });
    if (game_file != archive.entries().end()) {
        const auto decoded = archive.read(game_file->path);
        result["read_probe"] = {{"path", game_file->path},
                                {"decoded_bytes", decoded.size()},
                                {"matches_header", decoded.size() == game_file->size}};
    }
    const auto compressed_file = std::find_if(
        archive.entries().begin(), archive.entries().end(),
        [](const auto& entry) { return !entry.directory && entry.stored_size < entry.size; });
    if (compressed_file != archive.entries().end()) {
        const auto decoded = archive.read(compressed_file->path);
        result["compressed_probe"] = {{"path", compressed_file->path},
                                      {"decoded_bytes", decoded.size()},
                                      {"matches_header", decoded.size() == compressed_file->size}};
    }
    return result;
}
} // namespace wolf

#ifdef _WIN32
int wmain(int argc, wchar_t** argv)
#else
int main(int argc, char** argv)
#endif
try {
    auto option = argc == 3 ? wolf::utf8(argv[2]) : "";
    if (option.starts_with("--choice=")) {
        wolf::DesktopData assets(argv[1]);
        std::cout << wolf::inspect_choice(assets.path(), option.substr(9)).dump() << '\n';
        return 0;
    }
    if (argc < 2 || argc > 3 || (argc == 3 && option != "--events" && option != "--title" &&
                                 option != "--runtime" && option != "--startup" && option != "--archive"))
        throw std::runtime_error("Usage: wolf-probe GAME [--events|--title|--startup|--choice=INDEX[,FRAME[:KEY]...]|--runtime|--archive]");
    const fs::path game(argv[1]);
    const auto archive_path = fs::is_regular_file(game) ? game : game / "Data.wolf";
    if (option == "--archive") {
        std::cout << wolf::inspect_archive(archive_path).dump() << '\n';
        return 0;
    }
    const auto data = game / "Data";
    if (option == "--title" || option == "--runtime" || option == "--startup") {
        wolf::DesktopData assets(game);
        auto report = option == "--title" ? wolf::inspect_title(assets.path()) :
                      option == "--startup" ? wolf::inspect_startup(assets.path()) :
                                              wolf::inspect_runtime(assets.path());
        std::cout << report.dump() << '\n';
        return 0;
    }
    json result = json::object();
    if (fs::is_regular_file(archive_path)) {
        try {
            result["archive"] = wolf::inspect_archive(archive_path);
        } catch (const std::exception&) {
            // Keep the lightweight directory probe useful for unknown archive variants.
            result["archive"] = {{"bytes", fs::file_size(archive_path)}, {"status", "unparsed"}};
        }
    }
    int status = 0;
    if (fs::is_regular_file(data / "BasicData/Game.dat") && fs::is_directory(data / "MapData")) {
        auto& maps = result["maps"] = json::object();
        for (const auto& entry : fs::directory_iterator(data / "MapData")) {
            const auto& path = entry.path();
            auto ext = wolf::utf8(path.extension());
            std::transform(ext.begin(), ext.end(), ext.begin(), [](unsigned char c) {
                return static_cast<char>(std::tolower(c));
            });
            if (!entry.is_regular_file() || ext != ".mps") continue;
            auto name = wolf::utf8(path.filename());
            try {
                maps[name] = wolf::inspect_map(path, option == "--events");
            } catch (const std::exception& ex) {
                maps[name] = {{"error", ex.what()}};
                status = 1;
            }
        }
    }
    if (result.empty()) throw std::runtime_error("No Data.wolf or supported Data directory");
    std::cout << result.dump() << '\n';
    return status;
} catch (const std::exception& ex) {
    std::cerr << ex.what() << '\n';
    return 2;
}
