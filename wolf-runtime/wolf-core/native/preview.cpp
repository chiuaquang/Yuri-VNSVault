#define SDL_MAIN_HANDLED
#include <SDL3/SDL.h>
#include <SDL3/SDL_main.h>
#include <SDL3_ttf/SDL_ttf.h>
#include "scene.hpp"
#include "audio.hpp"
#include "desktop_data.hpp"

#include <algorithm>
#include <cmath>
#include <iostream>
#include <memory>
#include <source_location>
#include <stdexcept>
#include <utility>

namespace {
// Input spacing for the desktop playback and smoke fixtures.
constexpr uint64_t playback_interval_ms = 160;
namespace fs = std::filesystem;
using namespace wolf;

constexpr SDL_Color ink{238, 243, 248, 255}, muted{165, 183, 203, 255};
constexpr SDL_Color bg{14, 23, 33, 255}, panel{25, 39, 54, 255};
constexpr SDL_Color mint{110, 227, 190, 255}, gold{255, 193, 100, 255};
constexpr SDL_FRect viewport{28, 78, 640, 480};

void check(bool ok) {
    if (!ok) throw std::runtime_error(SDL_GetError());
}

template<auto release, class T>
auto own(T* p) {
    check(p != nullptr);
    return std::unique_ptr<T, decltype(release)>(p, release);
}

auto font(float size) {
    const char* file = SDL_getenv("WOLF_FONT");
    if (!file) file = "C:/Windows/Fonts/msyh.ttc";
    return own<TTF_CloseFont>(TTF_OpenFont(file, size));
}

auto font_file(const fs::path& file, float size) {
    return own<TTF_CloseFont>(TTF_OpenFont(utf8(file).c_str(), size));
}

auto render_caption(TTF_Font* fallback, const std::array<TTF_Font*,4>& fonts,
                    const TitlePicture& picture, const fs::path& data,
                    std::map<int, std::shared_ptr<SDL_Surface>>& icons) {
    int width = std::max(1,picture.caption_width);
    const int height = std::max(1,picture.caption_height);
    auto face_for = [&](int font) {
        auto* face = fonts[size_t(std::clamp(font,0,3))];
        return face ? face : fallback;
    };
    std::vector<int> widths, advances;
    for (const auto& row : picture.rows_text) {
        int total = 0;
        for (const auto& run : row.runs) {
            auto* face = face_for(run.font);
            int w = row.size, h = 0;
            if (run.icon < 0) {
                check(TTF_SetFontSize(face,float(row.size)));
                check(TTF_GetStringSize(face,run.text.data(),run.text.size(),&w,&h));
                if (w > 16384 || int64_t(w)*h > 4*1024*1024)
                    throw std::runtime_error("Caption line exceeds texture limit");
                const int letters = int(std::count_if(run.text.begin(),run.text.end(),
                    [](unsigned char c) { return (c & 0xc0) != 0x80; }));
                // Approximate tracking by fitting the rendered line to its adjusted width.
                w = std::max(0,w + std::max(letters-1,0)*row.spacing);
            }
            advances.push_back(w);
            total += w;
        }
        widths.push_back(total);
        width = std::max(width,total+row.x);
    }
    if (width > 8192 || height > 8192 || int64_t(width)*height > 2*1024*1024)
        throw std::runtime_error("Caption exceeds texture limit");
    auto surface = own<SDL_DestroySurface>(SDL_CreateSurface(width,height,SDL_PIXELFORMAT_RGBA32));
    check(SDL_ClearSurface(surface.get(),0,0,0,0));
    size_t part = 0;
    for (size_t i = 0; i < widths.size(); ++i) {
        const auto& row = picture.rows_text[i];
        const auto render = row.smooth ? TTF_RenderText_Blended : TTF_RenderText_Solid;
        const SDL_Color color{Uint8(row.color>>16),Uint8(row.color>>8),Uint8(row.color),255};
        int x = row.x + (width-widths[i])*row.align/2;
        for (const auto& run : row.runs) {
            SDL_Rect dest{x,row.y,advances[part++],row.size};
            x += dest.w;
            if (!dest.w) continue;
            if (run.icon >= 0) {
                auto [it, added] = icons.try_emplace(run.icon);
                if (added) {
                    try {
                        auto* raw = SDL_LoadPNG(utf8(icon_asset(data,run.icon)).c_str());
                        if (!raw) throw std::runtime_error(SDL_GetError());
                        it->second.reset(raw, SDL_DestroySurface);
                    } catch (const std::exception& e) {
                        SDL_LogWarn(SDL_LOG_CATEGORY_APPLICATION,"Icon %d: %s",run.icon,e.what());
                    }
                }
                if (it->second)
                    check(SDL_BlitSurfaceScaled(it->second.get(),nullptr,surface.get(),&dest,SDL_SCALEMODE_NEAREST));
            } else {
                auto* face = face_for(run.font);
                check(TTF_SetFontSize(face,float(row.size)));
                auto glyph = own<SDL_DestroySurface>(render(face,run.text.data(),run.text.size(),color));
                dest.y += (row.size-glyph->h)/2;
                dest.h = glyph->h;
                check(SDL_BlitSurfaceScaled(glyph.get(),nullptr,surface.get(),&dest,SDL_SCALEMODE_NEAREST));
            }
        }
    }
    return surface;
}

auto load_title(SDL_Renderer* renderer, const fs::path& path, bool multiply = false) {
    auto image = load_image_surface(path);
    if (multiply) {
        image = own<SDL_DestroySurface>(SDL_ConvertSurface(image.get(),SDL_PIXELFORMAT_RGBA32));
        check(SDL_PremultiplySurfaceAlpha(image.get(),false));
    }
    auto texture = own<SDL_DestroyTexture>(SDL_CreateTextureFromSurface(renderer, image.get()));
    check(SDL_SetTextureScaleMode(texture.get(), SDL_SCALEMODE_NEAREST));
    return texture;
}

class Preview {
    SDL_Renderer* renderer;
    fs::path data;
    Title title;
    decltype(font(16)) normal = font(17), small = font(15), heading = font(23);
    std::unique_ptr<SDL_Texture, decltype(&SDL_DestroyTexture)> image;
    std::optional<Branch> branch;
    std::optional<World> opening;
    std::unique_ptr<World> menu;
    uint64_t chosen_at = 0;
    std::map<std::string, decltype(image)> layers;
    std::map<int, std::shared_ptr<SDL_Surface>> icons;
    std::optional<Scene> scene;
    Audio audio;
    bool quest_preview = false, static_test = false;
    decltype(font(16)) caption = font(24);
    decltype(font(16)) picture_font = font(16);
    std::vector<decltype(font(16))> caption_fonts;
    uint64_t now = 0, title_start = 0;
    size_t title_sound = 0;
    size_t selected = title.selection, position = 0;
    std::string hover;
    std::string input_buffer;
    bool text_input_active = false;
    bool title_redraw = false;
    bool exploring() const { return scene && position >= branch->messages.size(); }
    World* text_target() {
        if (opening && !opening->unsupported && opening->awaiting_text()) return &*opening;
        if (exploring() && !scene->world.unsupported && scene->world.awaiting_text()) return &scene->world;
        return nullptr;
    }

    void color(SDL_Color c) {
        check(SDL_SetRenderDrawColor(renderer, c.r, c.g, c.b, c.a));
    }
    void fill(SDL_FRect rect, SDL_Color c) {
        color(c);
        check(SDL_RenderFillRect(renderer, &rect));
    }
    void text(float x, float y, const std::string& s, SDL_Color c,
              TTF_Font* face, int wrap = 0) {
        if (s.empty()) return;
        auto surface = own<SDL_DestroySurface>(
            TTF_RenderText_Blended_Wrapped(face, s.data(), s.size(), c, wrap));
        auto texture = own<SDL_DestroyTexture>(SDL_CreateTextureFromSurface(renderer, surface.get()));
        SDL_FRect dest{x, y, float(surface->w), float(surface->h)};
        check(SDL_RenderTexture(renderer, texture.get(), nullptr, &dest));
    }
    static SDL_FRect menu_button(size_t i) {
        return {718, 190 + float(i) * 57, 278, 47};
    }
    static constexpr SDL_FRect next_button{718, 486, 278, 48};
    static constexpr size_t page_size = 6;
    static constexpr SDL_FRect prev_page{848, 143, 68, 35}, next_page{928, 143, 68, 35};

