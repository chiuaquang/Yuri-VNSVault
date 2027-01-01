#include "map_scene.hpp"
#include <algorithm>
#include <stdexcept>

namespace wolf {

void MapScene::chip(uint32_t tile, int x, int y, uint64_t time, uint8_t opacity) {
    const int size = world.config.tile_size;
    if (tile < 100000) {
        if (!base_size) base_size = dimensions(world.set.base);
        const int u = int(tile % 8) * size, v = int(tile / 8) * size;
        if (u + size > base_size->x || v + size > base_size->y) {
            missing_tiles.insert(tile);
            return;
        }
        blit(world.set.base, u, v, x, y, size, size, opacity);
        return;
    }
    auto index = tile / 100000 - 1;
    if (!index) return;
    const auto& file = world.set.automatic.at(index);
    // An assigned slot may have passage flags but no image to draw.
    if (file.empty()) return;
    const auto sheet = dimensions(file);
    if (sheet.x % size || sheet.y != 5 * size) throw std::runtime_error("Unsupported autotile");
    int frame = int((time / 240) % (sheet.x / size));
    constexpr int divisors[] = {1000, 100, 10, 1};
    for (int i = 0; i < 4; ++i) {
        const int half = size/2;
        int ox = i % 2 * half, oy = i / 2 * half;
        int mode = int(tile / divisors[i] % 10);
        blit(file, frame * size + ox, mode * size + oy, x + ox, y + oy, half, half, opacity);
    }
}

void MapScene::actor(const std::string& file, int direction, int pattern, int x, int y, uint8_t opacity,
                     std::optional<int64_t> id, bool airborne) {
    if (file.empty() || !opacity) return;
    const int size = world.config.tile_size;
    const auto sheet = dimensions(file);
    const int patterns = world.config.patterns;
    const int cols = patterns * (world.config.directions / 4);
    // WOLF uses a fixed cell stride. Any spare pixels remain on the right
    // and bottom edges, rather than being distributed among the frames.
    if (size <= 0 || cols <= 0 || sheet.x < cols || sheet.y < 4)
        throw std::runtime_error("Invalid character sheet dimensions");
    const int w = sheet.x / cols, h = sheet.y / 4;
    constexpr int rows[] = {0, 0, 0, 1, 1, 0, 2, 2, 3, 3};
    if (direction < 1 || direction > 9) direction = 2;
    const int block = world.config.directions == 8 ? direction % 2 : 0;
    int col = block * patterns + std::clamp(pattern, 0, patterns-1);
    const auto& fx = world.effects;
    auto shift = id ? fx.offset(*id) : Point{};
    const auto flash = id && *id == fx.flashing ? 1 - fx.flash.progress(fx.now) : 0;
    // Sample at the centre of the moving cell, before any screen vibration.
    // A bush affects the bottom half-tile regardless of sprite sheet height.
    const auto& map = world.place.map;
    const auto tx = uint32_t(x + camera.x + size/2) / size;
    const auto ty = uint32_t(y + camera.y + size/2) / size;
    int feet = 0;
    if (!airborne && tx < map.width && ty < map.height) {
        for (uint32_t l = 0; l < map.layers; ++l) {
            if (world.set.properties(map.tile(tx,ty,l)) & 0x40) {
                feet = std::min(h,size/2);
                break;
            }
        }
    }
    const int left = x + size/2 - w/2 + shift.x, top = y + size - h + shift.y;
    const int body = h - feet, v = rows[direction] * h;
    if (body) blit(file, col*w, v, left, top, w, body, opacity, flash);
    if (feet) blit(file, col*w, v+body, left, top+body, w, feet, uint8_t((opacity+1)/2), flash);
}

void MapScene::step(Facing dir, uint64_t now) {
    if (moving) return;
    previous = world.player_half();
    moving = world.step(dir);
    if (moving) {
        movement_ms = uint64_t(world.step_frames()) * 1000 / 60;
        const uint64_t carry = (last_finished_at == now && movement_ms > 1)
            ? std::min(last_overshoot, movement_ms / 2) : 0;
        started = now - carry;
        last_finished_at = 0;
        last_overshoot = 0;
        stride = 2 - stride;
    }
}

void MapScene::step_diagonal(Facing horizontal, Facing vertical, uint64_t now) {
    if (moving) return;
    previous = world.player_half();
    moving = world.step_diagonal(horizontal, vertical);
    if (moving) {
        movement_ms = uint64_t(world.step_frames()) * 1000 / 60;
        const uint64_t carry = (last_finished_at == now && movement_ms > 1)
            ? std::min(last_overshoot, movement_ms / 2) : 0;
        started = now - carry;
        last_finished_at = 0;
        last_overshoot = 0;
        stride = 2 - stride;
    }
}

void MapScene::update(uint64_t now) {
    world.update(now);
    if (moving && now - started >= movement_ms) {
        last_finished_at = now;
        last_overshoot = (now - started) - movement_ms;
        moving = false;
        world.arrive_half(previous);
    }
}

void MapScene::draw_map(int view_w, int view_h, uint64_t now) {
    base_size.reset();
    missing_tiles.clear();
    const auto& m = world.place.map;
    const int size = world.config.tile_size;
    const auto pixels = world.player_pixels();
    int px = pixels.x, py = pixels.y;
    int pattern = 1;
    if (moving) {
        const auto phase = std::min(now - started, movement_ms);
        const int remain = size - int(phase * size / movement_ms);
        const auto target = world.player_half();
        px += (previous.x - target.x) * remain / 2;
        py += (previous.y - target.y) * remain / 2;
        if (phase * 16 >= 3 * movement_ms && phase * 16 < 13 * movement_ms) pattern = stride;
    }
    camera = world.camera_origin({px,py}, view_w, view_h);
    auto layers = [&](bool above) {
        for (int y = std::max(0, camera.y / size); y < int(m.height) && y*size < camera.y + view_h; ++y) {
            for (int x = std::max(0, camera.x / size); x < int(m.width) && x*size < camera.x + view_w; ++x) {
                bool front = false;
                for (uint32_t l = 0; l < m.layers; ++l) {
                    auto id = m.tile(x, y, l);
                    auto flags = world.set.properties(id);
                    front |= (flags & 0x10) || ((flags & 0x100) && y * size >= py);
                    if (above == front) chip(id, x*size - camera.x, y*size - camera.y, now);
                }
            }
        }
    };
    layers(false);
    // Move each follower along the previous party member's path. After a
    // transfer, reveal them one at a time as the leader leaves the entrance.
    const auto& trail = world.follower_trail();
    for (size_t i = world.followers.size(); i > 0; --i) {
        if (world.party_hidden || world.followers[i-1].empty()) continue;
        if (auto pose = world.routed_follower(i-1)) {
            actor(pose->graphic,pose->direction,pose->pattern,pose->pixels.x-camera.x,
                  pose->pixels.y-camera.y,uint8_t(pose->opacity),{},pose->airborne);
            continue;
        }
        if (i > trail.size()) continue;
        const Point end = trail[i-1];
        const Point start = i < trail.size() ? trail[i] : end;
        const auto toward = i > 1 ? trail[i-2] : world.player_half();
        auto delta = moving && start != end ? Point{end.x-start.x, end.y-start.y}
                                           : Point{toward.x-end.x, toward.y-end.y};
        int direction = delta.x ? (delta.x > 0 ? 6 : 4) : (delta.y > 0 ? 2 : 8);
        int remain = moving ? size - int(std::min(now-started, movement_ms) * size / movement_ms) : 0;
        actor(world.followers[i-1], direction, pattern,
              (end.x*size + (start.x-end.x)*remain)/2 - camera.x,
              (end.y*size + (start.y-end.y)*remain)/2 - camera.y, 255);
    }
    bool player_drawn = world.above_tiles;
    auto draw_player = [&] {
        const int height = world.jump_height();
        actor(world.hero, int(world.facing), world.player_pattern(pattern), px - camera.x,
              py - camera.y - height, uint8_t(world.player_opacity()),Effects::player,height > 0);
        player_drawn = true;
    };
    auto draw_events = [&](bool above) {
        for (uint32_t y = 0; y < m.height; ++y) {
            if (!above && !player_drawn && int(y)*size > py) draw_player();
            for (const auto& event : m.events) {
                if (event.y != y || event.x >= m.width) continue;
                const auto visible = world.visible_event(event);
                if (!visible) continue;
                const auto& pose = *visible;
                if (pose.above != above) continue;
                const int sx = pose.pixels.x - camera.x, sy = pose.pixels.y - camera.y;
                if (!pose.graphic.empty())
                    actor(pose.graphic,pose.direction,pose.pattern,sx,sy,uint8_t(pose.opacity),event.id,pose.airborne);
                else if (pose.chip >= 0 && pose.opacity) chip(pose.chip,sx,sy,now,uint8_t(pose.opacity));
            }
        }
    };
    draw_events(false);
    if (!player_drawn) draw_player();
    layers(true);
    draw_events(true);
    if (world.above_tiles) draw_player();
}

} // namespace wolf
