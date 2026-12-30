#pragma once

#include "map_scene.hpp"
#include <SDL3/SDL.h>
#include <memory>
#include <unordered_map>

namespace wolf {
using Surface = std::unique_ptr<SDL_Surface, decltype(&SDL_DestroySurface)>;
Surface load_image_surface(const fs::path& path);

class Scene : public MapScene {
    using Texture = std::unique_ptr<SDL_Texture, decltype(&SDL_DestroyTexture)>;
    SDL_Renderer* renderer;
    Texture canvas{nullptr, SDL_DestroyTexture};
    std::unordered_map<std::string, Texture> textures;
    SDL_Texture* texture(const std::string& name);
    Point dimensions(const std::string& file) override;
    void blit(const std::string& file, int u, int v, int x, int y, int w, int h,
              uint8_t opacity, float flash) override;
    SDL_FRect projection() const;
public:
    bool overview = false;
    Scene(SDL_Renderer* r, fs::path data, Destination start);
    Scene(SDL_Renderer* r, World&& session) : MapScene(std::move(session)), renderer(r) {}
    void draw(SDL_FRect viewport, uint64_t now);
    Point screen_cell(float x, float y) const;
};
} // namespace wolf