    void button(SDL_FRect r, const std::string& label, bool active) {
        fill(r, active ? mint : bg);
        auto* face = label.size() > 39 ? small.get() : normal.get();
        text(r.x + 12, r.y + (label.size() > 45 ? 2 : 11), label, active ? bg : ink, face, 230);
        if (active) text(r.x + r.w - 36, r.y + 10, "→", bg, normal.get());
    }
    void play_sounds() {
        auto& sounds = scene->world.sounds;
        for (const auto& effect : sounds) {
            try {
                if (scene->world.continuous()) audio.play_stream(data, effect);
                else audio.play(data, effect);
            } catch (const std::exception& ex) {
                SDL_Log("Sound playback failed: %s", ex.what());
            }
        }
        sounds.clear();
    }
    void restart_title(World& vm) {
        auto next = std::move(vm).restart_title();
        if (next.choices.size() > 6) throw std::runtime_error("Too many choices for preview");
        image = load_title(renderer, next.image);
        title = std::move(next);
        selected = title.selection;
        back();
        title_redraw = true;
    }
    void advance_opening(int key = 0) {
        opening->advance_title(int((now - chosen_at)*60/1000), key);
        if (opening->title_requested) return restart_title(*opening);
        for (const auto& cue : opening->sounds) audio.play_stream(data, cue);
        opening->sounds.clear();
        if (opening->on_map()) {
            opening->attach_clock(now);
            scene.emplace(renderer, std::move(*opening));
            opening.reset();
            return;
        }
        if (!opening->talking() && !opening->live_title() && !opening->unsupported &&
            !opening->quit_requested) {
            opening.reset();
            branch.reset();
        }
    }

    void draw_layers(const World& vm) {
        if (!vm.on_map()) fill(viewport, {0,0,0,255});
        const SDL_Rect area{int(viewport.x), int(viewport.y), int(viewport.w), int(viewport.h)};
        check(SDL_SetRenderClipRect(renderer, &area));
        const float sx = viewport.w / title.startup.width;
        const float sy = viewport.h / title.startup.height;
        const auto tone = vm.on_map() ? std::array<int,3>{100,100,100} : vm.title_tone();
        for (const auto& p : vm.layers()) {
            const auto pose=p.pose(vm.title_frame());
            const auto opacity = Uint8(p.alpha(vm.title_frame()));
            if (!opacity || pose.sx <= 0 || pose.sy <= 0 || p.empty_shape()) continue;
            decltype(image) label{nullptr,SDL_DestroyTexture};
            SDL_Texture* texture;
            if (!p.file.empty() && p.window_width > 0 && p.file.front() == '<') {
                const auto proc = parse_procedural_window(p.file);
                if (proc.kind == ProceduralWindow::Kind::none) continue;
                const auto key = "proc:" + p.file + ":" + std::to_string(p.window_width) + "x" +
                                 std::to_string(p.window_height);
                if (!layers.contains(key)) {
                    if (layers.size() >= 16) layers.clear();
                    auto surf = own<SDL_DestroySurface>(
                        SDL_CreateSurface(p.window_width, p.window_height, SDL_PIXELFORMAT_RGBA32));
                    auto* dst = static_cast<uint8_t*>(surf->pixels);
                    for (int y = 0; y < p.window_height; ++y) {
                        auto* row = dst + size_t(y) * surf->pitch;
                        for (int x = 0; x < p.window_width; ++x) {
                            if (proc.kind == ProceduralWindow::Kind::frame) {
                                const bool border = x == 0 || y == 0 ||
                                                    x == p.window_width - 1 || y == p.window_height - 1;
                                row[x * 4 + 0] = row[x * 4 + 1] = row[x * 4 + 2] = 255;
                                row[x * 4 + 3] = border ? 255 : 0;
                            } else if (proc.kind == ProceduralWindow::Kind::line) {
                                bool on = true;
                                if (p.window_width > 1 && p.window_height > 1) {
                                    const int expect = int(int64_t(x) * (p.window_height - 1) / (p.window_width - 1));
                                    on = std::abs(y - expect) <= 1;
                                }
                                row[x * 4 + 0] = row[x * 4 + 1] = row[x * 4 + 2] = 255;
                                row[x * 4 + 3] = on ? 255 : 0;
                            } else if (proc.kind == ProceduralWindow::Kind::circle ||
                                       proc.kind == ProceduralWindow::Kind::circle_frame) {
                                const float rx = std::max(0.5f, float(p.window_width) * 0.5f);
                                const float ry = std::max(0.5f, float(p.window_height) * 0.5f);
                                const float dx = (float(x) + 0.5f - rx) / rx;
                                const float dy = (float(y) + 0.5f - ry) / ry;
                                const float r2 = dx * dx + dy * dy;
                                const bool inside = r2 <= 1.0f &&
                                    (proc.kind == ProceduralWindow::Kind::circle ||
                                     r2 >= std::pow(1.0f - 1.5f / std::min(rx, ry), 2.0f));
                                row[x * 4 + 0] = row[x * 4 + 1] = row[x * 4 + 2] = 255;
                                row[x * 4 + 3] = inside ? 255 : 0;
                            } else if (proc.kind == ProceduralWindow::Kind::tri_up ||
                                       proc.kind == ProceduralWindow::Kind::tri_down ||
                                       proc.kind == ProceduralWindow::Kind::tri_left ||
                                       proc.kind == ProceduralWindow::Kind::tri_right) {
                                const float nx = (float(x) + 0.5f) / float(p.window_width);
                                const float ny = (float(y) + 0.5f) / float(p.window_height);
                                const bool inside =
                                    proc.kind == ProceduralWindow::Kind::tri_right ? std::abs(ny - 0.5f) <= 0.5f * (1.0f - nx)
                                  : proc.kind == ProceduralWindow::Kind::tri_left  ? std::abs(ny - 0.5f) <= 0.5f * nx
                                  : proc.kind == ProceduralWindow::Kind::tri_up    ? std::abs(nx - 0.5f) <= 0.5f * ny
                                                                                   : std::abs(nx - 0.5f) <= 0.5f * (1.0f - ny);
                                row[x * 4 + 0] = row[x * 4 + 1] = row[x * 4 + 2] = 255;
                                row[x * 4 + 3] = inside ? 255 : 0;
                            } else if (proc.kind == ProceduralWindow::Kind::grad_x ||
                                       proc.kind == ProceduralWindow::Kind::grad_y) {
                                const bool horiz = proc.kind == ProceduralWindow::Kind::grad_x;
                                const int pos = horiz ? x : y;
                                const int len = horiz ? p.window_width : p.window_height;
                                for (int c = 0; c < 3; ++c)
                                    row[x * 4 + c] = uint8_t(int(proc.start_rgb[c]) -
                                        (int(proc.start_rgb[c]) - int(proc.end_rgb[c])) * pos / len);
                                row[x * 4 + 3] = 255;
                            } else {
                                for (int c = 0; c < 3; ++c) row[x * 4 + c] = proc.start_rgb[c];
                                row[x * 4 + 3] = 255;
                            }
                        }
                    }
                    auto tex = own<SDL_DestroyTexture>(SDL_CreateTextureFromSurface(renderer, surf.get()));
                    check(SDL_SetTextureScaleMode(tex.get(), SDL_SCALEMODE_NEAREST));
                    layers.emplace(key, std::move(tex));
                }
                texture = layers.at(key).get();
            } else if (!p.file.empty()) {
                const bool multiply = p.blend == 3;
                const auto key = (multiply ? "mul:" : "rgb:") + p.file;
                if (!layers.contains(key)) {
                    if (layers.size() >= 16) layers.clear();
                    layers.emplace(key, load_title(renderer, picture_asset(data, p.file),multiply));
                }
                texture = layers.at(key).get();
            } else {
                if (p.rows_text.empty()) continue;
                std::array<TTF_Font*,4> faces{};
                for (size_t i = 0; i < faces.size() && i < caption_fonts.size(); ++i)
                    faces[i] = caption_fonts[i].get();
                auto glyphs = render_caption(picture_font.get(),faces,p,data,icons);
                label = own<SDL_DestroyTexture>(SDL_CreateTextureFromSurface(renderer, glyphs.get()));
                texture = label.get();
            }
            const int w = p.window_width ? p.window_width : texture->w / p.columns;
            const int h = p.window_height ? p.window_height : texture->h / p.rows;
            if (!w || !h) continue;
            if(pose.pattern<=0) continue;
            const int cell=int(std::min<int64_t>(pose.pattern,int64_t(p.columns)*p.rows)-1);
            SDL_FRect src{float((cell%p.columns)*w),float((cell/p.columns%p.rows)*h),float(w),float(h)};
            const auto offset = p.linked ? vm.camera_origin() : Point{};
            SDL_FRect dest{viewport.x + sx*(pose.x - offset.x),
                           viewport.y + sy*(pose.y - offset.y),
                           sx*w*pose.sx/100.f, sy*h*pose.sy/100.f};
            if (p.anchor == 1) { dest.x -= dest.w/2; dest.y -= dest.h/2; }
            if (p.anchor == 2 || p.anchor == 4) dest.y -= dest.h;
            if (p.anchor == 3 || p.anchor == 4) dest.x -= dest.w;
            const auto picture_tone=p.effective_tone(vm.title_frame());
            auto mod = [&](int i){ return Uint8(std::min(255,picture_tone[i]*tone[i]*(p.blend == 3 ? opacity : 255)/10000)); };
            check(SDL_SetTextureColorMod(texture,mod(0),mod(1),mod(2)));
            check(SDL_SetTextureAlphaMod(texture,opacity));
            check(SDL_SetTextureBlendMode(texture,p.blend == 1 ? SDL_BLENDMODE_ADD :
                                           p.blend == 3 ? SDL_BLENDMODE_MUL : SDL_BLENDMODE_BLEND));
            if (p.window_width && !p.file.starts_with('<')) {
                const WindowAxis horizontal(texture->w,w), vertical(texture->h,h);
                if (horizontal.border > 0 && vertical.border > 0) {
                    const float bx = float(horizontal.border), by = float(vertical.border);
                    check(SDL_RenderTexture9Grid(renderer,texture,nullptr,bx,bx,by,by,
                                                 sx*pose.sx/100.f,&dest));
                } else {
                    check(SDL_RenderTexture(renderer, texture, nullptr, &dest));
                }
                continue;
            }
            if (p.outline) {
                check(SDL_SetTextureColorMod(texture,0,0,0));
                for (int dx : {-1,0,1}) for (int dy : {-1,0,1}) {
                    if (!dx && !dy) continue;
                    auto edge = dest;
                    edge.x += dx*sx;
                    edge.y += dy*sy;
                    check(SDL_RenderTexture(renderer,texture,&src,&edge));
                }
                check(SDL_SetTextureColorMod(texture,mod(0),mod(1),mod(2)));
            }
            if (p.angle)
                check(SDL_RenderTextureRotated(renderer,texture,&src,&dest,p.angle/10.0,nullptr,SDL_FLIP_NONE));
            else check(SDL_RenderTexture(renderer, texture, &src, &dest));
        }
        if (!vm.on_map()) {
            const auto pulse = vm.effects.screen_flash();
            if (pulse[3]) {
                SDL_BlendMode previous;
                check(SDL_GetRenderDrawBlendMode(renderer, &previous));
                check(SDL_SetRenderDrawBlendMode(renderer, SDL_BLENDMODE_BLEND));
                fill(viewport,{Uint8(pulse[0]),Uint8(pulse[1]),Uint8(pulse[2]),Uint8(pulse[3])});
                check(SDL_SetRenderDrawBlendMode(renderer, previous));
            }
        }
        check(SDL_SetRenderClipRect(renderer, nullptr));
    }

