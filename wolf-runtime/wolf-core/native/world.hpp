// Modified by Yuri VNSVault (2026-12-31): per-frame wheel and pointer state. Upstream Apache-2.0 license retained.
#pragma once
#include "wolf.hpp"
#include <map>
#include <deque>
#include <unordered_map>

namespace wolf {
enum class Facing : int { down = 2, left = 4, right = 6, up = 8 };

struct Point {
    int x, y;
    bool operator==(const Point&) const = default;
};

struct TextPicture {
    std::string text;
    Point position;
};

struct Effects {
    struct Animation {
        uint64_t start = 0, length = 0;
        float progress(uint64_t now) const;
    };
    Animation zoom, shake, flash, vibration, tone_change;
    int shake_power = 1, shake_speed = 1;
    bool shake_horizontal = false;
    Animation screen_pulse;
    std::array<int,3> pulse_color{};
    std::array<int,4> screen_flash() const;
    std::array<int,3> tone_from{100,100,100}, tone_to{100,100,100};
    std::array<int,3> screen_tone() const;
    float from = 1, to = 1;
    Point center{160, 120}, displacement{};
    static constexpr int64_t player = -2;
    int64_t flashing = 0, vibrating = 0;
    std::array<int, 3> tint{};
    int interval = 1;
    uint64_t now = 0;
    float scale() const;
    Point offset() const;
    Point offset(int64_t actor) const;
    bool animated() const;
};

struct World {
    fs::path data;
    fs::path save_dir;
    std::unordered_map<std::string, std::string> virtual_files;
    unsigned games_saved = 0, games_loaded = 0;
    Destination place;
    TileSet set;
    GameData db;
    Startup config{};
    std::string hero;
    std::vector<std::string> followers;
    const auto& follower_trail() const { return trail; }
    void gather_followers() { trail.clear(); follower_motion.clear(); }
    Point player;
    Facing facing = Facing::down;
    std::string speaker;
    std::string message;
    Point message_origin{-1,-1};
    int message_size = 0;
    bool message_centered = false;
    Point choice_origin() const { return menu_origin; }
    Point pause_offset() const { return {sys.at(5),sys.at(6)}; }
    int choice_size() const { return menu_size; }
    bool choice_window() const { return menu_window; }
    int face_id() const { return sys.contains(0) ? sys.at(0) : 0; }
    std::vector<Choice> options;
    std::optional<Choice> cancel_option;
    int cancel_mode = 1;
    size_t selection = 0;
    void cancel_choice();
    bool quit_requested = false;
    bool title_requested = false;
    bool stopped() const { return quit_requested || title_requested; }
    bool freeze_nonpictures() const { return scene_frozen; }
    Title restart_title() &&;
    uint32_t unsupported = 0;
    // Numeric execution checkpoint only; no operands or dialogue retained.
    struct CommandLocation { uint32_t owner=0, opcode=0; size_t pc=0; };
    CommandLocation last_command{};
    std::vector<Sound> sounds;
    std::map<int, TextPicture> pictures;
    Effects effects;

