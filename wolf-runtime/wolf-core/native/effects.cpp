#include "world.hpp"
#include <algorithm>
#include <cmath>

namespace wolf {
float Effects::Animation::progress(uint64_t now) const {
    if (!length || now >= start + length) return 1;
    if (now <= start) return 0;
    return float(now - start) / float(length);
}

float Effects::scale() const {
    return std::lerp(from, to, zoom.progress(now));
}

std::array<int,3> Effects::screen_tone() const {
    auto result = tone_from;
    const float t = tone_change.progress(now);
    for (int i = 0; i < 3; ++i)
        result[i] += int((tone_to[i]-tone_from[i])*t);
    return result;
}

std::array<int,4> Effects::screen_flash() const {
    const auto remaining = screen_pulse.length - std::min(screen_pulse.length,now-screen_pulse.start);
    const int alpha = remaining ? int(255*remaining/screen_pulse.length) : 0;
    return {pulse_color[0],pulse_color[1],pulse_color[2],alpha};
}

bool Effects::animated() const {
    return tone_change.progress(now) < 1 || zoom.progress(now) < 1 || shake.progress(now) < 1 ||
           flash.progress(now) < 1 || vibration.progress(now) < 1 || screen_pulse.progress(now) < 1;
}

Point Effects::offset() const {
    if (now < shake.start || shake.progress(now) >= 1) return {};
    // Approximate the waveform with a triangle. Speed level five keeps
    // the previous eight-frame period. Native amplitudes still need comparison.
    const int phase = int(((now - shake.start) / 1000 * shake_speed) % 40);
    const int shift = int(std::lround((std::abs(phase - 20) - 10) * shake_power / 10.0));
    return shake_horizontal ? Point{shift,0} : Point{0,shift};
}

Point Effects::offset(int64_t actor) const {
    if (actor != vibrating || vibration.progress(now) >= 1) return {};
    const int sign = (now - vibration.start) / (1000 * interval) % 2 ? -1 : 1;
    return {sign * displacement.x, sign * displacement.y};
}

bool World::effect(const Command& cmd) {
    const auto& a = cmd.args;
    if (cmd.opcode == 151) {
        if ((a.size() != 2 && a.size() != 5) || (uint32_t(a[0]) >> 24) > 1) return false;
        const int duration = value(a[1]);
        if (duration < 0 || duration > 360000) return false;
        std::array<int,3> target = a.size() == 5
            ? std::array<int,3>{std::clamp(value(a[2]), 0, 200),
                                std::clamp(value(a[3]), 0, 200),
                                std::clamp(value(a[4]), 0, 200)}
            : std::array<int,3>{a[0]&255, (a[0]>>8)&255, (a[0]>>16)&255};
        const int peak = *std::max_element(target.begin(),target.end());
        if (peak > 200) return false;
        if (a[0] & 0x1000000) {
            // Approximate bright flashes with a bounded overlay. Normalize
            // the channels together so a green pulse doesn't clip to white.
            const int range = std::max(100,peak);
            for (size_t i = 0; i < target.size(); ++i)
                effects.pulse_color[i] = (target[i]*255+range-1)/range;
            effects.screen_pulse = {clock, uint64_t(duration+1)*1000};
            return true;
        }
        effects.tone_from = effects.screen_tone();
        effects.tone_to = target;
        effects.tone_change = {clock, uint64_t(duration)*1000};
        return true;
    }
    if (cmd.opcode == 280) {
        if (a.size() != 2) return false;
        const auto kind = uint32_t(a[0]) >> 8;
        const int power = a[0] & 15, speed = (a[0] >> 4) & 15;
        if (kind > 2 || power > 6 || speed > 6) return false;
        if (kind == 2) {
            effects.shake = {};
            return true;
        }
        const int frames_left = value(a[1]);
        if (frames_left < 0) return false;
        effects.shake_horizontal = kind == 1;
        effects.shake_power = power + 1;
        effects.shake_speed = speed + 1;
        effects.shake = {clock, uint64_t(frames_left) * 1000};
        return true;
    }
    if ((a.size() >= 3 && a.size() <= 8) && (a[0] & 15) == 0) {
        const int kind = (a[0] >> 4) & 15;
        const int duration = value(a[1]);
        const int first = value(a[2]);
        int last = a.size() >= 4 ? value(a[3]) : first;
        // Single-picture op=290 commands often leave the range-end argument at 0.
        if (last == 0 && first > 0) last = first;
        if (duration < 0 || duration > 360000) return false;
        const int p0 = a.size() > 4 ? value(a[4]) : 0;
        const int p1 = a.size() > 5 ? value(a[5]) : 0;
        const int p2 = a.size() > 6 ? value(a[6]) : 0;
        flush_pictures();
        const int now_frame = title_frame();
        if (kind == 0) { // Signed RGB flash decays independently to zero.
            if (p0 < -255 || p0 > 255 || p1 < -255 || p1 > 255 || p2 < -255 || p2 > 255) return false;
            for (auto& layer : startup_pictures)
                if (first <= layer.id && layer.id <= last) {
                    if (duration > 0) layer.flash_color = TitlePicture::Blink{now_frame,duration,{p0,p1,p2}};
                    else layer.flash_color.reset();
                }
            return true;
        }
        if (kind == 1) { // WOLF picture color addition: (0,0,0) is neutral.
            if (p0 < -255 || p0 > 255 || p1 < -255 || p1 > 255 || p2 < -255 || p2 > 255) return false;
            const std::array<int,3> addition{p0,p1,p2};
            for (auto& layer : startup_pictures) {
                if (first <= layer.id && layer.id <= last) {
                    if (duration > 0) layer.color_add_animation =
                        TitlePicture::Tint{now_frame,duration,layer.color_add,addition};
                    else { layer.color_add_animation.reset(); layer.color_add=addition; }
                }
            }
            return true;
        }
        if (kind == 2) { // DrawPositionShift (offset_x, offset_y)
            for (auto& layer : startup_pictures) {
                if (first <= layer.id && layer.id <= last) {
                    if (duration > 0)
                        layer.shift = TitlePicture::Shift{now_frame, duration, layer.offset_x, layer.offset_y, p0, p1};
                    else {
                        layer.shift.reset();
                        layer.offset_x = p0;
                        layer.offset_y = p1;
                    }
                }
            }
            return true;
        }
        if (kind == 5 || kind == 6) { // Blink A / repeating flash B
            if (p0 < -255 || p0 > 255 || p1 < -255 || p1 > 255 || p2 < -255 || p2 > 255) return false;
            for (auto& layer : startup_pictures) {
                if (first <= layer.id && layer.id <= last) {
                    if (duration > 0 && (p0 != 0 || p1 != 0 || p2 != 0))
                        layer.blink = TitlePicture::Blink{now_frame,duration,{p0,p1,p2},kind==6};
                    else layer.blink.reset();
                }
            }
            return true;
        }
        if (kind == 3 || kind == 4 || kind == 7 || (kind>=8 && kind<=10)) {
            if (std::abs(int64_t(p0))>1000000 || std::abs(int64_t(p1))>1000000) return false;
            if (kind==3 && (p2<0 || p2>1000000)) return false;
            if (kind==4 && (p2<0 || p2>1000000)) return false;
            if (kind==7 && (p2<0 || p2>360000)) return false;
            for (auto& layer:startup_pictures) if (first<=layer.id && layer.id<=last) {
                if(kind==3) {
                    if(duration>0&&p2>0) layer.shake=TitlePicture::Shake{now_frame,duration,p2,p0,p1};
                    else layer.shake.reset();
                } else if(kind==4) {
                    const int before=layer.zoom_percent(now_frame);
                    layer.pivot_zoom=TitlePicture::PivotZoom{now_frame,duration,before,p2,p0,p1};
                } else if(kind==7) {
                    if(duration>0) layer.pulse=TitlePicture::Pulse{now_frame,duration,p2,p0,p1};
                    else layer.pulse.reset();
                } else {
                    if(duration>0) layer.auto_pattern=TitlePicture::AutoPattern{now_frame,duration,kind,p0,p1};
                    else layer.auto_pattern.reset();
                }
            }
            return true;
        }
        // Older WOLF 2 projects ignore the newer codes 11..14.
        if (kind>=11 && kind<=14 && config.version>0 && config.version<300) return true;
        return false;
    }
    if (a.size() != 7 || a[3] != 0) return false;
    int duration = value(a[1]);
    if (duration < 0) return false;
    int x = value(a[4]), y = value(a[5]), z = value(a[6]);
    if (a[0] == 2 && !a[2]) {
        // Map zoom is a percentage. Both renderers project the original
        // viewport, so enlarging it does not allocate a scaled map buffer.
        if (z < 1 || z > 999999 || x < 0 || x > config.width || y < 0 || y > config.height) return false;
        effects.from = effects.scale();
        effects.to = float(z) / 100;
        effects.center = {x, y};
        effects.zoom = {clock, uint64_t(duration) * 1000};
        return true;
    }
    const int id = value(a[2]);
    if (id < Effects::player) return false;
    const int64_t target = id == -1 ? int64_t(event_id) : id;
    const bool missing_actor = id >= 0 && std::none_of(place.map.events.begin(), place.map.events.end(),
        [target](const Event& event) { return event.id == target; });
    if (a[0] == 1 || a[0] == 33) {
        // Additive character flash (0x01) and auto-flash/blink (0x21) gains can
        // exceed one full copy of the source sprite. Keep the gain until blending.
        if (x < 0 || x > 300 || y < 0 || y > 300 || z < 0 || z > 300) return false;
        if (missing_actor) return true;
        effects.tint = {x, y, z};
        effects.flashing = target;
        effects.flash = {clock, uint64_t(duration) * 1000};
        return true;
    }
    if (a[0] == 17) {
        if (!duration || duration > 600 || x < -64 || x > 64 || y < -64 || y > 64 ||
            z < 0 || z > 10000) return false;
        if (missing_actor) return true;
        effects.vibrating = target;
        effects.displacement = {x, y};
        effects.interval = duration;
        effects.vibration = {clock, uint64_t(duration) * z * 1000};
        return true;
    }
    return false;
}
} // namespace wolf