    void draw_pictures() {
        if (scene->world.pictures.empty()) return;
        SDL_Rect area{int(viewport.x), int(viewport.y), int(viewport.w), int(viewport.h)};
        check(SDL_SetRenderClipRect(renderer, &area));
        for (const auto& [id, picture] : scene->world.pictures) {
            if (picture.text.empty()) continue;
            auto surface = own<SDL_DestroySurface>(TTF_RenderText_Blended_Wrapped(
                caption.get(), picture.text.data(), picture.text.size(), ink, 0));
            auto label = own<SDL_DestroyTexture>(SDL_CreateTextureFromSurface(renderer, surface.get()));
            SDL_FRect rect{viewport.x + 2.f * picture.position.x - surface->w / 2.f,
                           viewport.y + 2.f * picture.position.y - surface->h / 2.f,
                           float(surface->w), float(surface->h)};
            fill({rect.x - 8, rect.y - 3, rect.w + 16, rect.h + 6}, bg);
            check(SDL_RenderTexture(renderer, label.get(), nullptr, &rect));
        }
        check(SDL_SetRenderClipRect(renderer, nullptr));
    }
    void draw_explorer() {
        auto& world = scene->world;
        const auto& m = world.place.map;
        text(718, 104, world.talking() ? world.speaker : world.place.name, mint,
             world.talking() && world.speaker.size() > 33 ? normal.get() : heading.get(), 278);
        if (!world.options.empty()) {
            size_t start = (world.selection / page_size) * page_size;
            text(718, 154, "选项   " + std::to_string(world.selection + 1) + " / " +
                 std::to_string(world.options.size()), muted, small.get());
            if (world.options.size() > page_size) {
                fill(prev_page, bg);
                fill(next_page, bg);
                text(prev_page.x + 11, prev_page.y + 7, "上一页", start ? mint : muted, small.get());
                text(next_page.x + 11, next_page.y + 7, "下一页",
                     start + page_size < world.options.size() ? mint : muted, small.get());
            }
            for (size_t i = start; i < std::min(start + page_size, world.options.size()); ++i)
                button(menu_button(i - start), world.options[i].label, i == world.selection);
            return;
        }
        if (world.awaiting_key()) {
            text(718, 166, "等待按键输入", ink, normal.get());
            return;
        }
        if (world.waiting()) {
            text(718, 166, "事件播放中", ink, normal.get());
            if (!world.continuous()) text(718, 206, "Esc / X    结束事件", muted, small.get());
            return;
        }
        if (!world.message.empty()) {
            text(718, 166, world.message, ink, normal.get(), 276);
        } else if (world.unsupported) {
            text(718, 166, "已停在指令 " + std::to_string(world.unsupported) +
                 "。\n后续事件尚未执行。", muted, normal.get(), 276);
        } else {
            text(718, 161, "方向键 / WASD    行走\nEnter / Z    面向角色交谈\nTab    切换全图\nEsc / X    返回标题",
                 ink, normal.get(), 276);
            if (quest_preview || static_test) text(718, 273, "Ctrl + 单击    调试定位", muted, small.get());
            text(718, 319, "位置    " + std::to_string(world.player.x) + ", " +
                 std::to_string(world.player.y), gold, normal.get());
            text(718, 360, "地图    " + std::to_string(m.width) + " × " +
                 std::to_string(m.height) + "    /    " + std::to_string(m.events.size()) +
                 " 个事件", muted, small.get());
            auto item = world.inventory();
            if (!item.empty()) text(718, 406, "持有    " + item, mint, normal.get(), 270);
        }
        button(next_button, world.talking() ? "继续" : (scene->overview ? "跟随角色" : "查看全图"), true);
    }

public:
    bool quit_requested() const {
        return (opening && opening->quit_requested) || (scene && scene->world.quit_requested);
    }
    Preview(SDL_Renderer* r, const fs::path& game, fs::path root, const fs::path& saves)
        : renderer(r), data(std::move(root)), title(read_title(data,saves)),
          image(load_title(renderer, title.image)) {
        if (title.choices.size() > 6) throw std::runtime_error("Too many choices for preview");
        TTF_SetFontWrapAlignment(caption.get(), TTF_HORIZONTAL_ALIGN_CENTER);
        const auto faces = resolve_font_faces({game, data}, title.startup.fonts);
        for (const auto& face : faces) {
            if (!face.empty()) {
                try {
                    caption_fonts.push_back(font_file(face, 16));
                    continue;
                } catch (const std::exception& error) {
                    SDL_LogWarn(SDL_LOG_CATEGORY_APPLICATION, "Font %s: %s",
                                utf8(face).c_str(), error.what());
                }
            }
            caption_fonts.push_back(font(16));
        }
    }

