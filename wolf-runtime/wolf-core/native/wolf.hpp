// Modified by Yuri VNSVault (2026-12-31): indexed archive extraction declaration. Upstream Apache-2.0 license retained.
#pragma once

#include <array>
#include <cstdint>
#include <filesystem>
#include <functional>
#include <map>
#include <memory>
#include <optional>
#include <span>
#include <string>
#include <string_view>
#include <vector>

namespace wolf {
namespace fs = std::filesystem;
using std::uint32_t;
using std::uint8_t;
using Args = std::vector<std::int32_t>;
using ByteDecoder = std::function<std::string(std::span<const std::uint8_t>)>;
using FilenameTranscoder = std::function<std::vector<std::string>(std::string_view)>;

void set_text_decoder(ByteDecoder decoder);
std::string decode_text(std::span<const std::uint8_t> bytes);
void set_filename_transcoder(FilenameTranscoder transcoder);
std::vector<std::string> alternate_filenames(std::string_view utf8);
void set_archive_name_decoder(ByteDecoder decoder);
std::string decode_cp932(std::span<const uint8_t> bytes);

struct WolfArchiveEntry {
    std::string path;
    std::uint32_t size = 0;
    std::uint32_t stored_size = 0;
    bool directory = false;
};

class WolfArchive {
public:
    struct FilePayload {
        std::uint64_t data_address = 0;
        std::uint32_t data_size = 0;
        std::uint32_t stored_size = 0;
        bool compressed = false;
        std::optional<std::uint32_t> lz_size;
        std::optional<std::uint32_t> huffman_size;
    };

    static WolfArchive open(const fs::path& path);

    int archive_version() const { return version; }
    const std::string& mode() const { return archive_mode; }
    const std::vector<WolfArchiveEntry>& entries() const { return archive_entries; }

    // Read a decoded file by its slash-separated archive path.
    std::vector<std::uint8_t> read(std::string_view path) const;

