#include "world.hpp"

#include <algorithm>
#include <cmath>
#include <stdexcept>
#include <unordered_set>
#include <utility>

namespace wolf {
size_t TileSet::tile_index(uint32_t tile) const {
    if (tile < 100000) return tile + slots;
    auto index = tile / 100000 - 1;
    if (index >= slots) throw std::runtime_error("Invalid automatic tile slot");
    return index;
}

uint32_t TileSet::properties(uint32_t tile) const {
    const auto index = tile_index(tile);
    // An obsolete base tile without an attribute row has no passage
    // information of its own. Keep the lower layer's collision and tag.
    if (tile < 100000 && index >= flags.size()) return 0x200;
    if (auto it = overrides.find(index); it != overrides.end()) return it->second;
    return index ? flags.at(index) : 0x200; // transparent tile inherits the layer below
}

namespace {
Point adjacent(Point p, Facing direction) {
    switch (direction) {
    case Facing::up: --p.y; break;
    case Facing::down: ++p.y; break;
    case Facing::left: --p.x; break;
    case Facing::right: ++p.x; break;
    }
    return p;
}

uint32_t edge(Facing direction) {
    switch (direction) {
    case Facing::down: return 1;
    case Facing::left: return 2;
    case Facing::right: return 4;
    case Facing::up: return 8;
    }
    throw std::runtime_error("Invalid facing");
}

bool inside(const Map& m, Point p) {
    return p.x >= 0 && p.y >= 0 && uint32_t(p.x) < m.width && uint32_t(p.y) < m.height;
}

uint32_t effective_tile_bits(const Map& m, const TileSet& set, Point p) {
    for (auto layer = m.layers; layer > 0; --layer) {
        const auto tile = m.tile(p.x, p.y, layer - 1);
        const auto bits = set.properties(tile);
        if (!(bits & 0x200)) return bits;
        // On the bottom layer (layer 0), auto-tile slot 0 (empty black void)
        // honors its configured TileSetData flags[0] (often 0x0f = blocked).
        if (layer == 1 && set.tile_index(tile) == 0) {
            if (auto it = set.overrides.find(0); it != set.overrides.end())
                return it->second & ~0x200u;
            if (!set.flags.empty()) return set.flags[0] & ~0x200u;
        }
    }
    return 0;
}

bool subcell_passable(const Map& m, const TileSet& set, int sx, int sy) {
    if (sx < 0 || sy < 0) return false;
    const Point tile{sx / 2, sy / 2};
    if (!inside(m, tile)) return false;
    const auto bits = effective_tile_bits(m, set, tile);
    if (bits & 0x20) {
        // WOLF 1/4-tile flags (0x20): bits 0..3 mark BLOCKED subcells
        // in order BR=1, BL=2, TR=4, TL=8 (0x20=all passable, 0x2f=all blocked).
        static constexpr unsigned block_bit[2][2] = {{8u, 4u}, {2u, 1u}};
        return (bits & block_bit[sy & 1][sx & 1]) == 0;
    }
    return (bits & 15) != 15;
}

bool footprint_passable(const Map& m, const TileSet& set, Point half) {
    return subcell_passable(m, set, half.x, half.y) &&
           subcell_passable(m, set, half.x + 1, half.y) &&
           subcell_passable(m, set, half.x, half.y + 1) &&
           subcell_passable(m, set, half.x + 1, half.y + 1);
}

bool is_partial_quarter(const Map& m, const TileSet& set, Point p) {
    const auto bits = effective_tile_bits(m, set, p);
    return (bits & 0x20) && (bits & 15) != 0;
}

uint32_t tile_blocked(const Map& m, const TileSet& set, Point p, Point rem) {
    const auto bits = effective_tile_bits(m, set, p);
    if (bits & 0x20) {
        if ((bits & 15) == 0) return 0;
        if (rem == Point{}) return 15;
        return footprint_passable(m, set, {2 * p.x + rem.x, 2 * p.y + rem.y}) ? 0 : 15;
    }
    return bits & 15;
}

uint32_t blocked(const Map& m, const TileSet& set, Point p) {
    return tile_blocked(m, set, p, {});
}

bool half_step_passable(const Map& map, const TileSet& set, Point from, Facing dir) {
    const auto to = adjacent(from,dir);
    if (!footprint_passable(map,set,to)) return false;
    // Check both corners of the leading edge as it crosses a tile boundary.
    const bool vertical = dir == Facing::up || dir == Facing::down;
    for (int i = 0; i < 2; ++i) {
        const int dx = vertical ? i : int(dir == Facing::right);
        const int dy = vertical ? int(dir == Facing::down) : i;
        const Point a{(from.x+dx)/2,(from.y+dy)/2}, b{(to.x+dx)/2,(to.y+dy)/2};
        if (a == b) continue;
        if ((!is_partial_quarter(map,set,a) && (blocked(map,set,a) & edge(dir))) ||
            (!is_partial_quarter(map,set,b) && (blocked(map,set,b) & edge(Facing(10-int(dir)))))) return false;
    }
    return true;
}

bool overlaps(Point a, Point b) {
    return std::abs(a.x-b.x) < 2 && std::abs(a.y-b.y) < 2;
}
} // namespace

World::World(fs::path root, Destination destination)
    : data(std::move(root)), place(std::move(destination)),
      set(read_tileset(data, place.map.tileset)), db(data),
      config(read_startup(data, db.system)), hero(config.hero), player{int(place.x), int(place.y)} {
    sys[119] = config.base_scale();
    // Legacy map preview may start after the stock party initialization code.
    if (hero.empty() && db.state.size() > 6 && !db.state[6].numbers.empty() &&
        db.state[6].numbers[0].size() > 1) {
        const auto id = size_t(db.state[6].numbers[0][1]);
        if (id < db.state[0].strings.size() && db.state[0].strings[id].size() > 2)
            hero = db.state[0].strings[id][2];
    }
}

void World::enable_sample_quest() {
    auto& state = db.state;
    if (place.name != "SampleMapA.mps" || state.at(0).name != "主人公ステータス" ||
        state.at(6).name != "パーティー情報" || state.at(6).numbers.at(0).at(1) != 12)
        throw std::runtime_error("Quest preview requires the official sample");
    state.at(0).numbers.at(12).at(0) = 10;
    state.at(6).numbers.at(0).at(0) = 1;
    sample_quest_preview = true;
}

const Event* World::event_at(Point p) const {
    const Event* range_hit = nullptr;
    const Event* fallback = nullptr;
    for (const auto& e : place.map.events) {
        if (erased_events.contains(e.id)) continue;
        if (const auto* page = active_page(e)) {
            if (e.x == uint32_t(p.x) && e.y == uint32_t(p.y)) return &e;
            if (!range_hit &&
                std::abs(int(e.x) - p.x) <= page->range_x &&
                std::abs(int(e.y) - p.y) <= page->range_y)
                range_hit = &e;
        } else if (!fallback && e.x == uint32_t(p.x) && e.y == uint32_t(p.y)) {
            fallback = &e;
        }
    }
    return range_hit ? range_hit : fallback;
}

Point World::follow_origin(Point pixels, int width, int height) const {
    const int size = config.tile_size;
    auto origin = [size](int pos, int map, int extent) {
        if (map < extent) return (map - extent) / 2;
        return std::clamp(pos + size/2 - extent/2, 0, map - extent);
    };
    return {origin(pixels.x, int(place.map.width)*size, width),
            origin(pixels.y, int(place.map.height)*size, height)};
}

Point World::camera_origin(Point pixels, int width, int height) const {
    if (!scroll) return follow_origin(pixels,width,height);
    const auto& pan = *scroll;
    const Point to = pan.follow ? follow_origin(pixels,width,height) : pan.to;
    const float t = pan.movement.progress(clock);
    if (t >= 1) return to;
    return {pan.from.x + int((to.x-pan.from.x)*t),pan.from.y + int((to.y-pan.from.y)*t)};
}

Point World::camera_origin() const {
    return camera_origin(player_pixels(), config.width, config.height);
}

bool World::scroll_camera(const Command& cmd) {
    const auto& a = cmd.args;
    if (a.size() != 3 || !cmd.texts.empty() || (a[0] & ~0x3ff)) return false;
    const int mode = a[0] & 15, speed = (a[0] >> 4) & 15;
    if (mode > 3 || speed > 10) return false;
    const auto from = camera_origin();
    if (mode == 2 || mode == 3) {
        // Lock and unlock have no displacement. The editor can serialize
        // inactive pan settings, including the last move's wait flag.
        if (mode == 2) scroll = Scroll{from,from,{}};
        else scroll.reset();
        return true;
    }
    const int tile = config.tile_size;
    Point to = follow_origin(player_pixels(),config.width,config.height);
    // Only relative moves use the stored offsets. Return mode uses
    // the current follow position, even if old offsets are still present.
    if (mode == 0) {
        const int unit = (a[0] & 0x200) ? 1 : tile;
        auto move = [unit](int start, int amount, int limit) {
            if (limit < 0) return limit/2;
            return int(std::clamp<int64_t>(start + int64_t(amount)*unit,0,limit));
        };
        to.x = move(from.x,value(a[1]),int(place.map.width)*tile-config.width);
        to.y = move(from.y,value(a[2]),int(place.map.height)*tile-config.height);
    }

    // Approximate normal speed as one tile per eight logical frames.
    // The instant entry interrupts the otherwise geometric speed table.
    uint64_t duration = 0;
    if (speed != 8) {
        const int distance = std::max(std::abs(to.x-from.x),std::abs(to.y-from.y));
        const int rate = tile << (speed < 8 ? speed : speed-1);
        duration = (uint64_t(distance)*64 + rate-1)/rate;
        if (duration > 360000) return false;
    }
    scroll = Scroll{from,to,{clock,duration*1000},mode == 1};
    if (duration && (a[0] & 0x100)) wake = clock + duration*1000;
    return true;
}

int World::character_value(int id, int property) const {
    const int size = config.tile_size;
    Point point = player;
    int direction = int(facing);
    auto half = player_half();
    auto pixels = player_pixels();
    const Motion* route = &motion;
    const Page* page = nullptr;
    int altitude = jump_height();
    pixels.y -= altitude;
    if (id <= -3 && id >= -7) {
        route = nullptr;
        altitude = 0;
        // Party slots use the same IDs as move routes. A gathered member
        // shares the leader's position until its first trail cell exists.
        const auto index = size_t(-3-id);
        if (index >= followers.size() || followers[index].empty()) return -1;
        if (auto pose = routed_follower(index)) {
            route = &follower_motion.at(index).route;
            half = pose->half;
            point = {half.x/2,half.y/2};
            pixels = pose->pixels;
            direction = pose->direction;
        } else if (index < trail.size()) {
            half = trail[index];
            point = {half.x/2,half.y/2};
            pixels = {half.x*size/2,half.y*size/2};
            const auto ahead = index ? trail[index-1] : player_half();
            direction = ahead.x != half.x ? (ahead.x > half.x ? 6 : 4)
                                          : (ahead.y > half.y ? 2 : 8);
        }
    } else if (id != -2) {
        altitude = 0;
        if (id == -1) id = int(event_id);
        const auto& events = place.map.events;
        auto found = std::find_if(events.begin(), events.end(), [&](const auto& e) {
            return int(e.id) == id;
        });
        if (id < 0) throw std::invalid_argument("Invalid character id");
        if (found == events.end()) return -1;
        point = {int(found->x), int(found->y)};
        page = active_page(*found);
        if (property == 12) {
            if (erased_events.contains(found->id)) return -1;
            return page ? int(page - found->pages.data()) + 1 : 0;
        }
        const auto pose = event_pose(*found, page);
        half = pose.half;
        pixels = pose.pixels;
        direction = pose.direction;
        const auto it = event_motion.find(found->id);
        route = it == event_motion.end() ? nullptr : &it->second;
    }
    // Position variables observe the tile reserved at the start of the
    // current stride. Pixel queries continue to follow the moving sprite.
    if (property <= 3 && route && route->next < route->actions.size()) {
        const auto& action = route->actions[route->next];
        if (action.code <= 7 && action.at <= clock && clock < action.end) {
            half = action.target;
            point = {half.x/2,half.y/2};
        }
    }
    switch (property) {
    case 0: return point.x;
    case 1: return point.y;
    case 2: return half.x;
    case 3: return half.y;
    case 4: return altitude;
    case 5: return direction;
    case 6: return pixels.x + size/2 - camera_origin().x;
    case 7: return pixels.y + size - camera_origin().y;
    case 8: return page ? page->shadow : 0;
    case 12: return 0; // Party members have no event page.
    case 9:
        if (!inside(place.map, point)) break;
        for (auto l = place.map.layers; l; --l) {
            const auto tile = place.map.tile(point.x,point.y,l-1);
            if (set.properties(tile) & 0x200) continue;
            const auto index = set.tile_index(tile);
            if (index >= set.tags.size()) throw std::invalid_argument("Missing tile tag");
            return set.tags[index];
        }
        return 0;
    case 10: return id;
    case 11: {
        const auto cam = camera_origin();
        const int sx = pixels.x - cam.x, sy = pixels.y - cam.y;
        return sx + size > 0 && sx < config.width && sy + size > 0 && sy < config.height ? 1 : 0;
    }
    case 13: return page ? int(page->trigger) : 0;
    case 14: return page ? int(page->range_x) : 0;
    case 15: return page ? int(page->range_y) : 0;
    case 17:
        if (id == -2) return player_moving() ? 1 : 0;
        if (!route || route->next >= route->actions.size()) return 0;
        {
            const auto& action = route->actions[route->next];
            return (action.code <= 7 || action.code == 21) &&
                   action.at <= clock && clock < action.end ? 1 : 0;
        }
    default: break;
    }
    throw std::invalid_argument("Unsupported character property");
}

int World::tile_number(int raw) {
    // Literal IDs reserve 0..7 for autotiles and encode the extra slots
    // starting at -11. Variable operands use the full tileset index.
    if (raw >= 1000000) return value(raw);
    if (raw >= 8) return raw + int(set.slots) - 8;
    if (raw >= 0) return raw;
    if (raw <= -11 && raw >= -34 && -raw-3 < int(set.slots)) return -raw-3;
    throw std::invalid_argument("Invalid automatic tile number");
}

bool World::change_tile_flags(const Command& cmd) {
    const auto& a = cmd.args;
    if (!on_map() || a.size() != 2 || cmd.route || !cmd.texts.empty()) return false;
    // Four blocked edges, above actors, bush, counter and inherit passage.
    constexpr int mask = 0x0f | 0x10 | 0x40 | 0x80 | 0x200;
    if (a[1] & ~mask) return false;
    if (a[0] == -1000000) {
        set.overrides.clear();
        return true;
    }
    const int index = tile_number(a[0]);
    if (size_t(index) >= set.flags.size()) return false;
    set.overrides[size_t(index)] = uint32_t(a[1]);
    return true;
}

bool World::overwrite_tiles(const Command& cmd) {
    const auto& a = cmd.args;
    if (!on_map() || a.size() != 6 || cmd.route || !cmd.texts.empty()) return false;
    auto& map = place.map;
    const int layer = value(a[0]), x = value(a[1]), y = value(a[2]);
    const int width = value(a[3]), height = value(a[4]);
    const int number = tile_number(a[5]);
    if (layer < 1 || layer > int(map.layers) || !inside(map,{x,y}) || width <= 0 || height <= 0 ||
        size_t(number) >= set.flags.size()) return true;
    const int end_x = x + std::min(width,int(map.width)-x);
    const int end_y = y + std::min(height,int(map.height)-y);
    const auto tile = number < int(set.slots) ? (number+1)*100000u + 4444u : uint32_t(number)-set.slots;
    auto cell = [&](int i, int j) -> uint32_t& {
        return map.tiles.at(((size_t(layer)-1)*map.width+i)*map.height+j);
    };
    for (int i=x; i<end_x; ++i)
        for (int j=y; j<end_y; ++j) cell(i,j) = tile;

    // Only the boundary and its neighbors can have changed connections.
    for (int i=std::max(0,x-1); i<std::min(int(map.width),end_x+1); ++i) {
        for (int j=std::max(0,y-1); j<std::min(int(map.height),end_y+1); ++j) {
            if (i>x && i+1<end_x && j>y && j+1<end_y) continue;
            const auto group = cell(i,j)/100000;
            if (group < 2) continue;
            auto joins = [&](int dx, int dy) {
                return !inside(map,{i+dx,j+dy}) || cell(i+dx,j+dy)/100000 == group;
            };
            unsigned shape = 0;
            for (int dy : {-1,1}) for (int dx : {-1,1}) {
                const unsigned sides = unsigned(joins(0,dy)) + 2*unsigned(joins(dx,0));
                shape = 10*shape + sides + unsigned(sides == 3 && joins(dx,dy));
            }
            cell(i,j) = group*100000 + shape;
        }
    }
    return true;
}

bool World::solid_actor(const Event& event, const Page& page, bool for_event) const {
    // A non-through map event can reserve a cell against another event
    // even when its page has no sprite and allows the hero to walk onto it.
    const auto it = event_motion.find(event.id);
    if (it != event_motion.end() && it->second.page == size_t(&page-event.pages.data())) {
        const auto& state = it->second;
        if (state.through || (state.next < state.actions.size() &&
            state.actions[state.next].code == 21 && clock < state.actions[state.next].end)) return false;
        return for_event || page.chip >= 0 || !(state.graphic ? *state.graphic : page.graphic).empty();
    }
    return !(page.route.settings[4] & 8) && (for_event || page.chip >= 0 || !page.graphic.empty());
}

bool World::can_stand(Point p, bool include_events) const {
    if (!inside(place.map, p) || blocked(place.map, set, p) == 15) return false;
    if (!include_events) return true;
    for (const auto& event : place.map.events) {
        if (event.x != uint32_t(p.x) || event.y != uint32_t(p.y)) continue;
        if (const auto* page = active_page(event); page && solid_actor(event,*page)) return false;
    }
    return true;
}

bool World::can_move(Point from, Facing dir) const {
    auto to = adjacent(from, dir);
    auto reverse = Facing(10 - int(dir));
    const auto& m = place.map;
    if (!inside(m, from) || !inside(m, to)) return false;
    const auto from_block = tile_blocked(m, set, from, motion.remainder);
    const auto to_block = tile_blocked(m, set, to, motion.remainder);
    if (to_block == 15) return false;
    if (motion.remainder != Point{} && is_partial_quarter(m, set, from)) {
        const Point mid_half{from.x + to.x + motion.remainder.x, from.y + to.y + motion.remainder.y};
        if (!footprint_passable(m, set, mid_half)) return false;
    }
    for (const auto& event : m.events) {
        if (event.x != uint32_t(to.x) || event.y != uint32_t(to.y)) continue;
        if (const auto* page = active_page(event); page && solid_actor(event, *page)) return false;
    }
    return (!(from_block & edge(dir)) || from_block == 15) &&
           !(to_block & edge(reverse));
}

bool World::route_passable(Point from, Point to, std::optional<Facing> dir, const Event* self,
                           uint64_t at, bool* player_contact) const {
    const Point start{from.x/2,from.y/2}, finish{to.x/2,to.y/2};
    const Point from_rem{from.x % 2, from.y % 2}, to_rem{to.x % 2, to.y % 2};
    const auto& map = place.map;
    if (!inside(map,start) || !inside(map,finish)) return false;
    // Jumps test the landing tile without crossing a particular edge.
    if (!dir && tile_blocked(map, set, finish, to_rem) == 15) return false;
    if (dir && adjacent(from,*dir) == to) {
        if (!half_step_passable(map,set,from,*dir)) return false;
    } else if (dir && start != finish) {
        const auto start_block = tile_blocked(map, set, start, from_rem);
        const bool leave_blocked = (start_block & edge(*dir)) && !(self == nullptr && start_block == 15);
        if (leave_blocked || (tile_blocked(map, set, finish, to_rem) & edge(Facing(10-int(*dir))))) return false;
    }
    // The sprite interpolates from its old position, but a concurrent route
    // reserves its next cell as each step starts. Actions are time ordered.
    const auto occupied = [at](const Motion& route, Point current) {
        const auto first = route.actions.begin() + route.next;
        const auto after = std::upper_bound(first,route.actions.end(),at,
            [](uint64_t time, const RouteAction& action) { return time < action.at; });
        return after == first ? current : (after-1)->target;
    };

    const auto hero_occ = occupied(motion,player_half());
    if (self && !motion.through && (config.step_width == 1 ? overlaps(to, hero_occ) : to == hero_occ)) {
        if (player_contact) *player_contact = true;
        return false;
    }
    for (const auto& event : map.events) {
        if (&event == self) continue;
        const auto it = event_motion.find(event.id);
        const bool routed = it != event_motion.end();
        Point cell{2*int(event.x),2*int(event.y)};
        if (routed) {
            cell.x += it->second.remainder.x;
            cell.y += it->second.remainder.y;
        }
        if (!overlaps(cell, to) && (!routed || it->second.next >= it->second.actions.size())) continue;
        const auto* page = active_page(event);
        if (!page || !solid_actor(event,*page,self != nullptr)) continue;
        if (routed && it->second.page == size_t(page-event.pages.data()))
            cell = occupied(it->second,cell);
        if (overlaps(cell, to)) return false;
    }
    return true;
}

// Search in half-tile coordinates, using the same edge and occupancy checks
// as an ordinary stride. Re-evaluate after each step as obstacles can move.
std::optional<uint8_t> World::path_step(const Event& event, Point from, Point goal, int width) const {
    struct Node { Point pos; uint8_t first; };
    const auto& map = place.map;
    const auto index = [&](Point p) { return uint64_t(p.y) * (2ull * map.width) + p.x; };
    std::unordered_set<uint64_t> visited{index(from)};
    std::vector<Node> queue{{from,0}};
    constexpr size_t max_nodes = 4096;
    for (size_t i = 0; i < queue.size() && i < max_nodes; ++i) {
        const auto current = queue[i];
        for (uint8_t code = 0; code < 4; ++code) {
            const auto dir = Facing(2 + code * 2);
            auto to = adjacent(current.pos,dir);
            if (width == 2) to = adjacent(to,dir);
            if (uint32_t(to.x) >= map.width*2 || uint32_t(to.y) >= map.height*2 ||
                visited.contains(index(to)) || !route_passable(current.pos,to,dir,&event,clock)) continue;
            const auto first = i == 0 ? code : current.first;
            if (to == goal) return first;
            visited.insert(index(to));
            queue.push_back({to,first});
        }
    }
    return std::nullopt;
}

bool World::half_stride(Facing dir) const {
    // Sampled directions use the project's movement unit. Discrete commands
    // without a held direction retain their one-tile stride.
    return config.step_width == 1 && (held_keys & (1u << int(dir)));
}

bool World::can_half_step(Point from, Facing dir) const {
    const auto to = adjacent(from,dir);
    const auto& map = place.map;
    if (!half_step_passable(map,set,from,dir)) return false;
    for (const auto& e : map.events) {
        const auto* page = active_page(e);
        if (!page || !solid_actor(e,*page)) continue;
        const auto p = event_pose(e,page).half;
        if (overlaps(to,p)) return false;
    }
    return true;
}

int World::step_frames() const {
    const int rate = config.hero_speeds.at(motion.speed);
    const int units = half_stride(facing) ? 1 : 2;
    // Game.dat rates are quarter-pixels per frame.
    return rate > 0 ? (2 * units * config.tile_size + rate - 1) / rate : 5 * units;
}

bool World::player_moving() const {
    if (clock < step_end) return true;
    if (motion.next >= motion.actions.size()) return false;
    const auto& action = motion.actions[motion.next];
    return (action.code <= 7 || action.code == 21) && action.at <= clock && clock < action.end &&
           action.target != player_half();
}

bool World::step(Facing dir) {
    const bool route_hold = motion.repeat && motion.repeat_steps.size() == 1 &&
        motion.repeat_steps.front().code == 47;
    if (!can_walk() || motion.end > clock || route_hold) return false;
    // Parallel events poll the direction even when the requested step
    // meets a wall. Mode 1 suppresses movement but still allows polling.
    const int control = key_control.at(size_t(dir));
    if (continuous() && control < 2) feed_key(int(dir));
    if (control) return false;
    facing = dir;
    const auto from = player_half();
    const bool half = half_stride(dir);
    if (!(half ? can_half_step(from,dir) : can_move(player,dir))) {
        touch_event(adjacent(player,dir),std::nullopt);
        return false;
    }
    // Independent routes retain their endpoint until normal following resumes.
    auto next = adjacent(from,dir);
    if (!half) next = adjacent(next,dir);
    if (party_sync) {
        const int dx = next.x - from.x;
        const int dy = next.y - from.y;
        const int facing_code = dir == Facing::down ? 2 : dir == Facing::left ? 4
                              : dir == Facing::right ? 6 : 8;
        for (size_t i = 0; i < followers.size(); ++i) {
            if (followers[i].empty()) continue;
            auto& member = follower_motion[i];
            if (member.route.end > clock) continue;
            member.half.x += dx;
            member.half.y += dy;
            member.route.direction = facing_code;
        }
    } else if (following) {
        std::erase_if(follower_motion,[&](const auto& entry){
            const auto& route = entry.second.route;
            return !route.repeat && route.end <= clock;
        });
        trail.insert(trail.begin(),from);
        if (trail.size() > followers.size()+1) trail.resize(followers.size()+1);
    }
    player = {next.x/2,next.y/2};
    motion.remainder = {next.x%2,next.y%2};
    step_end = clock + uint64_t(step_frames()) * 1000;
    return true;
}

bool World::step_diagonal(Facing horizontal, Facing vertical) {
    if (config.move_directions != 8) return step(vertical) || step(horizontal);
    const bool route_hold = motion.repeat && motion.repeat_steps.size() == 1 &&
        motion.repeat_steps.front().code == 47;
    if (!can_walk() || motion.end > clock || route_hold) return false;
    const int h_ctrl = key_control.at(size_t(horizontal));
    const int v_ctrl = key_control.at(size_t(vertical));
    if (continuous()) {
        if (h_ctrl < 2) feed_key(int(horizontal));
        if (v_ctrl < 2) feed_key(int(vertical));
    }
    if (h_ctrl && v_ctrl) return false;
    if (h_ctrl) return step(vertical);
    if (v_ctrl) return step(horizontal);
    facing = vertical;
    const auto from = player_half();
    const bool half = config.step_width == 1 &&
                      ((held_keys & (1u << int(horizontal))) || (held_keys & (1u << int(vertical))));
    bool clear = false;
    Point next{};
    if (half) {
        const auto across = adjacent(from, horizontal);
        const auto vert_p = adjacent(from, vertical);
        next = adjacent(across, vertical);
        clear = can_half_step(from, horizontal) && can_half_step(from, vertical) &&
                can_half_step(across, vertical) && can_half_step(vert_p, horizontal);
    } else {
        const auto across = adjacent(player, horizontal);
        const auto vert_p = adjacent(player, vertical);
        clear = can_move(player, horizontal) && can_move(player, vertical) &&
                can_move(across, vertical) && can_move(vert_p, horizontal);
        next = adjacent(adjacent(adjacent(adjacent(from, horizontal), horizontal), vertical), vertical);
    }
    if (!clear) {
        // Wall-slide along an unobstructed cardinal axis if diagonal corner is blocked.
        if (half ? can_half_step(from, vertical) : can_move(player, vertical)) return step(vertical);
        if (half ? can_half_step(from, horizontal) : can_move(player, horizontal)) return step(horizontal);
        touch_event(adjacent(player, vertical), std::nullopt);
        return false;
    }
    if (party_sync) {
        const int dx = next.x - from.x;
        const int dy = next.y - from.y;
        const int facing_code = vertical == Facing::down ? 2 : 8;
        for (size_t i = 0; i < followers.size(); ++i) {
            if (followers[i].empty()) continue;
            auto& member = follower_motion[i];
            if (member.route.end > clock) continue;
            member.half.x += dx;
            member.half.y += dy;
            member.route.direction = facing_code;
        }
    } else if (following) {
        std::erase_if(follower_motion,[&](const auto& entry){
            const auto& route = entry.second.route;
            return !route.repeat && route.end <= clock;
        });
        trail.insert(trail.begin(),from);
        if (trail.size() > followers.size()+1) trail.resize(followers.size()+1);
    }
    player = {next.x/2,next.y/2};
    motion.remainder = {next.x%2,next.y%2};
    step_end = clock + uint64_t(step_frames()) * 1000;
    return true;
}

void World::dismiss() {
    shop_result = -1;
    wake = 0;
    key_wait.reset();
    pictures.clear();
    frames.clear();
    speaker.clear();
    message.clear();
    message_centered = false;
    options.clear();
    selection = 0;
    unsupported = 0;
    route_issue.reset();
}

void World::trigger(const Event& event) {
    dismiss();
    check_automatic = true;
    speaker = event.name;
    event_id = event.id;
    frames.push_back({active_page(event)->commands, 0, 0});
    resume();
}

void World::update(uint64_t milliseconds) {
    if (stopped()) return;
    if (continuous()) {
        if (milliseconds < host_epoch) return;
        const auto elapsed = (milliseconds - host_epoch) * 60 / 1000;
        if (elapsed > 100000000) throw std::runtime_error("Session time outside limits");
        advance_title(epoch_frame - choice_frame + int(elapsed));
        return;
    }
    clock = milliseconds * 60;
    effects.now = clock;
    advance_route();
    if (!unsupported) {
        unsigned budget = 500000;
        poll_pointer_key_wait(budget);
    }
    if (!unsupported && wake && clock >= wake) {
        // Keep fractional frame time across waits, but never replay a backlog
        // of sounds after the window has been suspended.
        const auto current = clock;
        if (clock - wake < 1000) clock = wake;
        wake = 0;
        resume();
        clock = current;
    }
    if (!unsupported && !talking() && (check_automatic || reserved_common || !reserved_events.empty())) {
        unsigned budget = 500000;
        run_commands(budget);
    }
}

void World::resume() {
    message.clear();
    message_centered = false;
    if (unsupported) return dismiss();
    if (!options.empty()) {
        sys[20] = int(selection);
        sys[7] = 0;
        const int indent = frames.back().indent + 1;
        frames.push_back({std::move(options.at(selection).commands), 0, indent});
        options.clear();
        cancel_option.reset();
        selection = 0;
    }
    unsigned budget = 500000;
    run_commands(budget);
}

bool World::start_automatic_event() {
    automatic_map_pending = false;
    if (reserved_common) {
        const auto id = *reserved_common;
        reserved_common.reset();
        auto found = std::find_if(db.common.begin(), db.common.end(),
                                  [id](const Common& c) { return c.id == id; });
        if (found != db.common.end()) {
            Call call;
            call.id = found->id;
            speaker = found->name;
            frames.push_back({found->program, 0, 0, call});
            check_automatic = true;
            return true;
        }
    }
    while (!reserved_events.empty()) {
        const auto id = reserved_events.front();
        reserved_events.erase(reserved_events.begin());
        auto found = std::find_if(place.map.events.begin(), place.map.events.end(),
                                  [id](const Event& e) { return e.id == id; });
        if (found != place.map.events.end()) {
            if (const auto* page = active_page(*found)) {
                event_id = found->id;
                speaker = found->name;
                frames.push_back({page->commands, 0, 0});
                check_automatic = true;
                return true;
            }
        }
    }
    if (!check_automatic) return false;
    // Conditional auto-start common events (low nibble == 1) run in the
    // foreground whenever their condition becomes true.
    for (const auto& event : db.common) {
        if ((event.trigger & 15) != 1) continue;
        if (!common_condition_met(event)) continue;
        Call call;
        call.id = event.id;
        speaker = event.name;
        frames.push_back({event.program, 0, 0, call});
        check_automatic = true;
        return true;
    }
    // WOLF map autoruns repeat while their start condition remains true.
    // A save dialog or ordinary event may deliberately finish and rely on its
    // map's autorun to rebuild the menu. Do not mark that page permanently
    // consumed. Schedule the same page at most once per logical frame; a
    // page switch can still run immediately, and erased pages never restart.
    // Preserve the separate title inspector's one-shot discovery behavior.
    const Event* next = nullptr;
    const Page* selected = nullptr;
    bool deferred = false;
    for (const auto& event : place.map.events) {
        const auto* page = active_page(event);
        if (!page || page->trigger != 1) {
            automatic_pages.erase(event.id);
            automatic_map_ticks.erase(event.id);
            continue;
        }
        const size_t index = size_t(page - event.pages.data());
        if (title_scene) {
            auto prior = automatic_pages.find(event.id);
            if (prior != automatic_pages.end() && prior->second == index) continue;
        } else {
            auto prior = automatic_map_ticks.find(event.id);
            if (prior != automatic_map_ticks.end() && prior->second == std::pair{index,clock/1000}) {
                deferred = true;
                continue;
            }
        }
        if (!next) {
            next = &event;
            selected = page;
            if (title_scene) automatic_pages[event.id] = index;
            else automatic_map_ticks[event.id] = {index,clock/1000};
        }
    }
    automatic_map_pending = !next && deferred;
    check_automatic = next != nullptr || deferred;
    if (!next) return false;
    event_id = next->id;
    speaker = next->name;
    frames.push_back({selected->commands,0,0});
    return true;
}

bool World::apply_transfer(const Args& a, std::optional<PlayerTransfer>& player_transfer) {
    // Newer maps can append a sixth field. Only its default is known.
    const int flags = a.size() >= 5 ? a[4] : 0;
    if (a.size() < 4 || a.size() > 6 ||
        (a.size() == 6 && a[5] != 0)) {
        return false;
    }
    int who = a[0], tx = 0, ty = 0, map_id = -1;
    try {
        if (a[0] >= 1000000) who = value(a[0]);
        tx = value(a[1]);
        ty = value(a[2]);
        if (who == -1)
            map_id = a[3] == -1 ? place.map_id : value(a[3]);
    } catch (const std::invalid_argument&) {
        return false;
    }
    if (who != -1) {
        // For a map event the destination is local to this map. -2
        // denotes the executing event. This does not reset the camera.
        if (who < -2) return false;
        const auto id = who == -2 ? event_id : uint32_t(who);
        auto& events = place.map.events;
        auto found = std::find_if(events.begin(), events.end(),
                                  [id](const auto& e){ return e.id == id; });
        const bool precise = (flags & 1) != 0;
        const int transition_opt = flags >> 4;
        const uint32_t units = precise ? 2 : 1;
        const auto x = uint32_t(tx), y = uint32_t(ty);
        if ((flags & 0x0e) != 0 ||
            transition_opt < -1 || transition_opt > 3 ||
            x >= place.map.width*units || y >= place.map.height*units) {
            return false;
        }
        // An explicit event ID can outlive its target in an edited map.
        // A missing self-reference is still an invalid execution context.
        if (found == events.end()) return who >= 0;
        event_motion.erase(id);
        found->x = x/units;
        found->y = y/units;
        if (precise && ((x|y)&1)) {
            auto state = initial_motion(*found,active_page(*found));
            state.remainder = {int(x%2),int(y%2)};
            event_motion.emplace(id,std::move(state));
        }
        return true;
    }
    // Bit 0 selects half-tile precision; upper signed nibble (flags >> 4)
    // encodes the transfer transition option (-1 = none, 0..3 = standard modes).
    const int transition_opt = flags >> 4;
    if ((flags & 0x0e) != 0 || transition_opt < -1 || transition_opt > 3) {
        return false;
    }
    if (tx < 0 || ty < 0 || map_id < 0) {
        return false;
    }
    player_transfer = PlayerTransfer{tx, ty, map_id, flags};
    return true;
}

bool World::transfer_player(PlayerTransfer target) {
    const auto [tx, ty, map_id, flags] = target;
    const bool precise = (flags & 1) != 0;
    const int tile_x = precise ? tx / 2 : tx;
    const int tile_y = precise ? ty / 2 : ty;
    auto next = transfer(data, {-1, tile_x, tile_y, map_id});
    if (precise && (uint32_t(tx) >= next.map.width * 2 || uint32_t(ty) >= next.map.height * 2)) {
        return false;
    }
    if (!on_map() || next.map.tileset != place.map.tileset)
        set = read_tileset(data, next.map.tileset);
    const bool changed_map = !on_map() || place.map_id != next.map_id;
    if (changed_map) {
        // A caller can resume through nested common events and waits
        // on several maps before its original event page returns.
        if (!frames.empty() && frames.front().origin_map.empty())
            frames.front().origin_map = place.name;
        erased_events.clear();
        legacy_page_tick.reset();
        set.overrides.clear();
    } else if (on_map() && next.map.width == place.map.width &&
               next.map.height == place.map.height && next.map.layers == place.map.layers &&
               next.map.tileset == place.map.tileset) {
        // Opcode 242 edits belong to the current map visit, like
        // erased events and tile properties. Their authoring page
        // may already have erased itself before this reposition.
        next.map.tiles = std::move(place.map.tiles);
    }
    place = std::move(next);
    title_scene = false;
    holding_black = false;
    // Same-map reposition must not restart a parallel page before it
    // executes the commands after the transfer (often a self-switch).
    if (changed_map) map_tasks.clear();
    reserved_events.clear();
    scroll.reset();
    motion.actions.clear();
    motion.repeat = false;
    motion.repeat_steps.clear();
    motion.repeat_flags = 0;
    motion.pending_steps.clear();
    motion.pending_flags = 0;
    motion.next = 0;
    motion.end = 0;
    step_end = 0;
    motion.remainder = precise ? Point{tx % 2, ty % 2} : Point{};
    gather_followers();
    event_motion.clear();
    // A map transfer clears local effects, but screen colour persists
    // until the script changes it (often after the next map's setup).
    const auto tone = effects.screen_tone();
    effects = {};
    effects.tone_from = effects.tone_to = tone;
    effects.now = clock;
    player = {int(place.x), int(place.y)};
    // Finish the caller, including any outstanding common-event returns,
    // before starting the destination's automatic page.
    automatic_pages.clear();
    automatic_map_ticks.clear();
    automatic_map_pending = false;
    check_automatic = true;
    return true;
}

void World::run_commands(unsigned& budget, Parallel* task) {
    if (text_input) return;
    capture_legacy_pages();
    struct ParallelGuard {
        bool& slot;
        bool prev;
        ~ParallelGuard() { slot = prev; }
    } parallel_guard{executing_parallel, executing_parallel};
    executing_parallel = task != nullptr;
    while (!frames.empty() || (!task && start_automatic_event())) {
        capture_legacy_pages();
        auto& frame = frames.back();
        if (frame.pc == frame.program.size() || !frame.program[frame.pc].opcode) {
            if (frame.repeats == -1 || frame.repeats > 1) {
                if (!budget) {
                    unsupported = frame.repeats == -1 ? 170 : 179;
                    return;
                }
                --budget;
                if (frame.repeats > 1) --frame.repeats;
                frame.pc = 0;
                continue;
            }
            finish_frame();
            continue;
        }
        const auto& cmd = frame.program[frame.pc];
        uint32_t owner=event_id;
        for(auto it=frames.rbegin();it!=frames.rend();++it){
            if(it->caller_event) break;
            if(it->call){owner=it->call->id;break;}
        }
        last_command={owner,cmd.opcode,cmd.source_index.value_or(frame.pc)};
        const bool block_opcode = cmd.opcode == 102 || cmd.opcode == 111 ||
            cmd.opcode == 112 || cmd.opcode == 170 || cmd.opcode == 179 ||
            cmd.opcode == 401 || cmd.opcode == 402 || cmd.opcode == 420 || cmd.opcode == 421 ||
            cmd.opcode == 498 || cmd.opcode == 499;
        // Some older event data leaves ordinary commands at a deeper
        // indentation after a block closes; Game.exe still executes them.
        const bool deeper_plain = cmd.indent > frame.indent && !block_opcode;
        if (!budget || frames.size() > max_frames || cmd.indent < frame.indent ||
            (cmd.indent > frame.indent && !deeper_plain)) {
            unsupported = cmd.opcode;
            return;
        }
        if (task && (cmd.opcode == 101 || cmd.opcode == 102)) {
            if (foreground_busy || !message.empty() || !options.empty()) {
                // Foreground dialogue/choice is active; yield until it clears.
                wake = clock + 1000;
                return;
            }
        }
        --budget;
        if (cmd.opcode == 102) {
            cancel_mode = cmd.args.empty() ? 1 : ((cmd.args[0] >> 4) & 15);
            Choice cancel_branch;
            options = read_choices(frame.program, frame.pc, &cancel_branch);
            cancel_option = std::move(cancel_branch);
            selection = size_t(std::clamp(sys[7], 0, int(options.size()) - 1));
            try {
                begin_choices();
                for (auto& option : options) format_choice(option);
            } catch (const std::invalid_argument&) {
                options.clear();
                cancel_option.reset();
                unsupported = cmd.opcode;
            }
            return;
        }
        ++frame.pc;
        const auto opcode = cmd.opcode;
        if (opcode == 101) {
            try {
                if (!cmd.texts.empty()) show_message(cmd.texts.front());
            } catch (const std::invalid_argument&) {
                unsupported = opcode;
                return;
            }
            if (!message.empty()) return;
            continue;
        }
        if (opcode == 174 || opcode == 175) {
            if (!cmd.args.empty() || !cmd.texts.empty() || cmd.route) {
                unsupported = opcode;
                return;
            }
            title_requested = opcode == 174;
            quit_requested = opcode == 175;
            dismiss();
            return;
        }
        if (opcode == 220) {
            // Saving reads a snapshot. Loading would invalidate the active
            // parallel task and its borrowed stack in run_parallel.
            if ((task && (cmd.args.empty() || cmd.args[0] != 0)) || !game_save(cmd)) {
                unsupported = opcode;
                return;
            }
            continue;
        }
        if (opcode == 130) {
            // Resolve all operands in the caller's variable scope, but only
            // replace the map after the parallel task has returned its stack.
            std::optional<PlayerTransfer> pending;
            if (!apply_transfer(cmd.args, pending)) {
                unsupported = opcode;
                return;
            }
            if (pending && task) {
                pending_transfer = pending;
                return;
            }
            if (pending && !transfer_player(*pending)) {
                unsupported = opcode;
                return;
            }
            continue;
        }
        if (!execute(cmd)) {
            unsupported = opcode;
            return;
        }
        // A non-skippable route can move its deadline while retrying a
        // blocked step. Recheck the wait in its own interpreter on wake.
        if (opcode == 202 && wake) --frame.pc;
        if (waiting() || shopping()) return;
    }
    if (!task) dismiss();
}

void World::arrive(Point from) {
    arrive_half({2*from.x+motion.remainder.x,2*from.y+motion.remainder.y});
}

void World::arrive_half(Point from_half) {
    touch_event(player,from_half);
}

void World::touch_event(Point target, std::optional<Point> from) {
    if (stopped()) return;
    if (talking()) return; // do not replace the blocking interpreter during 230
    if (!inside(place.map,target)) return;
    const Event* exact_area_event = nullptr;
    const Event* range_event = nullptr;
    const Event* floor_event = nullptr;
    const Point target_half{2*target.x + motion.remainder.x, 2*target.y + motion.remainder.y};
    for (auto it = place.map.events.rbegin(); it != place.map.events.rend(); ++it) {
        const auto& e = *it;
        const auto* active = active_page(e);
        if (!active || (active->trigger != 3 && active->trigger != 4)) continue;
        const auto& page = *active;
        const auto half = event_pose(e,page).half;
        const int height = (page.route.settings[4] & 0x20) ? 1 : 0;
        auto covers = [&](Point p, Point offset) {
            const int py = 2*p.y + offset.y;
            return std::abs(2*p.x + offset.x - half.x) <= page.range_x + (from ? 0 : 1) &&
                   py >= half.y - page.range_y - height && py <= half.y + page.range_y;
        };
        if (from) {
            // Forced half-steps can leave a persistent offset during full-tile
            // walking. Keep precise contacts first (preferring exact-anchor
            // events over wide range_x/range_y zones), then try the occupied
            // tile for grid-aligned floor events. Never widen a blocked attempt.
            const bool precise = covers(target,motion.remainder);
            const bool through = !solid_actor(e,page);
            const bool shifted = half.x % 2 || half.y % 2;
            const bool grid = motion.remainder != Point{} && !shifted && through;
            // The inverse also occurs: an event route can leave a through
            // floor trigger half-shifted while the player stays grid-aligned.
            const bool shifted_floor = motion.remainder == Point{} && shifted && through;
            const Point event_tile{half.x/2,half.y/2};
            if (!precise && !(grid && covers(target,{})) &&
                !(shifted_floor && target == event_tile)) continue;
            const Point old{from->x/2,from->y/2};
            const Point old_rem{from->x%2,from->y%2};
            if (page.trigger == 4 && (covers(old,old_rem) ||
                                     (grid && covers(old,{})) ||
                                     (shifted_floor && old == event_tile))) continue;
            if (precise) {
                if (half == target_half) {
                    // A point trigger can be enabled by a wider zone at
                    // the same anchor. Preserve reverse map order within
                    // each group, but let the precise point run first.
                    if (!page.range_x && !page.range_y) return trigger(e);
                    if (!exact_area_event) exact_area_event = &e;
                    continue;
                }
                if (!range_event) range_event = &e;
            } else if (!floor_event) floor_event = &e;
        } else {
            if (!covers(target,motion.remainder)) continue;
            // A through event on a wall or blocked edge can be touched from
            // the front. A passable floor trigger must wait for entry.
            const Point tile{int(e.x),int(e.y)};
            if (solid_actor(e,page) || tile == target ||
                (inside(place.map,tile) && blocked(place.map,set,tile) == 15)) {
                if (half == target_half) {
                    // A point trigger can be enabled by a wider zone at
                    // the same anchor. Preserve reverse map order within
                    // each group, but let the precise point run first.
                    if (!page.range_x && !page.range_y) return trigger(e);
                    if (!exact_area_event) exact_area_event = &e;
                    continue;
                }
                if (!range_event) range_event = &e;
            }
        }
    }
    if (exact_area_event) return trigger(*exact_area_event);
    if (range_event) return trigger(*range_event);
    if (floor_event) trigger(*floor_event);
}

void World::cancel_choice() {
    if (options.empty() || unsupported) return;
    if (cancel_mode == 1) return; // cannot cancel
    if (cancel_mode == 0) {
        sys[20] = -1;
        sys[7] = 0;
        const int indent = frames.back().indent + 1;
        if (cancel_option && !cancel_option->commands.empty())
            frames.push_back({std::move(cancel_option->commands), 0, indent});
        cancel_option.reset();
        options.clear();
        selection = 0;
        resume();
        return;
    }
    if (cancel_mode >= 2 && size_t(cancel_mode - 2) < options.size()) {
        selection = size_t(cancel_mode - 2);
        cancel_option.reset();
        interact();
    }
}

void World::interact() {
    if (stopped()) return;
    if (continuous() && unsupported) return;
    if (awaiting_key()) return press(10);
    if (waiting()) return;
    if (!talking() && key_control[10]) {
        if (continuous() && key_control[10] == 1) feed_key(10);
        return;
    }
    struct ClearInput { int& key; ~ClearInput() { key = 0; } } clear{input_key};
    input_key = 10;
    if (shopping()) {
        auto* dest = variable(shop_result);
        if (!dest) return dismiss();
        if (selection + 1 == options.size()) *dest = -100;
        else {
            const auto& entry = db.state.at(19).numbers.at(selection);
            if (!entry.at(1) || entry.at(2) > money()) return;
            db.state.at(18).numbers.at(61).at(0) = int(selection);
            *dest = int(selection);
        }
        shop_result = -1;
        options.clear();
        selection = 0;
    }
    if (talking()) return resume();
    if (continuous()) feed_key(10);
    auto action_at = [&](Point cell, bool front, bool allow_empty = true, bool exact = false) -> const Event* {
        const int x = 2*cell.x + motion.remainder.x, y = 2*cell.y + motion.remainder.y;
        const Event* empty = nullptr;
        const Event* extended = nullptr;
        for (const auto& event : place.map.events) {
            const auto* page = active_page(event);
            if (!page || page->trigger != 0) continue;
            const auto pos = event_pose(event,page).half;
            if (exact && (pos.x != x || pos.y != y)) continue;
            // The page's vertical footprint extends up from its feet.
            // Keep the symmetric interaction expansion separate.
            const int height = (page->route.settings[4] & 0x20) ? 1 : 0;
            if (std::abs(pos.x-x) > page->range_x + int(front) ||
                y < pos.y - page->range_y - height || y > pos.y + page->range_y + (front ? height : 0)) continue;
            // Keep map order within each group. The extra half-step below
            // a page is only a fallback when no ordinary action is in reach.
            if (page->commands.empty() ||
                (page->commands.size() == 1 && page->commands.front().opcode == 0)) {
                if (!empty) empty = &event;
                continue;
            }
            if (y <= pos.y + page->range_y) return &event;
            if (!extended) extended = &event;
        }
        if (extended) return extended;
        return allow_empty ? empty : nullptr;
    };
    const auto target = adjacent(player, facing);
    // An explicit action on the exact facing tile has priority over an
    // overlapping action underfoot. A range-only or extended half-cell
    // match retains the legacy fallback order, so floor actions still work.
    if (auto direct = action_at(target,true,false,true)) {
        if (const auto* dp = active_page(*direct); dp && solid_actor(*direct, *dp))
            return trigger(*direct);
    }
    if (auto here = action_at(player,false,false)) return trigger(*here);
    auto e = action_at(target,true,false);
    if (!e && inside(place.map, target)) {
        const auto& m = place.map;
        for (uint32_t l = 0; l < m.layers; ++l) {
            if (set.properties(m.tile(target.x, target.y, l)) & 0x80) {
                e = action_at(adjacent(target, facing),true,false);
                break;
            }
        }
    }
    if (!e) e = action_at(player,false,true);
    if (!e) e = action_at(target,true,true);
    if (e) trigger(*e);
}

} // namespace wolf
