#include "scene.hpp"
#include <algorithm>
#include <array>
#include <cmath>
#include <cstring>
#include <fstream>
#include <stdexcept>
#include <vector>

#define STBI_ONLY_PNG
#define STBI_ONLY_JPEG
#define STBI_ONLY_BMP
#define STBI_NO_STDIO
#define STB_IMAGE_IMPLEMENTATION
#include <stb_image.h>

namespace wolf {
namespace {
void check(bool ok) {
    if (!ok) throw std::runtime_error(SDL_GetError());
}

void validate_image(int w, int h) {
    if (!valid_texture_size(w,h))
        throw std::runtime_error("Picture exceeds image budget");
}

// Legacy Japanese editors occasionally emit a redundant tRNS chunk inside
// RGBA/Gray+Alpha PNGs (color types 4 and 6). Official DxLib/libpng ignores it,
// while SDL_LoadPNG and stb_image reject it. Strip only that chunk on retry.
std::vector<stbi_uc> strip_alpha_trns(const std::vector<stbi_uc>& src) {
    constexpr std::array<stbi_uc, 8> sig{0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a};
    if (src.size() < 33 || !std::equal(sig.begin(), sig.end(), src.begin())) return {};
    if (std::memcmp(src.data() + 12, "IHDR", 4) != 0) return {};
    const stbi_uc color_type = src[25];
    if (color_type != 4 && color_type != 6) return {};
    std::vector<stbi_uc> out(src.begin(), src.begin() + 8);
    bool stripped = false;
    size_t pos = 8;
    while (pos + 12 <= src.size()) {
        const uint32_t len = (uint32_t(src[pos]) << 24) | (uint32_t(src[pos + 1]) << 16) |
                             (uint32_t(src[pos + 2]) << 8) | uint32_t(src[pos + 3]);
        const size_t total = size_t(len) + 12;
        if (total > src.size() - pos) return {};
        if (std::memcmp(src.data() + pos + 4, "tRNS", 4) == 0) {
            stripped = true;
        } else {
            out.insert(out.end(), src.begin() + ptrdiff_t(pos), src.begin() + ptrdiff_t(pos + total));
        }
        pos += total;
    }
    return stripped ? out : std::vector<stbi_uc>{};
}
} // namespace

Surface load_image_surface(const fs::path& path) {
    std::array<unsigned char, 4> magic{};
    {
        std::ifstream probe(path, std::ios::binary);
        probe.read(reinterpret_cast<char*>(magic.data()), magic.size());
    }
    if (magic[0] == 0x89 && magic[1] == 'P' && magic[2] == 'N' && magic[3] == 'G') {
        if (auto* png = SDL_LoadPNG(utf8(path).c_str())) {
            Surface surface(png, SDL_DestroySurface);
            validate_image(surface->w, surface->h);
            return surface;
        }
    } else if (magic[0] == 'B' && magic[1] == 'M') {
        if (auto* bmp = SDL_LoadBMP(utf8(path).c_str())) {
            Surface surface(bmp, SDL_DestroySurface);
            validate_image(surface->w, surface->h);
            return surface;
        }
    }
    const auto size = fs::file_size(path);
    if (!size || size > 32 * 1024 * 1024) throw std::runtime_error("Invalid image size");
    std::vector<stbi_uc> bytes(static_cast<size_t>(size));
    std::ifstream input(path, std::ios::binary);
    if (!input.read(reinterpret_cast<char*>(bytes.data()), std::streamsize(size)))
        throw std::runtime_error("Invalid image header");
    int w = 0, h = 0, components = 0;
    const std::vector<stbi_uc>* active = &bytes;
    std::vector<stbi_uc> cleaned;
    if (!stbi_info_from_memory(active->data(), int(active->size()), &w, &h, &components)) {
        cleaned = strip_alpha_trns(bytes);
        if (cleaned.empty() || !stbi_info_from_memory(cleaned.data(), int(cleaned.size()), &w, &h, &components))
            throw std::runtime_error("Invalid image header");
        active = &cleaned;
    }
    validate_image(w, h);
    std::unique_ptr<stbi_uc, decltype(&stbi_image_free)> pixels(
        stbi_load_from_memory(active->data(), int(active->size()), &w, &h, &components, 4), stbi_image_free);
    if (!pixels) throw std::runtime_error("Invalid image data");
    Surface surface(SDL_CreateSurface(w, h, SDL_PIXELFORMAT_RGBA32), SDL_DestroySurface);
    check(surface != nullptr);
    const size_t row_bytes = size_t(w) * 4;
    for (int y = 0; y < h; ++y) {
        std::memcpy(static_cast<unsigned char*>(surface->pixels) + size_t(y) * size_t(surface->pitch),
                    pixels.get() + size_t(y) * row_bytes, row_bytes);
    }
    return surface;
}

Scene::Scene(SDL_Renderer* r, fs::path data, Destination start)
    : MapScene(std::move(data), std::move(start)), renderer(r) {}

SDL_Texture* Scene::texture(const std::string& name) {
    auto found = textures.find(name);
    if (found != textures.end()) return found->second.get();
    auto file = picture_asset(world.data, name);
    auto pixels = load_image_surface(file);
    Texture t(SDL_CreateTextureFromSurface(renderer, pixels.get()), SDL_DestroyTexture);
    check(t != nullptr);
    check(SDL_SetTextureScaleMode(t.get(), SDL_SCALEMODE_NEAREST));
    return textures.emplace(name, std::move(t)).first->second.get();
}

Point Scene::dimensions(const std::string& file) {
    auto* sheet = texture(file);
    return {sheet->w, sheet->h};
}

void Scene::blit(const std::string& file, int u, int v, int x, int y, int w, int h,
                 uint8_t opacity, float strength) {
    auto* sheet = texture(file);
    if (u < 0 || v < 0 || u + w > sheet->w || v + h > sheet->h)
        throw std::runtime_error("Sprite outside image");
    SDL_FRect src{float(u), float(v), float(w), float(h)};
    SDL_FRect dst{float(x), float(y), float(w), float(h)};
    auto paint = [&] { check(SDL_RenderTexture(renderer, sheet, &src, &dst)); };
    check(SDL_SetTextureAlphaMod(sheet, opacity));
    paint();
    if (strength > 0) {
        const auto& fx = world.effects;
        SDL_BlendMode mode;
        check(SDL_GetTextureBlendMode(sheet, &mode));
        check(SDL_SetTextureBlendMode(sheet, SDL_BLENDMODE_ADD));
        check(SDL_SetTextureAlphaMod(sheet, uint8_t(opacity * strength)));
        // Each SDL color multiplier fits in a byte. Split the additive
        // contribution into full and partial passes without wrapping.
        const int maximum = *std::max_element(fx.tint.begin(), fx.tint.end());
        for (int base = 0; base < maximum; base += 100) {
            auto tint = [&](int channel) {
                return uint8_t(std::clamp(fx.tint[channel] - base, 0, 100) * 255 / 100);
            };
            check(SDL_SetTextureColorMod(sheet, tint(0), tint(1), tint(2)));
            paint();
        }
        check(SDL_SetTextureColorMod(sheet, 255, 255, 255));
        check(SDL_SetTextureAlphaMod(sheet, opacity));
        check(SDL_SetTextureBlendMode(sheet, mode));
    }
}

SDL_FRect Scene::projection() const {
    const auto& fx = world.effects;
    const float zoom = fx.scale();
    const auto shift = fx.offset();
    return {640.f/world.config.width * (shift.x + fx.center.x * (1 - zoom)),
            480.f/world.config.height * (shift.y + fx.center.y * (1 - zoom)), 640 * zoom, 480 * zoom};
}

Point Scene::screen_cell(float x, float y) const {
    const auto rect = projection();
    const SDL_FPoint point{x, y};
    if (!SDL_PointInRectFloat(&point, &rect)) return {-1, -1};
    const int size = world.config.tile_size;
    float scale = rect.w / (world.config.width * (overview ? 2.f : 1.f));
    return {int(std::floor(((x - rect.x) / scale + camera.x) / size)),
            int(std::floor(((y - rect.y) / scale + camera.y) / size))};
}

void Scene::draw(SDL_FRect viewport, uint64_t now) {
    const int view_w = world.config.width * (overview ? 2 : 1);
    const int view_h = world.config.height * (overview ? 2 : 1);
    if (int64_t(view_w) * view_h > 16*1024*1024) throw std::runtime_error("Scene exceeds viewport budget");
    // Keep sprite copies at native resolution even when switching zoom levels.
    if (!canvas || canvas->w != view_w || canvas->h != view_h) {
        canvas.reset(SDL_CreateTexture(renderer, SDL_PIXELFORMAT_RGBA8888, SDL_TEXTUREACCESS_TARGET,
                                       view_w, view_h));
        check(canvas != nullptr);
        check(SDL_SetTextureScaleMode(canvas.get(), SDL_SCALEMODE_NEAREST));
    }
    check(SDL_SetRenderTarget(renderer, canvas.get()));
    check(SDL_SetRenderDrawColor(renderer, 8, 14, 20, 255));
    check(SDL_RenderClear(renderer));

    draw_map(view_w, view_h, now);
    check(SDL_SetRenderTarget(renderer, nullptr));
    auto target = projection();
    target.x += viewport.x;
    target.y += viewport.y;
    SDL_Rect clip{int(viewport.x), int(viewport.y), int(viewport.w), int(viewport.h)};
    check(SDL_SetRenderClipRect(renderer, &clip));
    const auto tone = world.effects.screen_tone();
    auto pass = [&](int offset) {
        auto channel = [&](int i) { return Uint8(std::clamp(tone[i]-offset,0,100)*255/100); };
        check(SDL_SetTextureColorMod(canvas.get(),channel(0),channel(1),channel(2)));
        check(SDL_RenderTexture(renderer, canvas.get(), nullptr, &target));
    };
    pass(0);
    // SDL's byte modulation caps at 100%. Add only the excess per channel.
    if (*std::max_element(tone.begin(),tone.end()) > 100) {
        SDL_BlendMode previous_blend;
        check(SDL_GetTextureBlendMode(canvas.get(),&previous_blend));
        check(SDL_SetTextureBlendMode(canvas.get(),SDL_BLENDMODE_ADD));
        pass(100);
        check(SDL_SetTextureBlendMode(canvas.get(),previous_blend));
    }
    check(SDL_SetRenderClipRect(renderer, nullptr));
}
} // namespace wolf