    void draw() {
        title_redraw = false;
        color(bg);
        check(SDL_RenderClear(renderer));
        text(28, 21, "WOLF", mint, heading.get());
        text(126, 27, scene ? "地图预览    /    " + scene->world.place.name :
             "标题事件预览    /    " + title.startup.map, ink, normal.get());
        text(775, 29, quest_preview ? "任务调试    /    10 级开局 · 只读" :
             "C++   /   SDL3    ·    只读", quest_preview ? gold : muted, small.get());
        fill(viewport, {8, 14, 20, 255});
        fill({692, 78, 330, 480}, panel);
        if (scene) {
            scene->draw(viewport, now);
            if (!scene->world.layers().empty()) draw_layers(scene->world);
            draw_pictures();
            const auto pulse = scene->world.effects.screen_flash();
            if (pulse[3]) {
                SDL_BlendMode previous;
                check(SDL_GetRenderDrawBlendMode(renderer, &previous));
                check(SDL_SetRenderDrawBlendMode(renderer, SDL_BLENDMODE_BLEND));
                fill(viewport,{Uint8(pulse[0]),Uint8(pulse[1]),Uint8(pulse[2]),Uint8(pulse[3])});
                check(SDL_SetRenderDrawBlendMode(renderer, previous));
            }
        } else if (opening) {
            draw_layers(*opening);
        } else if (menu && !branch) {
            draw_layers(*menu);
        } else {
            const float scale = std::floor(std::min(viewport.w / float(image->w),
                                                     viewport.h / float(image->h)));
            const float w = float(image->w) * scale, h = float(image->h) * scale;
            SDL_FRect dest{viewport.x + (viewport.w-w)/2, viewport.y + (viewport.h-h)/2, w, h};
            check(SDL_RenderTexture(renderer, image.get(), nullptr, &dest));
        }
        if (exploring()) {
            draw_explorer();
        } else if (opening) {
            text(718, 104, title.choices[selected].label, mint, heading.get());
            text(718, 152, "事件帧 " + std::to_string(opening->title_frame()-title.menu_frame),
                 muted, small.get());
            if (auto issue = opening->issue()) {
                text(718, 193, "未支持指令 " + std::to_string(issue->opcode) + "  /  " +
                     std::to_string(issue->common_id) + " #" + std::to_string(issue->pc), gold, normal.get());
            } else if (!opening->message.empty()) text(718, 193, opening->message, ink, normal.get(), 276);
            else if (opening->awaiting_text()) {
                text(718, 193, "输入文字 (Enter 确认)", mint, normal.get());
                text(718, 224, input_buffer + "_", ink, normal.get(), 276);
            } else if (opening->awaiting_key()) text(718, 193, "等待按键", muted, normal.get());
            for (size_t i = 0; i < opening->options.size(); ++i)
                button(menu_button(i),opening->options[i].label,i == opening->selection);
        } else if (!branch) {
            text(718, 104, "选择分支", ink, heading.get());
            text(718, 145, "指令 102    /    显示选项", muted, small.get());
            for (size_t i = 0; i < title.choices.size(); ++i)
                button(menu_button(i), title.choices[i].label, i == selected);
        } else {
            text(718, 104, title.choices[selected].label, mint, heading.get());
            if (position < branch->messages.size()) {
                text(718, 152, "对白    " + std::to_string(position+1) + " / " +
                     std::to_string(branch->messages.size()), muted, small.get());
                text(718, 193, branch->messages[position], ink, normal.get(), 276);
            } else if (branch->common_call) {
                std::string args;
                for (auto arg : *branch->common_call) args += "  " + std::to_string(arg);
                text(718, 174, "公共事件调用\n" + args + "\n\n尚未执行公共事件，未读取存档。", ink,
                     normal.get(), 276);
            } else {
                text(718, 174, "此分支没有可预览的对白。", muted, normal.get());
            }
            button(next_button, position + 1 < branch->messages.size() ? "下一句" :
                   (scene ? "进入地图" : "返回标题"), true);
        }
        text(28, 582, exploring() && scene->world.awaiting_key() ? "方向键   Z   X   Shift" :
             exploring() && scene->world.continuous() && scene->world.talking() ?
                 (scene->world.unsupported ? "Esc   返回标题" : "Z   确认") :
             exploring() && scene->world.waiting() ? "Esc   结束事件" :
             exploring() && scene->world.talking() ?
             "↑ ↓   选择       Z   确认       Esc   结束交谈" :
             exploring() ? "方向键   行走       Z   交互       Tab   视图" :
             branch ? "Enter / Z   继续       Esc / X   返回标题"
                             : "↑ ↓   选择       Enter / Z   确认       鼠标点击选项", muted, small.get());
        if (scene)
            text(425, 582, hover.empty() ? "悬停查看事件" : hover, gold, small.get());
    }

    void test_startup() {
        const auto end = uint64_t(title.menu_frame) * 1000;
        tick((end + 59) / 60);
        draw();
        std::array<bool, 2> expected{};
        for (const auto& cue : title.sounds)
            if (cue.channel != SoundChannel::effect)
                expected.at(size_t(cue.channel)) = !cue.file.empty();
        if ((expected[0] || expected[1]) != audio.streaming())
            throw std::runtime_error("Unexpected background stream state after startup");
        std::cout << "title rendered, audio events " << title_sound << "\n";
    }

    void test_play(size_t index, std::string_view inputs) {
        test_startup();
        selected = index;
        if (!advance()) throw std::runtime_error("Cannot select title branch");
        const auto start = now;
        int confirmed = 0;
        for (int frame = 0; frame <= 30000; ++frame) {
            tick(start + (frame*1000 + 59)/60);
            const World* vm = scene ? &scene->world : opening ? &*opening : nullptr;
            if (!vm || vm->quit_requested) throw std::runtime_error("Branch exited before play");
            if (vm->unsupported) {
                if (auto issue = vm->issue()) {
                    std::cerr << "Map " << vm->place.map_id << " owner " << issue->common_id
                              << " pc " << issue->pc << " args";
                    for (int arg : issue->args) std::cerr << " " << arg;
                    std::cerr << "\n";
                }
                throw std::runtime_error("Script paused at " + std::to_string(vm->unsupported));
            }
            if (frame % 15 == 0) draw();
            if (scene && !vm->talking()) {
                if (!inputs.empty()) {
                    for (const char input : inputs) {
                        switch (input) {
                        case '2': key(SDLK_DOWN); break;
                        case '4': key(SDLK_LEFT); break;
                        case '6': key(SDLK_RIGHT); break;
                        case '8': key(SDLK_UP); break;
                        case 'Z': key(SDLK_Z); break;
                        case 'X': key(SDLK_X); break;
                        case '.': break;
                        default: throw std::runtime_error("Unknown playback key");
                        }
                        tick(now + playback_interval_ms);
                        draw();
                        if (!scene) {
                            if (!branch && !opening) {
                                std::cout << "Returned to title, choices " << title.choices.size()
                                          << " selection " << selected << "\n";
                                return;
                            }
                            throw std::runtime_error("Playback left map");
                        }
                        vm = &scene->world;
                        if (auto issue = vm->issue()) {
                            std::cerr << "Map " << vm->place.map_id << " owner " << issue->common_id
                                      << " pc " << issue->pc << " args";
                            for (int arg : issue->args) std::cerr << " " << arg;
                            std::cerr << "\n";
                        }
                        if (vm->unsupported || vm->quit_requested)
                            throw std::runtime_error("Playback stopped at " + std::to_string(vm->unsupported));
                    }
                    std::cout << "Map " << vm->place.map_id << " player " << vm->player.x << ","
                              << vm->player.y << " key wait " << vm->awaiting_key()
                              << " message " << !vm->message.empty() << " layers";
                    for (const auto& layer : vm->layers()) std::cout << " " << layer.id;
                    std::cout << "\nstats money " << vm->money() << " saved " << vm->games_saved
                              << " loaded " << vm->games_loaded << "\n";
                    return;
                }
                const auto before = vm->player;
                for (auto direction : {SDLK_LEFT, SDLK_DOWN, SDLK_RIGHT, SDLK_UP}) {
                    key(direction);
                    if (!scene->walking()) continue;
                    tick(now + playback_interval_ms);
                    draw();
                    if (!scene || scene->walking() || vm->player == before || vm->unsupported)
                        throw std::runtime_error("Movement failed");
                    std::cout << "Map " << vm->place.map_id << " after " << confirmed
                              << " confirmations, saved " << vm->games_saved << ", moved "
                              << before.x << "," << before.y << " -> "
                              << vm->player.x << "," << vm->player.y << "\n";
                    return;
                }
                throw std::runtime_error("Cannot move in any direction");
            }
            if (frame % 30 == 0) {
                if (vm->awaiting_text()) {
                    if (opening) { opening->submit_text("Aki"); advance_opening(); }
                    else if (scene) { scene->world.submit_text("Aki"); play_sounds(); }
                    ++confirmed;
                } else if (!vm->options.empty() || !vm->message.empty() ||
                           (vm->awaiting_key() && vm->accepts_auto_confirm())) {
                    key(SDLK_Z);
                    ++confirmed;
                } else if (vm->awaiting_key()) {
                    // Non-auto-confirm waits are usually menus or prompts.
                    // Cancel them instead of confirming repeatedly (which can
                    // recurse into the same menu, e.g. a save/load screen).
                    if (vm->key_wait_accepts(11)) key(SDLK_X);
                    else if (vm->key_wait_accepts(10)) key(SDLK_Z);
                    else if (vm->key_wait_accepts(8)) key(SDLK_UP);
                    else if (vm->key_wait_accepts(2)) key(SDLK_DOWN);
                    else if (vm->key_wait_accepts(4)) key(SDLK_LEFT);
                    else if (vm->key_wait_accepts(6)) key(SDLK_RIGHT);
                    else if (vm->key_wait_accepts(12)) key(SDLK_LSHIFT);
                    ++confirmed;
                }
            }
        }
        throw std::runtime_error("Did not reach free movement");
    }