    // Materialize a private copy without changing the original archive.
    void extract_to(const fs::path& output) const;

private:
    std::vector<std::uint8_t> read_entry(std::size_t index) const;
    std::vector<std::uint8_t> bytes;
    std::array<std::uint8_t, 12> key{};
    std::array<std::uint8_t, 256> v8_inner_key{};
    std::vector<WolfArchiveEntry> archive_entries;
    std::vector<std::size_t> file_entries;
    std::vector<std::optional<FilePayload>> payloads;
    std::string archive_mode;
    std::uint64_t data_start = 0;
    std::uint64_t name_table_start = 0;
    std::uint8_t v8_huffman_kb = 0;
    int version = 0;
};

struct Step {
    uint8_t code;
    Args args;
};
struct Route {
    std::array<uint8_t, 6> settings{};
    std::vector<Step> steps;
};
struct Command {
    uint32_t opcode;
    uint8_t indent;
    Args args;
    std::vector<std::string> texts;
    std::optional<Route> route;
    // Original index survives copying a nested block into its own VM frame.
    std::optional<size_t> source_index;
};
struct Page {
    std::array<uint8_t, 4> conditions{};
    std::array<std::int32_t, 4> variables{}, thresholds{};
    std::int32_t chip = -1;
    uint8_t direction = 2, pattern = 1, opacity = 255;
    uint8_t shadow = 0, range_x = 0, range_y = 0;
    std::string graphic;
    uint8_t trigger;
    Route route;
    std::vector<Command> commands;
};
struct Event {
    uint32_t id;
    std::string name;
    uint32_t x, y;
    std::vector<Page> pages;
};
struct Map {
    uint32_t tileset = 0;
    uint32_t width, height, event_count, layers;
    std::vector<uint32_t> tiles; // WOLF stores each layer one column at a time.
    std::vector<Event> events;
    uint32_t tile(uint32_t x, uint32_t y, uint32_t layer) const {
        return tiles.at((size_t(layer) * width + x) * height + y);
    }
};

struct TileSet {
    std::string base;
    std::array<std::string, 32> automatic;
    std::vector<uint32_t> flags;
    std::vector<uint8_t> tags;
    uint32_t slots = 32;
    std::map<size_t,uint32_t> overrides;
    size_t tile_index(uint32_t tile) const;
    uint32_t properties(uint32_t tile) const;
};

fs::path asset(const fs::path& data, std::string name, const char* suffix);
std::string audio_extension(const std::string& name);
fs::path audio_asset(const fs::path& data, const std::string& name);
fs::path picture_asset(const fs::path& data, const std::string& name);
std::pair<int, int> image_dimensions(const fs::path& path);
int audio_duration_ms(const fs::path& path);
struct ProceduralWindow {
    enum class Kind { none, grad_y, grad_x, square, frame, line, circle, circle_frame,
                      tri_up, tri_down, tri_left, tri_right, color } kind = Kind::none;
    std::array<uint8_t, 3> start_rgb{255, 255, 255};
    std::array<uint8_t, 3> end_rgb{255, 255, 255};
};
ProceduralWindow parse_procedural_window(std::string_view text);
TileSet read_tileset(const fs::path& data, uint32_t index);
struct Table {
    std::string name;
    std::vector<std::string> field_names, row_names;
    Args fields, defaults;
    std::vector<Args> numbers;
    std::vector<std::vector<std::string>> strings;
    uint32_t row_mode = 0;
    int linked_table = -1; // user database
    int linked_state = -1; // variable database
    // WOLF field IDs index the schema, not the packed numeric row.
    int* numeric_cell(size_t row, size_t field) {
        if (row >= numbers.size() || field >= fields.size()) return nullptr;
        const int key = fields[field];
        if (key < 1000 || key >= 2000 || size_t(key-1000) >= numbers[row].size()) return nullptr;
        return &numbers[row][key-1000];
    }
};
struct Common {
    uint32_t id;
    std::string name;
    uint8_t numeric, strings;
    int result;
    std::vector<Command> program;
    uint8_t trigger = 0;
    int condition_address = 0, condition_value = 0;
};
struct GameData {
    std::vector<Table> user, state, system;
    std::vector<Common> common;
    explicit GameData(const fs::path& data);
    std::optional<std::string_view> row_name(const Table& table, size_t row) const;
private:
    friend struct World;
    GameData() = default;
};

std::string utf8(const fs::path& path);
Map read_map(const fs::path& path, bool full = true);
std::vector<Table> system_tables(const fs::path& path);
std::vector<std::string> map_paths(const fs::path& path);

struct Choice {
    std::string label;
    std::vector<Command> commands;
    int color = -1;
};
std::vector<Choice> read_choices(const std::vector<Command>& commands, size_t& index,
                                 Choice* cancel_out = nullptr);
// One axis of a stretched 3x3 window skin. Preserve the two corners
// even when the center has zero width.
struct WindowAxis {
    int source, border, length;
    WindowAxis(int source, int target);
    int sample(int pixel) const;
};

struct TextRun {
    std::string text;
    int icon = -1;
    int font = 0;
};
std::vector<TextRun> inline_text(const std::string& text, int initial_font = 0, int* final_font = nullptr);
fs::path icon_asset(const fs::path& data, int index);
std::array<fs::path,4> resolve_font_faces(const std::vector<fs::path>& roots,
                                          const std::array<std::string,4>& names);

struct TitlePicture {
    int id = 0;
    std::string file;
    int duration = 0, anchor = 0, blend = 0;
    int start = 0;
    int x = 0;
    int y = 0;
    int offset_x = 0;
    int offset_y = 0;
    struct Shift {
        int start, duration, from_x, from_y, to_x, to_y;
    };
    std::optional<Shift> shift;
    struct Slide {
        int start, duration, from_x, from_y, to_x, to_y;
    };
    std::optional<Slide> slide;
    int columns = 1;
    int rows = 1;
    int pattern = 1;
    int opacity = 255;
    int scale = 100;
    int scale_y = 100;
    struct Zoom {
        int start, duration, from_x, from_y, to_x, to_y;
    };
    std::optional<Zoom> zoom;
    int image_width = 0, image_height = 0;
    int angle = 0;
    std::string text;
    bool fading_out = false;
    struct CaptionRow {
        std::string text;
        std::vector<TextRun> runs;
        int size = 0, x = 0, y = 0, align = 0, spacing = 0;
        bool outline = false, smooth = true;
        int color = 0xffffff;
    };
    std::vector<CaptionRow> rows_text;
    int caption_width = 0, caption_height = 0;
    int initial_opacity = 0;
    bool linked = false;
    bool free_transform = false;
    std::array<std::array<int, 2>, 4> corners{};
    bool centered = false;
    int font_size = 0;
    int window_width = 0, window_height = 0;
    bool simple_window = false;
    bool empty_shape() const {
        return (simple_window || file.starts_with('<')) && (!window_width || !window_height);
    }
    bool outline = false;
    std::array<int,3> tone{100,100,100};
    struct Tint {
        int start, duration;
        std::array<int,3> from, to;
    };
    std::optional<Tint> tint;
    // Opcode 290 effects are signed additive offsets, independent of the
    // picture's absolute 0..200 RGB (opcode 150).
    std::array<int,3> color_add{};
    std::optional<Tint> color_add_animation;
    struct Blink {
        int start = 0, duration = 0;
        std::array<int,3> delta{};
        bool repeating_flash=false;
    };
    std::optional<Blink> flash_color;
    std::optional<Blink> blink;
    struct Shake { int start, interval, times, x, y; };
    std::optional<Shake> shake;
    struct PivotZoom { int start, duration, from, to, x, y; };
    std::optional<PivotZoom> pivot_zoom;
    struct Pulse { int start, interval, rest, x, y; };
    std::optional<Pulse> pulse;
    struct AutoPattern { int start, interval, mode, first, last; };
    std::optional<AutoPattern> auto_pattern;
    struct Pose { int x,y,sx,sy,pattern; };
    Pose pose(int frame) const;
    std::array<std::array<int,2>,4> transformed_corners(int frame) const;
    int zoom_percent(int frame) const;
    int alpha(int frame) const;
    std::array<int,3> effective_tone(int frame) const;
    bool color_animated(int frame) const;
    std::array<int,2> measured_size() const;
    mutable std::optional<std::array<int,2>> measured_caption;
};
// A host measures text with the exact fonts used by its caption rasterizer.
using CaptionMeasurer = std::function<std::array<int,2>(const TitlePicture&)>;
void set_caption_measurer(CaptionMeasurer measure);
struct Fog {
    std::string file;
    int speed_x = 0, speed_y = 0, blend = 0, opacity = 255;
};
struct Startup {
    std::string map;
    int x, y, width, height;
    int version = 0, map_id = -1;
    int tile_size = 16, directions = 8, patterns = 3;
    std::string hero;
    std::array<std::string,4> fonts; // main font followed by subfonts 1-3
    std::array<int,7> hero_speeds{}; // quarter pixels per logical frame
    int step_width = 2; // half-tile units
    // Standard display modes. Pro projects can override this multiplier.
    int base_scale() const { return width == 320 && height == 240 ? 2 : 1; }
    std::array<int,7> event_speeds{};
    bool legacy_page_switch_erase = false;
    int move_directions = 4;
};
Startup read_startup(const fs::path& data, const std::vector<Table>& system);
enum class SoundChannel { music, ambience, effect };
struct Sound {
    std::string file;
    int volume = 100, pitch = 100, pan = 0;
    SoundChannel channel = SoundChannel::effect;
    int frame = 0;
    int fade = 0;
    int seek_ms = 0;
    bool loop = true; // Direct BGM/BGS requests can specify one-shot playback.
    int loop_start_ms = 0; // Explicit restart position for PCM music streams.
};
struct ScriptIssue {
    uint32_t common_id;
    size_t pc;
    uint32_t opcode;
    Args args;
};
struct WindowImage {
    std::string file;
    int frames = 1;
};
struct WindowArt {
    WindowImage pause, frame, cursor;
    bool configured = false;
};

struct World;
struct Title {
    WindowArt window_art;
    std::shared_ptr<const World> continuation;
    fs::path image;
    std::vector<Choice> choices;
    std::vector<Command> commands;
    std::vector<TitlePicture> initial_pictures;
    Startup startup{};
    Fog fog;
    int menu_x = -1, menu_y = -1, menu_frame = 0;
    bool live_menu = false;
    bool window = true;
    size_t selection = 0;
    std::vector<uint32_t> deferred;
    std::vector<ScriptIssue> parallel_issues;
    std::vector<Sound> sounds;
};
struct Destination {
    std::string name;
    uint32_t x, y;
    Map map;
    int map_id = -1;
};
struct Branch {
    std::optional<Destination> target;
    std::vector<std::string> messages;
    std::optional<Args> common_call;
    bool quit = false;
};

struct NativeSaveEnvelope {
    std::string identity;
    std::uint16_t version = 159;
    std::vector<std::uint8_t> snapshot;
    std::array<std::uint8_t, 20> header{};
};

NativeSaveEnvelope decode_native_save(std::span<const std::uint8_t> input);
std::vector<std::uint8_t> encode_native_save(const NativeSaveEnvelope& envelope);

// Hosts supply a private directory outside the game. Tests may leave it empty.
fs::path game_save_dir(const fs::path& base, const fs::path& game);
Title read_title(const fs::path& data, const fs::path& saves = {});
Destination transfer(const fs::path& data, const Args& args);
std::string plain_text(const std::string& text);
Branch preview_branch(const fs::path& data, const Choice& choice);
} // namespace wolf
