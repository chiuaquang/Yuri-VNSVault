#pragma once
#include "world.hpp"
#include <set>
#include <utility>

namespace wolf {
// Tilesets and effect strips can be much longer than a screen. Keep the
// allocation cap independent of their orientation (32 MiB at RGBA8888).
constexpr bool valid_texture_size(int width, int height) {
    return width > 0 && height > 0 && width <= 32768 && height <= 32768 &&
           int64_t(width) * height <= 8 * 1024 * 1024;
}

// Scene state, layer ordering and sprite addressing are shared by the two hosts.
class MapScene {
    Point previous{};
    uint64_t started = 0;
    uint64_t movement_ms = 0;
    uint64_t last_finished_at = 0;
    uint64_t last_overshoot = 0;
    int stride = 0;
    bool moving = false;
    std::optional<Point> base_size;
    std::set<uint32_t> missing_tiles;
    void chip(uint32_t tile, int x, int y, uint64_t time, uint8_t opacity = 255);
    void actor(const std::string& file, int direction, int pattern, int x, int y, uint8_t opacity,
               std::optional<int64_t> id = {}, bool airborne = false);
protected:
    Point camera{};
    virtual Point dimensions(const std::string& file) = 0;
    virtual void blit(const std::string& file, int u, int v, int x, int y, int w, int h,
                      uint8_t opacity = 255, float flash = 0) = 0;
    void draw_map(int view_w, int view_h, uint64_t now);
public:
    World world;
    MapScene(fs::path data, Destination start) : world(std::move(data), std::move(start)) {}
    explicit MapScene(World&& session) : world(std::move(session)) {}
    virtual ~MapScene() = default;
    bool walking() const { return moving; }
    const auto& missing_base_tiles() const { return missing_tiles; }
    void step(Facing dir, uint64_t now);
    void step_diagonal(Facing horizontal, Facing vertical, uint64_t now);
    void update(uint64_t now);
    void reposition(Point cell) {
        world.player = cell;
        world.gather_followers();
    }
};
} // namespace wolf