    void test_choice(size_t index, std::string_view mode) {
        if (mode == ",play" || mode.starts_with(",play="))
            return test_play(index, mode == ",play" ? std::string_view{} : mode.substr(6));
        test_startup();
        selected = index;
        if (!advance() || !opening) throw std::runtime_error("No interactive title branch");
        for (int frame = 0; frame <= 1500; ++frame) {
            tick(chosen_at + (frame*1000 + 59)/60);
            if (!opening || opening->unsupported)
                throw std::runtime_error("Title branch ended or paused at " +
                                         std::to_string(opening ? opening->unsupported : 0));
            if (frame % 25 == 0) draw();
        }
        std::cout << "Title branch rendered for 1500 frames, key wait " << opening->awaiting_key() << "\n";
        if (mode.empty()) return;
        if (!opening->awaiting_key()) throw std::runtime_error("Expected script key wait");
        key(SDLK_Z);
        if (!scene) throw std::runtime_error("No destination scene after confirmation");
        const auto entered = now;
        for (int i = 0; i <= 550; ++i) {
            tick(entered + (i*1000 + 59)/60);
            if (!scene) throw std::runtime_error("Map ended before first dialogue");
            if (scene->world.unsupported)
                throw std::runtime_error("Map paused at " + std::to_string(scene->world.unsupported));
            if (i % 10 == 0) draw();
        }
        if (scene->world.message.empty()) throw std::runtime_error("No map dialogue");
        key(SDLK_Z);
        for (int i = 550; i <= 900; ++i) {
            tick(entered + (i*1000 + 59)/60);
            if (!scene) throw std::runtime_error("Map ended before second dialogue");
            if (scene->world.unsupported)
                throw std::runtime_error("Map paused at " + std::to_string(scene->world.unsupported));
            if (i % 10 == 0) draw();
        }
        if (scene->world.message.empty()) throw std::runtime_error("No second dialogue");
        std::cout << "Map " << scene->world.place.map_id << " rendered for 900 frames with dialogue\n";
    }

    void back() {
        audio.stop();
        title_sound = 0;
        title_start = now;
        menu.reset();
        scene.reset();
        opening.reset();
        branch.reset();
        position = 0;
        hover.clear();
    }
    bool advance() {
        if (opening) { advance_opening(10); return true; }
        if (!branch) {
            if (quest_preview || static_test) branch = preview_branch(data, title.choices.at(selected));
            else branch.emplace();
            if (!branch->target && !branch->quit) {
                chosen_at = now;
                const int elapsed = std::max(0, int((now-title_start)*60/1000)-title.menu_frame);
                opening.emplace(World::choose_title(title, selected, elapsed, std::move(menu)));
                advance_opening();
                return true;
            }
            if (branch->target) {
                scene.emplace(renderer, data, std::move(*branch->target));
                if (quest_preview) scene->world.enable_sample_quest();
                branch->target.reset();
            }
            return !branch->quit;
        }
        if (exploring()) {
            if (!scene->walking()) scene->world.interact();
            play_sounds();
        } else if (++position >= branch->messages.size() && !scene) back();
        return true;
    }
    // Poll the same physical key state for key-down and continuous walking.
    // Scripted playback uses only its own input, never the desktop keyboard.
    void sample_keys() {
        World* vm = exploring() ? &scene->world : opening ? &*opening : menu.get();
        if (vm) {
            SDL_FPoint p{};
            const auto mask = SDL_GetMouseState(&p.x, &p.y);
            if (SDL_GetMouseFocus() && SDL_PointInRectFloat(&p, &viewport)) {
                const int buttons = (mask & SDL_BUTTON_LMASK ? 1 : 0) |
                                    (mask & SDL_BUTTON_RMASK ? 2 : 0) |
                                    (mask & SDL_BUTTON_MMASK ? 4 : 0);
                vm->set_pointer(int((p.x-viewport.x)*vm->config.width/viewport.w),
                                int((p.y-viewport.y)*vm->config.height/viewport.h),buttons);
            } else vm->set_pointer(-1,-1,0);
        }
        if (!exploring()) return;
        const auto keys = SDL_GetKeyboardState(nullptr);
        uint16_t mask = 0;
        if (SDL_GetKeyboardFocus() && !text_input_active) {
            if (keys[SDL_SCANCODE_DOWN] || keys[SDL_SCANCODE_S]) mask |= 1 << 2;
            if (keys[SDL_SCANCODE_LEFT] || keys[SDL_SCANCODE_A]) mask |= 1 << 4;
            if (keys[SDL_SCANCODE_RIGHT] || keys[SDL_SCANCODE_D]) mask |= 1 << 6;
            if (keys[SDL_SCANCODE_UP] || keys[SDL_SCANCODE_W]) mask |= 1 << 8;
            if (keys[SDL_SCANCODE_Z] || keys[SDL_SCANCODE_RETURN] || keys[SDL_SCANCODE_SPACE]) mask |= 1 << 10;
            if (keys[SDL_SCANCODE_X] || keys[SDL_SCANCODE_ESCAPE]) mask |= 1 << 11;
            if (keys[SDL_SCANCODE_LSHIFT] || keys[SDL_SCANCODE_RSHIFT]) mask |= 1 << 12;
        }
        scene->world.set_held_keys(mask);
    }
    void tick(uint64_t time, bool held = false) {
        now = time;
        if (!branch) {
            World::update_menu(title,menu,selected,int((now-title_start)*60/1000)-title.menu_frame);
            if (menu) {
                for (const auto& cue : menu->sounds) audio.play_stream(data, cue);
                menu->sounds.clear();
            }
            while (title_sound < title.sounds.size() &&
                   (now - title_start)*60 >= uint64_t(title.sounds[title_sound].frame)*1000)
                audio.play(data, title.sounds[title_sound++]);
        }
        audio.update(now);
        if (opening) advance_opening();
        if (!exploring()) return;
        scene->update(now);
        if (scene->world.title_requested) return restart_title(scene->world);
        play_sounds();
        if (!held || scene->walking() || !scene->world.can_walk()) return;
        auto keys = SDL_GetKeyboardState(nullptr);
        if (keys[SDL_SCANCODE_UP] || keys[SDL_SCANCODE_W]) key(SDLK_UP);
        else if (keys[SDL_SCANCODE_LEFT] || keys[SDL_SCANCODE_A]) key(SDLK_LEFT);
        else if (keys[SDL_SCANCODE_DOWN] || keys[SDL_SCANCODE_S]) key(SDLK_DOWN);
        else if (keys[SDL_SCANCODE_RIGHT] || keys[SDL_SCANCODE_D]) key(SDLK_RIGHT);
    }
    bool animated() const {
        return title_redraw || scene || (opening && !opening->unsupported) || audio.streaming() ||
               (!branch && title_sound < title.sounds.size());
    }
    int next_frame_ms() const {
        if ((opening && !opening->unsupported) || audio.streaming() || (!branch && title_sound < title.sounds.size())) return 16;
        if (scene && (scene->walking() || scene->world.waiting() || scene->world.effects.animated() ||
                      (scene->world.continuous() && !scene->world.unsupported)))
            return 16;
        return int(240 - now % 240);
    }
    void sync_text_input(SDL_Window* window) {
        const bool want = text_target() != nullptr;
        if (want == text_input_active) return;
        text_input_active = want;
        if (want) {
            input_buffer.clear();
            SDL_StartTextInput(window);
        } else {
            SDL_StopTextInput(window);
        }
    }
    bool text_input(const char* chunk) {
        if (!chunk || !*chunk || !text_target()) return false;
        input_buffer += chunk;
        return true;
    }
    bool key(SDL_Keycode k) {
        if (auto* target = text_target()) {
            if (k == SDLK_BACKSPACE) {
                while (!input_buffer.empty()) {
                    const unsigned char last = uint8_t(input_buffer.back());
                    input_buffer.pop_back();
                    if ((last & 0xc0) != 0x80) break;
                }
                return true;
            }
            if (k == SDLK_RETURN || k == SDLK_KP_ENTER) {
                std::string value = input_buffer;
                input_buffer.clear();
                target->submit_text(std::move(value));
                if (opening) advance_opening(0);
                else play_sounds();
                return !(opening && opening->quit_requested);
            }
            return true;
        }
        if ((opening && !opening->unsupported) || (exploring() && scene->world.awaiting_key())) {
            int code = 0;
            if (k == SDLK_UP || k == SDLK_W) code = 8;
            if (k == SDLK_DOWN || k == SDLK_S) code = 2;
            if (k == SDLK_LEFT || k == SDLK_A) code = 4;
            if (k == SDLK_RIGHT || k == SDLK_D) code = 6;
            if (k == SDLK_RETURN || k == SDLK_Z || k == SDLK_SPACE) code = 10;
            if (k == SDLK_ESCAPE || k == SDLK_X) code = 11;
            if (k == SDLK_LSHIFT || k == SDLK_RSHIFT) code = 12;
            if (opening) {
                advance_opening(code);
                return !(opening && opening->quit_requested);
            }
            scene->world.press(code);
            play_sounds();
            return true;
        }
        if (k == SDLK_ESCAPE || k == SDLK_X) {
            if (exploring() && scene->world.continuous()) {
                if (scene->world.unsupported) back();
                else if (!scene->world.options.empty()) {
                    scene->world.cancel_choice();
                    play_sounds();
                } else if (!scene->world.talking()) {
                    scene->world.feed_key(11);
                    scene->update(now);
                    play_sounds();
                }
                return true;
            }
            if (exploring() && scene->world.talking()) {
                scene->world.dismiss();
                audio.stop();
            }
            else back();
            return true;
        }
        if (k == SDLK_RETURN || k == SDLK_Z || k == SDLK_SPACE) return advance();
        if (exploring()) {
            auto& world = scene->world;
            if (!world.options.empty()) {
                const auto count = world.options.size();
                if (k == SDLK_DOWN || k == SDLK_S) world.selection = (world.selection + 1) % count;
                if (k == SDLK_UP || k == SDLK_W) world.selection = (world.selection + count - 1) % count;
                return true;
            }
            if (k == SDLK_TAB) scene->overview = !scene->overview;
            if ((k == SDLK_LSHIFT || k == SDLK_RSHIFT) && world.continuous() && !world.talking()) {
                world.feed_key(12);
                scene->update(now);
                play_sounds();
            }
            if (k == SDLK_UP || k == SDLK_W) scene->step(Facing::up, now);
            if (k == SDLK_DOWN || k == SDLK_S) scene->step(Facing::down, now);
            if (k == SDLK_LEFT || k == SDLK_A) scene->step(Facing::left, now);
            if (k == SDLK_RIGHT || k == SDLK_D) scene->step(Facing::right, now);
            hover.clear();
        }
        if (!branch && (k == SDLK_DOWN || k == SDLK_UP)) {
            const auto n = title.choices.size();
            selected = (selected + (k == SDLK_DOWN ? 1 : n - 1)) % n;
        }
        return true;
    }
    bool mouse(SDL_FPoint p, bool click, bool control = false) {
        if (!branch) {
            for (size_t i = 0; i < title.choices.size(); ++i) {
                const auto rect = menu_button(i);
                if (SDL_PointInRectFloat(&p, &rect)) {
                    selected = i;
                    return !click || advance();
                }
            }
        } else if (exploring() && !scene->world.options.empty()) {
            auto& world = scene->world;
            size_t start = world.selection / page_size * page_size;
            if (click && start && SDL_PointInRectFloat(&p, &prev_page)) {
                world.selection = start - page_size;
                return true;
            }
            if (click && start + page_size < world.options.size() && SDL_PointInRectFloat(&p, &next_page)) {
                world.selection = start + page_size;
                return true;
            }
            for (size_t i = start; i < std::min(start + page_size, world.options.size()); ++i) {
                auto rect = menu_button(i - start);
                if (SDL_PointInRectFloat(&p, &rect)) {
                    world.selection = i;
                    return !click || advance();
                }
            }
        } else if (click && SDL_PointInRectFloat(&p, &next_button)) {
            if (exploring() && !scene->world.talking()) return key(SDLK_TAB);
            return advance();
        } else if (scene) {
            hover.clear();
            if (SDL_PointInRectFloat(&p, &viewport)) {
                auto cell = scene->screen_cell(p.x - viewport.x, p.y - viewport.y);
                if ((quest_preview || static_test) && click && control && exploring() && !scene->walking() &&
                    !scene->world.talking() && scene->world.can_stand(cell)) {
                    scene->reposition(cell);
                    return true;
                }
                const auto& map = scene->world.place.map;
                if (cell.x >= 0 && cell.y >= 0 && cell.x < int(map.width) && cell.y < int(map.height)) {
                    hover = "(" + std::to_string(cell.x) + ", " + std::to_string(cell.y) + ")";
                    if (auto* e = scene->world.event_at(cell))
                        hover += "    #" + std::to_string(e->id) + "   " + e->name;
                }
            }
        }
        return true;
    }