    World(fs::path root, Destination destination);
    void enable_sample_quest();
    const Event* event_at(Point p) const;
    const Page* active_page(const Event& e) const;
    std::string inventory() const;
    bool can_move(Point from, Facing dir) const;
    bool can_stand(Point p, bool include_events = true) const;
    bool step(Facing dir);
    bool step_diagonal(Facing horizontal, Facing vertical);
    int step_frames() const;
    bool player_moving() const;
    struct ActorPose {
        Point half, pixels;
        int direction, pattern, opacity;
        bool above;
        const std::string& graphic;
        int chip = -1;
        bool airborne = false;
    };
    std::optional<ActorPose> visible_event(const Event& event) const;
    std::optional<ActorPose> routed_follower(size_t index) const;
    ActorPose event_pose(const Event& event, const Page* page) const;
    ActorPose event_pose(const Event& event, const Page& page) const { return event_pose(event,&page); }
    bool routed(uint32_t id) const { return event_motion.contains(id); }
    bool erased(uint32_t id) const { return erased_events.contains(id); }
    Point player_half() const { return {2*player.x + motion.remainder.x, 2*player.y + motion.remainder.y}; }
    int player_pattern(int fallback) const;
    int player_opacity() const { return motion.opacity; }
    bool can_walk() const { return !stopped() && (!talking() || movement_allowed) && !automatic_map_pending; }
    Point player_pixels() const;
    int jump_height() const;
    bool above_tiles = false;
    bool party_hidden = false;
    void arrive(Point from);
    void arrive_half(Point from_half);
    void interact();
    void dismiss();
    void update(uint64_t milliseconds);
    bool waiting() const { return wake != 0 || awaiting_key() || awaiting_text(); }
    bool awaiting_key() const { return key_wait.has_value(); }
    bool awaiting_text() const { return text_input.has_value(); }
    int text_input_max() const { return text_input ? text_input->max_length : 0; }
    bool submit_text(std::string text);
    bool accepts_auto_confirm() const {
        return !unsupported && options.empty() &&
               (!message.empty() || (key_wait && key_control[10] < 2 &&
                                    ((key_wait->mask == 0x90 || key_wait->mask == 0xb0) ||
                                     (key_wait->raw_key == 144 && key_wait_accepts(10)))));
    }
    bool key_wait_accepts(int key) const;
    void press(int key); // WOLF basic or raw keyboard code (100..299)
    void set_keyboard_key(int code, bool down); // host raw keyboard state, WOLF code 100..299
    void feed_key(int key); // pulse a key for parallel 123 polling on the next frame
    // Logical game pixels. Button bits are left=1, right=2, middle=4.
    void set_pointer(int x, int y, int buttons);
    void clear_pointer();
    bool pending_pointer_input() const { return !pointer_transitions.empty(); }
    void scroll_pointer(int delta); // Accumulate physical wheel steps until next logical frame.
    bool uses_pointer() const { return pointer_query_frame >= title_frame() - 1; }
    void set_held_keys(uint16_t mask); // bitmask of simultaneously held WOLF keys (1 << key)
    bool talking() const { return !frames.empty(); }
    bool shopping() const { return shop_result >= 0; }
    int global_number(int index) const;
    int money() const {
        if (db.state.size() <= 6 || db.state[6].numbers.empty() || db.state[6].numbers[0].empty()) return 0;
        return db.state[6].numbers[0][0];
    }
    bool on_map() const { return !title_scene && place.map.width != 0; }
    bool live_title() const { return parallel_title; }
    bool continuous() const { return choice_frame >= 0; }
    Point camera_origin(Point player_pixels, int width, int height) const;
    Point camera_origin() const;
    uint32_t current_event() const { return event_id; }
    void attach_clock(uint64_t now) { host_epoch = now; epoch_frame = title_frame(); }
    // Evaluate the startup page without loading map textures or assuming a party schema.
    static Title title_event(const Event& event, const std::vector<Table>& system,
                             std::vector<Common> common = {}, std::vector<Event> siblings = {});
    static void update_menu(const Title& title, std::unique_ptr<World>& menu,
                            size_t index, int elapsed);
    static World choose_title(const Title& title, size_t index, int menu_elapsed = 0,
                              std::unique_ptr<World> menu = {});
    void advance_title(int elapsed, int key = 0);
    int title_frame() const { return int(clock / 1000); }
    const auto& layers() const { return startup_pictures; }
    bool fog_enabled() const { return sys.at(61) >= 0; }
    bool is_holding_black() const { return holding_black; }
    std::array<int,3> title_tone() const {
        return holding_black ? std::array<int,3>{} : effects.screen_tone();
    }
    std::vector<ScriptIssue> parallel_issues;
    std::optional<ScriptIssue> issue() const;
    friend Title read_title(const fs::path& data, const fs::path& saves);
private:
    World() : place{}, player{} {}
    Title load_title();
    void begin_choices();
    void format_choice(Choice& choice);
    Point menu_origin{-1,-1};
    int menu_size = 0;
    bool menu_window = true;
    // The title map is queryable before the first playable transfer.
    bool scene_frozen = false;
    bool title_scene = false;
    bool parallel_title = false;
    std::map<int, int> sys{{1,-1},{2,-1},{3,-1},{4,-1},{5,-1},{6,-1},{14,1},{20,-1},{31,60},{61,-1},{65,255},
                           {95,100},{96,100},{97,100},{98,100}};
    struct Call {
        uint32_t id = 0;
        int result = -1, destination = -1;
    };
    std::map<uint32_t, std::array<int, 100>> common_values;
    std::map<uint32_t, std::array<std::string, 5>> common_strings;
    struct Frame {
        std::vector<Command> program;
        size_t pc;
        int indent;
        std::optional<Call> call{};
        int repeats = 0; // 0 = ordinary block, -1 = unbounded loop
        std::string origin_map{}; // event's self-variable scope across transfers
        std::optional<uint32_t> caller_event{};
        bool call_boundary() const { return call || caller_event; }
    };
    struct KeyWait { int destination, mask, raw_key = 0; };
    struct TextInput { int destination, max_length; };
    std::optional<KeyWait> key_wait;
    std::optional<TextInput> text_input;
    uint32_t rng_state = 12345;
    int random_inclusive(int a, int b);
    int input_key = 0;
    int queued_key = 0;
    uint16_t held_keys = 0;
    std::array<bool, 200> keyboard_held{};
    int pointer_query_frame = -2;
    int pointer_frame = -1;
    struct PointerTransition { int x, y, buttons; };
    std::deque<PointerTransition> pointer_transitions;
    int incoming_x = -1, incoming_y = -1, incoming_buttons = 0;
    int pointer_buttons = 0, pressed_buttons = 0;
    int pointer_previous_x = -1, pointer_previous_y = -1;
    int pointer_delta_x = 0, pointer_delta_y = 0;
    int pending_wheel = 0, pointer_wheel = 0;
    bool pointer_over(const TitlePicture& picture) const;
    uint8_t auto_basic_next = 0;
    bool in_parallel = false;
    bool foreground_busy = false;
    std::optional<uint32_t> reserved_common;
    std::vector<uint32_t> reserved_events;
    std::array<uint8_t,13> key_control{}; // 0 normal, 1 scripted input only, 2 disabled
    bool control_keys(const Command& cmd);
    bool read_key(const Command& cmd);
    bool poll_pointer_key_wait(unsigned& budget);
    bool auto_input(const Command& cmd);
    bool reserve_event(const Command& cmd);
    bool common_condition_met(const Common& event);
    std::map<int, std::string> system_strings;
    struct Parallel {
        size_t page = 0;
        uint32_t current_event = 0;
        std::vector<Frame> stack;
        uint64_t wake = 0;
        std::optional<KeyWait> key_wait;
        bool failed = false;
    };
    struct SaveSlot {
        std::map<int, int> numbers;
        std::map<int, std::string> texts;
        std::vector<uint8_t> state;
    };
    std::map<std::string, SaveSlot> slots;
    std::map<uint32_t, Parallel> parallel;
    std::map<uint32_t, Parallel> map_tasks;
    struct ErasedEvent {
        Effects::Animation fade;
        Point half{}, pixels{};
        int direction = 2, pattern = 0, opacity = 0, chip = -1;
        bool above = false;
        std::string graphic;
        bool airborne = false;
    };
    std::map<uint32_t,ErasedEvent> erased_events;
    bool legacy_page_switch_erase() const {
        return config.legacy_page_switch_erase || (config.version > 0 && config.version < 323);
    }
    std::optional<uint64_t> legacy_page_tick;
    std::vector<size_t> legacy_page_indices; // by map event order, not sparse ID
    void capture_legacy_pages();
    bool erase_event(const Command& cmd);
    void run_parallel(Parallel& task, uint32_t owner, std::vector<ScriptIssue>& issues,
                      unsigned& budget);
    bool save_variable(const Command& cmd);
    bool read_save_db_cell(const SaveSlot& slot, int address, int* num_out, std::string* str_out) const;
    std::string save_key(int address);
    bool fetch_slot(const std::string& key);
    bool store_slot(const std::string& key, SaveSlot slot);
    bool game_save(const Command& cmd);
    struct RouteAction {
        uint64_t at, end;
        int code, arg;
        Point target;
        int address = -1;
        bool keep_direction = false;
    };
    struct Motion {
        std::vector<RouteAction> actions;
        size_t next = 0;
        uint64_t end = 0;
        bool repeat = false;
        bool autonomous = false;
        bool from_parallel = false;
        size_t auto_pc = 0;
        std::vector<Step> repeat_steps;
        uint8_t repeat_flags = 0;
        std::vector<Step> pending_steps;
        uint8_t pending_flags = 0;
        int frequency = 6;
        Point remainder{};
        bool through = false, fixed = false, above = false, animate = true, idle = false;
        uint64_t idle_start = 0;
        int speed = 3, animation_speed = 3, width = 0, opacity = 255, pattern = 1;
        int height_offset = 0; // Route 58, in pixels; does not alter tile occupancy.
        int direction = 2;
        std::optional<std::string> graphic;
        size_t page = 0;
    };
    Motion motion;
    struct FollowerMotion { Motion route; Point half; };
    std::map<size_t,FollowerMotion> follower_motion;
    bool following = true;
    bool party_sync = false;
    bool has_memorized_party = false;
    std::string memorized_hero;
    std::vector<std::string> memorized_followers;
    std::vector<Point> trail; // preceding leader positions in half-tile units, newest first
    static Motion initial_motion(const Event& event, const Page* page);
    std::map<uint32_t,Motion> event_motion;
    struct Transition { int kind = -1, options = 0; } transition;
    bool holding_black = false;
    bool movement_allowed = false;
    void advance_route();
    bool advance_autonomous(Motion& state, Event& event, const Page& page);
    std::optional<uint8_t> path_step(const Event& event, Point from, Point goal, int width) const;
    std::optional<ScriptIssue> route_issue;
    void advance_actor(Motion& state, Event* event, std::optional<size_t> follower = {});
    Point route_pixels(const Motion& state, Point half, bool hero) const;
    int route_pattern(const Motion& state, int fallback) const;
    int route_height(const Motion& state) const;
    bool solid_actor(const Event& event, const Page& page, bool for_event = false) const;
    bool half_stride(Facing dir) const;
    bool can_half_step(Point from, Facing dir) const;
    void touch_event(Point target, std::optional<Point> from_half);
    bool route_passable(Point from, Point to, std::optional<Facing> dir, const Event* self,
                        uint64_t at, bool* player_contact = nullptr) const;
    const Page* select_page(const Event& e, const std::array<int,10>* staged) const;
    uint64_t routes_end() const;
    struct Scroll {
        Point from, to;
        Effects::Animation movement;
        bool follow = false;
    };
    std::optional<Scroll> scroll;
    Point follow_origin(Point pixels, int width, int height) const;
    bool scroll_camera(const Command& cmd);
    struct TrackState {
        bool active = false;
        int id = -1;
        uint64_t start = 0;
        int pitch = 100;
        int duration_ms = 0;
    };
    TrackState bgm_track{}, bgs_track{};
    bool set_string(const Command& cmd);
    bool variable_plus(const Command& cmd);
    int picture_value(int id, int property) const;
    int etc_value(int property) const;
    int character_value(int id, int property) const;
    bool start_route(const Command& cmd);
    bool compile_route(const Motion& actor, const Event* event, uint8_t flags,
                       std::span<const Step> steps, size_t first,
                       Point target, uint64_t start_at,
                       std::vector<RouteAction>& pending, uint64_t& out_at,
                       size_t* blocked_at = nullptr, bool* player_contact = nullptr);
    void parallel_frame(std::vector<ScriptIssue>& issues, unsigned& budget);
    struct PlayerTransfer { int x, y, map_id, flags; };
    bool apply_transfer(const Args& args, std::optional<PlayerTransfer>& player);
    bool transfer_player(PlayerTransfer target);
    std::optional<PlayerTransfer> pending_transfer;
    Title evaluate_title(const Event& event, const Startup& startup);
    Title evaluate_parallel_title(const Startup& startup);
    std::map<std::pair<std::string, uint32_t>, std::array<int, 10>> locals;
    std::map<int, int> globals;
    std::map<int, std::string> strings;
    uint32_t event_id = 0;
    bool executing_parallel = false;
    // Official WOLF allows 500 nested common-event call layers. Auxiliary
    // frames (loops, branches, choices) sit on the same stack, so keep a
    // larger safety cap for the total frame count.
    static constexpr size_t max_call_depth = 500;
    static constexpr size_t max_frames = 4096;
    std::vector<Frame> frames;
    bool sample_quest_preview = false;
    int shop_result = -1;
    bool shop_menu(int result);
    bool jump(const Command& cmd);
    uint64_t clock = 0, wake = 0; // one frame = 1000 units at 60 Hz
    uint64_t step_end = 0;
    int* variable(int address);
    std::string* string_variable(int address);
    int value(int raw);
    int64_t playtime_frames() const;
    int playtime_seconds() const;
    int playtime_millis() const;
    void sync_runtime_system();
    int runtime_system_value(int id);
    bool execute(const Command& cmd);
    bool condition(const Command& cmd);
    void resolve_title_branch(Choice& choice, int index) const;
    bool loop(const Command& cmd);
    bool sound(const Command& cmd, const std::vector<Table>& system);
    std::vector<TitlePicture> startup_pictures;
    int choice_frame = -1, epoch_frame = 0;
    uint64_t host_epoch = 0;
    int64_t playtime_offset_frames = 0;
    int runtime_sys29_last = 0;
    bool runtime_sys29_seen = false;
    bool check_automatic = false;
    std::map<uint32_t,size_t> automatic_pages;
    // A map autorun repeats while its page remains active. Limit each page
    // to one new start per logical frame, preventing a zero-wait event from
    // spinning forever on a single host render. The bootstrap title inspector
    // still tracks its own one-shot page discovery separately.
    std::map<uint32_t,std::pair<size_t,uint64_t>> automatic_map_ticks;
    bool automatic_map_pending = false;
    bool start_automatic_event();
    struct PictureChange {
        int first, last, duration;
        std::optional<TitlePicture> show;
        std::optional<int> opacity;
        std::optional<Point> position{};
        std::optional<Point> scale{};
        std::optional<int> pattern{}, blend{}, angle{};
        std::optional<std::array<int,3>> tone{};
        bool relative_pos = false;
        bool erase = false;
    };
    std::multimap<int, PictureChange> picture_queue;
    void flush_pictures();
    bool title_picture(const Command& cmd);
    bool picture(const Command& cmd);
    bool effect(const Command& cmd);
    bool calculate(const Command& cmd);
    bool database(const Command& cmd);
    bool csv_io(const Command& cmd);
    int tile_number(int raw);
    bool change_tile_flags(const Command& cmd);
    bool overwrite_tiles(const Command& cmd);
    bool formation(const Command& cmd);
    bool call_event(const Command& cmd);
    std::string expand_variables(std::string text);
    std::string expand(std::string text);
    static bool center_text(std::string& text);
    void show_message(std::string text);
    void finish_frame();
    void resume();
    void run_commands(unsigned& budget, Parallel* task = nullptr);
    void trigger(const Event& event);
};
} // namespace wolf