    bool move(SDL_FPoint p) {
        auto old_selection = selected;
        auto old_choice = exploring() ? scene->world.selection : 0;
        auto old_hover = hover;
        mouse(p, false);
        return old_selection != selected || old_hover != hover ||
               (exploring() && old_choice != scene->world.selection);
    }

    void enable_quest_preview() { quest_preview = true; }

    void quest_test() {
        back();
        selected = 0;
        auto require = [&](bool ok, std::source_location where = std::source_location::current()) {
            if (ok) return;
            const auto& w = scene->world;
            throw std::runtime_error("Quest test failed at line " + std::to_string(where.line()) +
                " position " + std::to_string(w.player.x) + "," + std::to_string(w.player.y) +
                " opcode " + std::to_string(w.unsupported) + " " + w.message);
        };
        auto confirm = [&](int count) {
            for (int i = 0; i < count; ++i) {
                key(SDLK_Z);
                require(!scene->world.unsupported);
            }
        };
        auto walk = [&](SDL_Keycode direction, int steps) {
            for (int i = 0; i < steps; ++i) {
                key(direction);
                tick(now + playback_interval_ms);
                require(!scene->world.talking());
            }
        };
        // Quest progress changes which page is active at the NPC's tile.
        // The script position query also finds inactive and nearby events.
        auto active_at = [&](Point cell) {
            const auto& w = scene->world;
            return std::any_of(w.place.map.events.begin(),w.place.map.events.end(),[&](const Event& e) {
                return int(e.x) == cell.x && int(e.y) == cell.y && w.active_page(e);
            });
        };
        auto approach = [&] {
            confirm(6);
            walk(SDLK_RIGHT, 12);
            walk(SDLK_UP, 8);
            walk(SDLK_RIGHT, 5);
            walk(SDLK_UP, 7);
            require(scene->world.player == Point{32,7});
        };
        approach();
        require(scene->world.db.state[0].numbers[12][0] == 5 &&
                scene->world.db.state[6].numbers[0][0] == 0);
        confirm(4);
        require(!scene->world.talking() && !active_at({18,10}));
        key(SDLK_ESCAPE);
        enable_quest_preview();
        approach();
        auto& w = scene->world;
        confirm(4);
        require(w.message.find("10") != std::string::npos);
        confirm(3);
        require(!w.talking() && !active_at({32,6}) && active_at({18,10}));
        require(w.db.state[6].numbers[0][2] == 13);
        draw();
        walk(SDLK_DOWN, 5);
        walk(SDLK_LEFT, 9);
        walk(SDLK_UP, 1);
        walk(SDLK_LEFT, 5);
        walk(SDLK_UP, 1);
        require(w.player == Point{18,11});
        confirm(2);
        require(w.options.size() == 2);
        key(SDLK_DOWN);
        confirm(1);
        require(w.waiting());
        tick(now + 151);
        require(w.shopping() && w.options.size() == 2 && w.money() == 1);
        draw();
        confirm(1);
        require(w.shopping() && w.money() == 0 && w.db.state[7].numbers[17][0] == 1);
        confirm(1);
        require(w.money() == 0 && w.db.state[7].numbers[17][0] == 1);
        key(SDLK_DOWN);
        confirm(1);
        tick(now + 167);
        require(!w.talking());
        walk(SDLK_LEFT, 6);
        walk(SDLK_DOWN, 2);
        walk(SDLK_LEFT, 1);
        walk(SDLK_DOWN, 2);
        walk(SDLK_LEFT, 2);
        require(w.player == Point{10,15});
        confirm(3);
        require(w.options.size() == 2);
        confirm(2);
        require(w.message.find(w.db.user[2].strings[17][0]) != std::string::npos);
        confirm(1);
        require(!active_at({9,15}) && w.followers.size() == 2 && w.db.state[6].numbers[0][3] == 14);
        require(w.db.state[7].numbers[17][0] == 0);
        confirm(1);
        tick(now + 167);
        confirm(2);
        walk(SDLK_LEFT, 3);
        require(w.player == Point{8,15});
        confirm(2);
        require(w.db.state[7].numbers[19][0] == 1);
        walk(SDLK_RIGHT, 19);
        walk(SDLK_UP, 2);
        walk(SDLK_RIGHT, 7);
        walk(SDLK_UP, 2);
        require(w.player == Point{34,12});
        confirm(1);
        require(w.place.name == "Dungeon.mps" && w.player == Point{7,27});
        draw();
    }

    void smoke_test() {
        static_test = true; // Historical scene fixtures are isolated from normal startup.
        auto require = [](bool ok, std::source_location where = std::source_location::current()) {
            if (!ok) throw std::runtime_error("Sample test failed at line " + std::to_string(where.line()));
        };
        draw();
        require(mouse({760, 205}, true) && branch && branch->messages.size() == 5);
        require(scene && scene->world.player == Point{15, 21});
        for (int i = 0; i < 5; ++i) {
            draw();
            require(key(SDLK_RETURN));
        }
        // Check actual pixels after a zoom change and after transfers. Map data alone
        // cannot detect a lost base layer in the software renderer.
        auto verify_ground = [&] {
            draw();
            SDL_Rect area{int(viewport.x), int(viewport.y), int(viewport.w), int(viewport.h)};
            auto pixels = own<SDL_DestroySurface>(SDL_RenderReadPixels(renderer, &area));
            int grass = 0;
            for (int y = 8; y < pixels->h; y += 16) {
                for (int x = 8; x < pixels->w; x += 16) {
                    Uint8 r, g, b, a;
                    check(SDL_ReadSurfacePixel(pixels.get(), x, y, &r, &g, &b, &a));
                    if (g > 100 && g > r && g > b) ++grass;
                }
            }
            require(grass > 200);
        };
        require(exploring());
        verify_ground();
        key(SDLK_TAB);
        verify_ground();
        require(move({180, 326}) && !hover.empty());
        require(move({0, 0}) && hover.empty());
        key(SDLK_TAB);
        auto walk = [&](SDL_Keycode k) {
            key(k);
            tick(now + playback_interval_ms / 2);
            draw();
            check(SDL_RenderPresent(renderer));
            tick(now + playback_interval_ms / 2);
        };
        auto& world = scene->world;
        require(!world.can_move({0,0}, Facing::up));
        require(!world.can_move({1,1}, Facing::left));
        require(world.place.map.tile(34,11,1) == 463);
        for (int i = 0; i < 5; ++i) walk(SDLK_RIGHT);
        for (int i = 0; i < 3; ++i) walk(SDLK_UP);
        require(world.player == Point{20,19}); // NPC blocks the last step
        key(SDLK_Z);
        require(world.talking() && !world.message.empty());
        verify_ground();
        require(!world.step(Facing::left));
        for (int i = 0; i < 3; ++i) key(SDLK_Z);
        require(!world.talking());
        // Reach the sound demonstration on foot, then let its own four loops run.
        for (int i = 0; i < 3; ++i) walk(SDLK_RIGHT);
        walk(SDLK_UP);
        require(world.player == Point{23,19});
        auto start_pan = [&] {
            key(SDLK_Z);
            key(SDLK_Z);
            require(world.options.size() == 1);
            key(SDLK_Z);
            key(SDLK_Z);
            require(world.waiting() && world.pictures.size() == 1);
        };
        start_pan();
        require(world.pictures.at(12).position == Point{18,110});
        key(SDLK_Z);
        tick(now + 83);
        require(world.waiting() && audio.played == 1 && !world.step(Facing::down));
        key(SDLK_ESCAPE);
        tick(now + 1000);
        require(!world.talking() && !world.waiting() && world.pictures.empty() && audio.played == 1);
        start_pan();
        const auto begin = now;
        for (int i = 0; i < 72; ++i) {
            tick(begin + (i * 5000 + 59) / 60);
            int n = i % 36;
            int step = n < 18 ? n + 1 : 35 - n;
            require(world.waiting() && !world.unsupported && audio.played == size_t(i+2));
            auto [left, right] = audio.last_peak;
            require(std::max(left, right) > 0);
            float balance = (right - left) / std::max(left, right);
            require(std::abs(balance * 255 - std::clamp(step * 30 - 255, -255, 255)) < 0.01f);
            require(world.pictures.at(12).position == Point{step * 18,110});
            if (i == 8) draw();
        }
        tick(begin + 6000);
        require(world.waiting() && !world.pictures.empty());
        tick(begin + 6417);
        require(world.pictures.empty() && !world.message.empty() && !world.unsupported);
        key(SDLK_Z);
        require(!world.talking());
        for (int i = 0; i < 4; ++i) walk(SDLK_LEFT);
        for (int i = 0; i < 4; ++i) walk(SDLK_DOWN);
        require(world.player == Point{19,22});
        auto choose_effect = [&](int index) {
            key(SDLK_Z);
            key(SDLK_Z);
            require(world.options.size() == 5);
            for (int i = 0; i < index; ++i) key(SDLK_DOWN);
            draw();
            key(SDLK_Z);
            require(!world.unsupported);
        };
        // Read the actual NPC pixels so the test also catches unsupported blend modes.
        auto npc_pixels = [&] {
            draw();
            SDL_Rect area{int(viewport.x) + 294, int(viewport.y) + 242, 52, 46};
            auto surface = own<SDL_DestroySurface>(SDL_RenderReadPixels(renderer, &area));
            std::vector<int> result;
            for (int y = 0; y < area.h; ++y) {
                for (int x = 0; x < area.w; ++x) {
                    Uint8 r, g, b, a;
                    check(SDL_ReadSurfacePixel(surface.get(), x, y, &r, &g, &b, &a));
                    result.push_back(r + g + b);
                }
            }
            return result;
        };
        auto baseline = npc_pixels();
        choose_effect(0);
        require(world.waiting() && npc_pixels() == baseline);
        tick(now + 84);
        auto lit = npc_pixels();
        require(!world.talking() && world.effects.animated());
        int brighter = 0;
        for (size_t i = 0; i < lit.size(); ++i)
            if (lit[i] > baseline[i]) ++brighter;
        require(brighter > 20);
        tick(now + 667);
        require(!world.effects.animated() && npc_pixels() == baseline);
        choose_effect(1);
        require(!world.talking() && npc_pixels() != baseline);
        tick(now + 1700);
        require(!world.effects.animated() && npc_pixels() == baseline);
        const auto anchor = scene->screen_cell(400, 280);
        choose_effect(2);
        tick(now + 84);
        require(world.effects.scale() > 1 && world.effects.scale() < 2);
        draw();
        tick(now + 84);
        require(world.effects.scale() == 2 && !world.effects.animated());
        require(npc_pixels() != baseline && scene->screen_cell(480, 320) == anchor);
        choose_effect(3);
        tick(now + 167);
        require(world.effects.scale() == 1 && npc_pixels() == baseline);
        choose_effect(4);
        require(npc_pixels() != baseline && scene->screen_cell(408, 280) == anchor);
        tick(now + 500);
        require(!world.effects.animated() && npc_pixels() == baseline);
        walk(SDLK_UP);
        for (int i = 0; i < 4; ++i) walk(SDLK_LEFT);
        require(world.player == Point{15,21});
        // Climb the stairs from the south. The raised platform blocks side entry.
        for (int i = 0; i < 2; ++i) walk(SDLK_DOWN);
        for (int i = 0; i < 4; ++i) walk(SDLK_LEFT);
        for (int i = 0; i < 3; ++i) walk(SDLK_UP);
        require(world.player == Point{11,21});
        key(SDLK_Z);
        key(SDLK_Z);
        require(world.waiting() && world.options.empty());
        tick(now + 17);
        require(world.options.size() == 7 && world.selection == 0);
        require(mouse({950, 158}, true) && world.selection == 6);
        draw();
        require(mouse({860, 158}, true) && world.selection == 0);
        require(move({760, 265}) && world.selection == 1);
        draw();
        require(mouse({760, 265}, true) && !world.message.empty());
        key(SDLK_Z);
        require(world.waiting());
        tick(now + 67);
        require(!world.message.empty());
        for (int i = 0; i < 4; ++i) key(SDLK_Z);
        require(world.waiting());
        tick(now + 67);
        key(SDLK_Z);
        key(SDLK_Z);
        require(!world.talking());
        for (int i = 0; i < 2; ++i) walk(SDLK_DOWN);
        for (int i = 0; i < 4; ++i) walk(SDLK_RIGHT);
        for (int i = 0; i < 2; ++i) walk(SDLK_UP);
        // A regular walk to the pirate tests self variables and dynamic menu labels.
        for (int i = 0; i < 5; ++i) walk(SDLK_UP);
        walk(SDLK_RIGHT);
        walk(SDLK_RIGHT);
        require(world.player == Point{16,16});
        key(SDLK_Z);
        require(!world.message.empty() && !world.unsupported);
        key(SDLK_Z);
        require(world.options.size() == 2 && !world.options[0].label.empty() &&
                world.options[0].label.front() != '\\');
        key(SDLK_DOWN);
        key(SDLK_Z);
        require(!world.talking());
        walk(SDLK_LEFT);
        for (int i = 0; i < 5; ++i) walk(SDLK_DOWN);
        require(world.player == Point{15,21});
        for (int i = 0; i < 21; ++i) walk(SDLK_UP);
        require(scene->world.place.name == "SampleMapB.mps");
        require(world.player == Point{12,24});
        verify_ground();
        key(SDLK_TAB);
        verify_ground();
        key(SDLK_TAB);
        // Return one square to the right of the event origin, within its extended range.
        walk(SDLK_DOWN);
        walk(SDLK_DOWN);
        require(scene->world.place.name == "SampleMapA.mps");
        require(scene->world.player == Point{15, 1});
        verify_ground();
        require(world.db.common.size() == 225);
        size_t command_count = 0;
        for (const auto& common : world.db.common) command_count += common.program.size();
        require(command_count == 26865);
        auto locate = [&](int x, int y) {
            require(scene->overview);
            draw();
            require(mouse({viewport.x + float(x*16+8), viewport.y + float(y*16+8)}, true, true));
            require(world.player == Point{x,y});
        };
        key(SDLK_TAB);
        locate(34,12);
        walk(SDLK_UP);
        key(SDLK_Z);
        require(!world.unsupported && !world.message.empty());
        key(SDLK_Z);
        require(!world.talking() && world.place.name == "SampleMapA.mps");
        // Debug positioning isolates the chest from the separate party recruitment quest.
        locate(8,15);
        walk(SDLK_LEFT);
        key(SDLK_Z);
        require(!world.unsupported && !world.message.empty());
        require(world.db.state.at(7).numbers.at(19).at(0) == 1);
        require(audio.played == 74 && audio.last_peak[0] > 0 && audio.last_peak[0] == audio.last_peak[1]);
        require(!world.inventory().empty());
        key(SDLK_Z);
        key(SDLK_Z);
        require(!world.talking() && world.db.state.at(7).numbers.at(19).at(0) == 1);
        locate(34,12);
        walk(SDLK_UP);
        key(SDLK_Z);
        require(world.place.name == "Dungeon.mps" && world.player == Point{7,27});
        draw();
        walk(SDLK_DOWN);
        walk(SDLK_DOWN);
        require(world.place.name == "SampleMapA.mps" && world.player == Point{34,12});
        require(world.active_page(world.place.map.events.at(12))->chip == 871);
        key(SDLK_TAB);
        key(SDLK_ESCAPE);
        require(!branch && key(SDLK_Z) && scene && scene->world.inventory().empty());
        require(scene->world.active_page(scene->world.place.map.events.at(12))->chip == 863);
        key(SDLK_ESCAPE);
        require(!branch && key(SDLK_DOWN) && key(SDLK_Z) && branch && branch->common_call);
        tick(now + 500);
        draw();
        require(key(SDLK_ESCAPE));
        tick(now + 1000);
        require(!branch && key(SDLK_DOWN) && !key(SDLK_SPACE));
    }
};

void run(const fs::path& game, bool test, bool quest, bool startup, int choice, std::string_view choice_mode) {
    auto window = own<SDL_DestroyWindow>(SDL_CreateWindow("WOLF  /  地图预览", 1050, 628,
                                                        test ? SDL_WINDOW_HIDDEN : 0));
    const char* driver = SDL_getenv("SDL_RENDER_DRIVER");
    auto renderer = own<SDL_DestroyRenderer>(SDL_CreateRenderer(window.get(),
                                               test && !driver ? "software" : nullptr));
    DesktopData assets(game);
    fs::path saves;
    if (!test && !quest) {
        auto base = own<SDL_free>(SDL_GetPrefPath("wolf-core","player"));
        const std::string_view root(base.get());
        saves = game_save_dir(fs::path(std::u8string(root.begin(),root.end())) / "saves",game);
    }
    Preview preview(renderer.get(), game, assets.path(), saves);
    if (quest) preview.enable_quest_preview();
    if (choice >= 0) return preview.test_choice(size_t(choice), choice_mode);
    if (startup) return preview.test_startup();
    if (test) {
        preview.smoke_test();
        preview.quest_test();
        std::cout << SDL_GetRendererName(renderer.get())
                  << " title / movement / 72 pan steps / 5 effects / paged choices / A-B-A / locked door"
                     " / chest / dungeon roundtrip / recruitment / purchase / bread quest OK\n";
        return;
    }
    bool running = true;
    bool redraw = true;
    while (running) {
        preview.sample_keys();
        preview.tick(SDL_GetTicks(), true);
        preview.sync_text_input(window.get());
        redraw |= preview.animated();
        if (preview.quit_requested()) break;
        if (redraw) {
            preview.draw();
            check(SDL_RenderPresent(renderer.get()));
            redraw = false;
        }
        SDL_Event event;
        if (preview.animated()) {
            if (!SDL_WaitEventTimeout(&event, preview.next_frame_ms())) continue;
        } else check(SDL_WaitEvent(&event));
        preview.sample_keys();
        preview.tick(SDL_GetTicks()); // a key can arrive after a long idle wait
        do {
            if (event.type == SDL_EVENT_QUIT) running = false;
            else if (event.type == SDL_EVENT_TEXT_INPUT) {
                redraw |= preview.text_input(event.text.text);
            } else if (event.type == SDL_EVENT_KEY_DOWN && !event.key.repeat) {
                running = preview.key(event.key.key);
                preview.sync_text_input(window.get());
                redraw = true;
            } else if (event.type == SDL_EVENT_MOUSE_BUTTON_DOWN && event.button.button == SDL_BUTTON_LEFT) {
                running = preview.mouse({event.button.x, event.button.y}, true,
                                        (SDL_GetModState() & SDL_KMOD_CTRL) != 0);
                redraw = true;
            } else if (event.type == SDL_EVENT_MOUSE_MOTION) {
                redraw |= preview.move({event.motion.x, event.motion.y});
            } else if (event.type == SDL_EVENT_WINDOW_EXPOSED) {
                redraw = true;
            }
        } while (running && SDL_PollEvent(&event));
    }
}
} // namespace

#ifdef _WIN32
int wmain(int argc, wchar_t** argv)
#else
int main(int argc, char** argv)
#endif
{
    int status = 0;
    SDL_SetMainReady();
    try {
        const auto mode = argc == 3 ? wolf::utf8(argv[2]) : "";
        int choice = -1;
        std::string suffix;
        if (mode.starts_with("--choice-test=")) {
            size_t consumed = 0;
            choice = std::stoi(mode.substr(14), &consumed);
            suffix = mode.substr(14 + consumed);
            if (!suffix.empty() && suffix != ",confirm" && suffix != ",play" &&
                (!suffix.starts_with(",play=") || suffix.size() <= 6 || suffix.size() > 1030))
                throw std::runtime_error("Invalid choice test");
        }
        if (argc < 2 || argc > 3 || (argc == 3 && choice < 0 && mode != "--smoke-test" && mode != "--quest-preview" && mode != "--startup-test"))
            throw std::runtime_error("Usage: wolf-preview GAME [--smoke-test | --startup-test | --choice-test=N[,confirm|,play[=KEYS]] | --quest-preview]");
        const bool test = choice >= 0 || mode == "--smoke-test" || mode == "--startup-test";
        if (test) check(SDL_SetHintWithPriority(SDL_HINT_AUDIO_DRIVER, "dummy", SDL_HINT_OVERRIDE));
        check(SDL_Init(SDL_INIT_VIDEO));
        check(TTF_Init());
        run(argv[1], test, mode == "--quest-preview", mode == "--startup-test", choice, suffix);
    } catch (const std::exception& ex) {
        std::cerr << ex.what() << '\n';
        status = 1;
    }
    if (TTF_WasInit()) TTF_Quit();
    SDL_Quit();
    return status;
}
