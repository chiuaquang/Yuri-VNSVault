#include "map_scene.hpp"
#include "utf16_utf8.hpp"
#include "byte_lru.hpp"
#include "quad.hpp"
#include "optional_asset.hpp"
#include <jni.h>
#include <android/bitmap.h>
#include <android/log.h>
#include <android/imagedecoder.h>
#include <nlohmann/json.hpp>
#include <algorithm>
#include <array>
#include <chrono>
#include <cmath>
#include <numbers>
#include <fstream>
#include <memory>
#include <sstream>
#include <string_view>
#include <unordered_map>

namespace {
using namespace wolf;
using json = nlohmann::json;


JavaVM* java_vm = nullptr;
jclass text_codec = nullptr;
jmethodID decode_method = nullptr;
jmethodID auto_decode_method = nullptr;
jmethodID legacy_decode_method = nullptr;
jmethodID modern_decode_method = nullptr;
jmethodID alternate_filenames_method = nullptr;

std::string java_utf8(JNIEnv* env,jstring value) {
    const auto n=env->GetStringLength(value);
    const jchar* chars=env->GetStringChars(value,nullptr);
    if(!chars)throw std::runtime_error("Cannot read Android string");
    struct Release { JNIEnv* env; jstring value; const jchar* chars; ~Release(){env->ReleaseStringChars(value,chars);} } release{env,value,chars};
    return wolf::utf16_utf8(std::span<const jchar>(chars,static_cast<std::size_t>(n)));
}

std::string decode_with_java(std::span<const uint8_t> bytes, const char* charset) {
    if (!java_vm || !text_codec || !decode_method)
        throw std::runtime_error("Android text codec is not initialized");
    JNIEnv* env = nullptr;
    bool attached = false;
    const auto state = java_vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6);
    if (state == JNI_EDETACHED) {
        if (java_vm->AttachCurrentThread(&env, nullptr) != JNI_OK)
            throw std::runtime_error("Cannot attach text codec thread");
        attached = true;
    } else if (state != JNI_OK) {
        throw std::runtime_error("Unsupported JNI version for text codec");
    }
    const auto finish = [&]() {
        if (attached) java_vm->DetachCurrentThread();
    };
    jbyteArray input = env->NewByteArray(jsize(bytes.size()));
    jstring name = env->NewStringUTF(charset);
    if (!input || !name) {
        if (input) env->DeleteLocalRef(input);
        if (name) env->DeleteLocalRef(name);
        finish();
        throw std::runtime_error("Cannot allocate Android text codec input");
    }
    env->SetByteArrayRegion(input, 0, jsize(bytes.size()),
                            reinterpret_cast<const jbyte*>(bytes.data()));
    auto value = static_cast<jstring>(env->CallStaticObjectMethod(text_codec, decode_method,
                                                                   input, name));
    env->DeleteLocalRef(input);
    env->DeleteLocalRef(name);
    if (env->ExceptionCheck() || !value) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        if (value) env->DeleteLocalRef(value);
        finish();
        throw std::runtime_error("Android text codec failed");
    }
    try {
        auto result=java_utf8(env,value);
        env->DeleteLocalRef(value);finish();return result;
    }catch(...){env->DeleteLocalRef(value);finish();throw;}
}

std::string decode_auto_with_java(std::span<const uint8_t> bytes) {
    if (!java_vm || !text_codec || !auto_decode_method)
        throw std::runtime_error("Android text codec is not initialized");
    JNIEnv* env = nullptr;
    bool attached = false;
    const auto state = java_vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6);
    if (state == JNI_EDETACHED) {
        if (java_vm->AttachCurrentThread(&env, nullptr) != JNI_OK)
            throw std::runtime_error("Cannot attach text codec thread");
        attached = true;
    } else if (state != JNI_OK) {
        throw std::runtime_error("Unsupported JNI version for text codec");
    }
    const auto finish = [&]() {
        if (attached) java_vm->DetachCurrentThread();
    };
    jbyteArray input = env->NewByteArray(jsize(bytes.size()));
    if (!input) {
        finish();
        throw std::runtime_error("Cannot allocate Android text codec input");
    }
    env->SetByteArrayRegion(input, 0, jsize(bytes.size()),
                            reinterpret_cast<const jbyte*>(bytes.data()));
    auto value = static_cast<jstring>(env->CallStaticObjectMethod(text_codec, auto_decode_method,
                                                                   input));
    env->DeleteLocalRef(input);
    if (env->ExceptionCheck() || !value) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        if (value) env->DeleteLocalRef(value);
        finish();
        throw std::runtime_error("Android text codec failed");
    }
    try {
        auto result=java_utf8(env,value);
        env->DeleteLocalRef(value);finish();return result;
    }catch(...){env->DeleteLocalRef(value);finish();throw;}
}

std::vector<std::string> alternate_filenames_with_java(std::string_view name) {
    if (!java_vm || !text_codec || !alternate_filenames_method) return {};
    JNIEnv* env = nullptr;
    bool attached = false;
    const auto state = java_vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6);
    if (state == JNI_EDETACHED) {
        if (java_vm->AttachCurrentThread(&env, nullptr) != JNI_OK) return {};
        attached = true;
    } else if (state != JNI_OK) {
        return {};
    }
    const auto finish = [&]() {
        if (attached) java_vm->DetachCurrentThread();
    };
    if(name.size()>1024*1024){finish();return {};}
    jbyteArray input=env->NewByteArray(jsize(name.size()));
    if (!input) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        finish();
        return {};
    }
    env->SetByteArrayRegion(input,0,jsize(name.size()),reinterpret_cast<const jbyte*>(name.data()));
    auto array = static_cast<jobjectArray>(
        env->CallStaticObjectMethod(text_codec, alternate_filenames_method, input));
    env->DeleteLocalRef(input);
    if (env->ExceptionCheck() || !array) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        if (array) env->DeleteLocalRef(array);
        finish();
        return {};
    }
    std::vector<std::string> out;
    const jsize count = env->GetArrayLength(array);
    for (jsize i = 0; i < count; ++i) {
        auto item = static_cast<jstring>(env->GetObjectArrayElement(array, i));
        if (!item) continue;
        try { out.emplace_back(java_utf8(env,item)); }
        catch(...) { env->DeleteLocalRef(item);env->DeleteLocalRef(array);finish();throw; }
        env->DeleteLocalRef(item);
    }
    env->DeleteLocalRef(array);
    finish();
    return out;
}

bool looks_like_resource_name(std::span<const uint8_t> bytes) {
    static constexpr std::array<std::string_view, 9> suffixes = {
        ".png", ".jpg", ".jpeg", ".bmp", ".mps", ".ogg", ".wav", ".mp3", ".mid"};
    return std::any_of(suffixes.begin(), suffixes.end(), [&](std::string_view suffix) {
        return bytes.size() >= suffix.size() &&
               std::equal(suffix.begin(), suffix.end(), bytes.end() - suffix.size(),
                          [](char left, uint8_t right) { return static_cast<uint8_t>(left) == right; });
    });
}

// Text size queries run on the same host thread as the WOLF VM.
jclass caption_class=nullptr;
jmethodID caption_measure_method=nullptr;
std::array<int,2> measure_caption(const TitlePicture& spec) {
    JNIEnv* env=nullptr;
    if (!java_vm || !caption_class || !caption_measure_method ||
        java_vm->GetEnv(reinterpret_cast<void**>(&env),JNI_VERSION_1_6)!=JNI_OK)
        return {};
    json rows=json::array();
    for (const auto& row:spec.rows_text) {
        json runs=json::array();
        for (const auto& run:row.runs) {
            if (run.icon>=0) runs.push_back(json{{"icon",""}});
            else if (run.font) runs.push_back(json{{"text",run.text},{"font",run.font}});
            else runs.push_back(run.text);
        }
        rows.push_back({runs,row.size,row.x,row.y,row.align,row.spacing,row.outline,row.smooth,row.color});
    }
    const auto layout=json{spec.caption_width,spec.caption_height,rows}.dump();
    auto bytes=env->NewByteArray(jsize(layout.size()));
    if (!bytes) { if (env->ExceptionCheck()) env->ExceptionClear(); return {}; }
    env->SetByteArrayRegion(bytes,0,jsize(layout.size()),reinterpret_cast<const jbyte*>(layout.data()));
    jint size=env->CallStaticIntMethod(caption_class,caption_measure_method,bytes);
    env->DeleteLocalRef(bytes);
    if (env->ExceptionCheck()) { env->ExceptionClear();return {}; }
    return {int(uint32_t(size)>>16),int(uint32_t(size)&0xffff)};
}

void install_codecs(JNIEnv* env) {
    if (!java_vm && env->GetJavaVM(&java_vm) != JNI_OK)
        throw std::runtime_error("Cannot initialize Java VM");
    if (!text_codec) {
        auto local = env->FindClass("com/tyranor/runtime/wolf/TextCodec");
        if (!local) throw std::runtime_error("TextCodec class is unavailable");
        text_codec = static_cast<jclass>(env->NewGlobalRef(local));
        env->DeleteLocalRef(local);
        decode_method = env->GetStaticMethodID(text_codec, "decode",
                                               "([BLjava/lang/String;)Ljava/lang/String;");
        if (!decode_method) throw std::runtime_error("TextCodec.decode is unavailable");
        legacy_decode_method = env->GetStaticMethodID(text_codec, "decodeAuto", "([B)Ljava/lang/String;");
        modern_decode_method = env->GetStaticMethodID(text_codec, "decodeModern", "([B)Ljava/lang/String;");
        if (!legacy_decode_method || !modern_decode_method) throw std::runtime_error("TextCodec decoder unavailable");
        alternate_filenames_method = env->GetStaticMethodID(
            text_codec, "alternateFilenamesUtf8", "([B)[Ljava/lang/String;");
        if (!alternate_filenames_method)
            throw std::runtime_error("TextCodec.alternateFilenames is unavailable");
    }
    if (!caption_class) {
        auto local=env->FindClass("com/tyranor/runtime/wolf/CaptionRaster");
        if (!local) throw std::runtime_error("CaptionRaster class unavailable");
        caption_class=static_cast<jclass>(env->NewGlobalRef(local));
        env->DeleteLocalRef(local);
        if (!caption_class) throw std::runtime_error("CaptionRaster global reference failed");
        caption_measure_method=env->GetStaticMethodID(caption_class,"measureLayout","([B)I");
        if (!caption_measure_method) throw std::runtime_error("Caption measurement unavailable");
    }
    set_caption_measurer(measure_caption);
    auto_decode_method = legacy_decode_method; // reset for every session
    set_text_decoder([](std::span<const uint8_t> bytes) {
        return decode_auto_with_java(bytes);
    });
    set_filename_transcoder([](std::string_view name) {
        return alternate_filenames_with_java(name);
    });
    set_archive_name_decoder([](std::span<const uint8_t> bytes) {
        return decode_with_java(bytes, "Shift_JIS");
    });
}

Title read_title_with_codec(const fs::path& data,const fs::path& saves) {
    // WOLF 3.x plain Game.dat declares UTF-8 with its last header byte.
    // Unknown/encrypted headers keep the legacy heuristic. Do not alter files.
    constexpr std::array<uint8_t,10> utf8_header{0,'W',0,0,'O','L',0,'F','M',0x55};
    std::array<uint8_t,10> header{};
    std::ifstream stream(data/"BasicData/Game.dat",std::ios::binary);
    if (stream.read(reinterpret_cast<char*>(header.data()),header.size()) && header==utf8_header)
        auto_decode_method=modern_decode_method;
    else auto_decode_method=legacy_decode_method;
    return read_title(data,saves);
}

void overlay_game_dat(const fs::path& root, const fs::path& data) {
    const auto target = data / "BasicData/Game.dat";
    const auto source = root / "Game.dat";
    if (fs::is_regular_file(target) || !fs::is_regular_file(source)) return;
    fs::create_directories(target.parent_path());
    fs::copy_file(source, target, fs::copy_options::overwrite_existing);
}

fs::path prepare_data(const fs::path& root, const fs::path& cache) {
    const auto loose = root / "Data";
    if (fs::is_regular_file(loose / "BasicData/Game.dat") && fs::is_directory(loose / "MapData")) {
        // Loose source is immutable, including game-provided save files.
        if (fs::canonical(loose) != loose ||
            fs::canonical(loose / "BasicData") != loose / "BasicData" ||
            fs::canonical(loose / "MapData") != loose / "MapData")
            throw std::runtime_error("WOLF data contains a directory link");
        return loose;
    }
    const auto archive_path = root / "Data.wolf";
    if (!fs::is_regular_file(archive_path) || fs::is_symlink(archive_path))
        throw std::runtime_error("Không tìm thấy Data hoặc Data.wolf");
    // wolf-core reads the compressed archive into memory. Bound this path;
    // users can extract larger projects into loose game data without copying.
    if (fs::file_size(archive_path) > 512ull*1024*1024)
        throw std::runtime_error("Data.wolf vượt giới hạn 512 MiB; hãy giải nén Data trước");
    std::string key = std::to_string(fs::file_size(archive_path)) +
        ":" + std::to_string(static_cast<long long>(std::chrono::duration_cast<std::chrono::milliseconds>(fs::last_write_time(archive_path).time_since_epoch()).count()));
    const auto game_dat = root / "Game.dat";
    if (fs::is_regular_file(game_dat) && !fs::is_symlink(game_dat))
        key += ":" + std::to_string(fs::file_size(game_dat)) +
            ":" + std::to_string(static_cast<long long>(std::chrono::duration_cast<std::chrono::milliseconds>(fs::last_write_time(game_dat).time_since_epoch()).count()));
    std::uint64_t hash = 1469598103934665603ull;
    for (const auto byte : utf8(root)) {
        hash ^= static_cast<unsigned char>(byte);
        hash *= 1099511628211ull;
    }
    std::ostringstream name;
    name << "wolf-data-" << std::hex << hash;
    const auto cache_root = cache / "wolf-runtime" / name.str();
    const auto data = cache_root / "Data";
    const auto marker = cache_root / ".complete";
    const std::string stamp = "wolf-runtime-cache-v2\n" + key;
    if (fs::is_regular_file(marker) && fs::file_size(marker) <= 1024 &&
        fs::is_regular_file(data / "BasicData/Game.dat") && fs::is_directory(data / "MapData")) {
        std::ifstream saved(marker, std::ios::binary);
        const std::string old((std::istreambuf_iterator<char>(saved)), {});
        if (old == stamp) return data;
    }
    if (fs::exists(cache_root)) fs::remove_all(cache_root);
    fs::create_directories(cache_root);
    const auto archive = WolfArchive::open(archive_path);
    uint64_t total = 0;
    if (archive.entries().size() > 100000) throw std::runtime_error("Quá nhiều tệp WOLF");
    for (const auto& entry : archive.entries()) {
        if (entry.directory) continue;
        total += entry.size;
        if (entry.size > 128ull*1024*1024 || total > 2ull*1024*1024*1024)
            throw std::runtime_error("Archive WOLF vượt giới hạn giải nén");
    }
    try {
        archive.extract_to(data);
        if (!fs::is_symlink(game_dat)) overlay_game_dat(root, data);
        if (!fs::is_regular_file(data / "BasicData/Game.dat") || !fs::is_directory(data / "MapData"))
            throw std::runtime_error("Data.wolf không có dữ liệu game WOLF hợp lệ");
    } catch (...) { fs::remove_all(cache_root); throw; }
    std::ofstream complete(marker, std::ios::binary);
    complete << stamp;
    if (!complete) throw std::runtime_error("无法写入 WOLF 缓存标记");
    return data;
}

struct Image {
    int w, h;
    std::vector<uint32_t> pixels;
    Image(JNIEnv* env, const std::string& layout) {
        if (env->PushLocalFrame(4) != JNI_OK) throw std::runtime_error("Caption allocation failed");
        struct LocalFrame {
            JNIEnv* env;
            ~LocalFrame() { env->PopLocalFrame(nullptr); }
        } frame{env};
        auto cls = env->FindClass("com/tyranor/runtime/wolf/CaptionRaster");
        if (!cls) throw std::runtime_error("CaptionRaster unavailable");
        auto method = env->GetStaticMethodID(cls,"render","([B)Landroid/graphics/Bitmap;");
        if (!method) throw std::runtime_error("CaptionRaster.render unavailable");
        auto bytes = env->NewByteArray(jsize(layout.size()));
        if (!bytes) throw std::runtime_error("Caption allocation failed");
        env->SetByteArrayRegion(bytes,0,jsize(layout.size()),reinterpret_cast<const jbyte*>(layout.data()));
        auto bitmap = env->CallStaticObjectMethod(cls,method,bytes);
        AndroidBitmapInfo info{};
        if (env->ExceptionCheck() || !bitmap || AndroidBitmap_getInfo(env,bitmap,&info) ||
            info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || !info.width || !info.height ||
            uint64_t(info.width)*info.height > 2*1024*1024)
            throw std::runtime_error("Invalid caption bitmap");
        w = int(info.width);
        h = int(info.height);
        pixels.resize(w*h);
        void* src = nullptr;
        if (AndroidBitmap_lockPixels(env,bitmap,&src)) throw std::runtime_error("Caption pixels unavailable");
        for (int y = 0; y < h; ++y)
            std::copy_n(static_cast<const uint32_t*>(src)+y*(info.stride/4),w,pixels.data()+y*w);
        AndroidBitmap_unlockPixels(env,bitmap);
    }
    explicit Image(const fs::path& path) {
        const auto n = fs::file_size(path);
        if (!n || n > 16 * 1024 * 1024) throw std::runtime_error("Invalid PNG size");
        std::vector<char> bytes(static_cast<size_t>(n));
        std::ifstream in(path, std::ios::binary);
        if (!in.read(bytes.data(), bytes.size())) throw std::runtime_error("Cannot read image");
        AImageDecoder* raw = nullptr;
        if (AImageDecoder_createFromBuffer(bytes.data(), bytes.size(), &raw))
            throw std::runtime_error("Invalid image");
        std::unique_ptr<AImageDecoder, decltype(&AImageDecoder_delete)> decoder(raw, AImageDecoder_delete);
        auto header = AImageDecoder_getHeaderInfo(raw);
        w = AImageDecoderHeaderInfo_getWidth(header);
        h = AImageDecoderHeaderInfo_getHeight(header);
        if (!valid_texture_size(w,h))
            throw std::runtime_error("Unsupported image dimensions: " + std::to_string(w) +
                                     "x" + std::to_string(h));
        if (AImageDecoder_setAndroidBitmapFormat(raw, ANDROID_BITMAP_FORMAT_RGBA_8888))
            throw std::runtime_error("Unsupported image pixel format");
        pixels.resize(w * h);
        if (AImageDecoder_decodeImage(raw, pixels.data(), w * 4, pixels.size() * 4))
            throw std::runtime_error("Image decode failed");
    }
};

struct Buffer {
    JNIEnv* env;
    jobject bitmap;
    uint32_t* pixels;
    int stride, width, height;
    Buffer(JNIEnv* e, jobject b, const Startup& startup)
        : env(e), bitmap(b), width(startup.width), height(startup.height) {
        AndroidBitmapInfo info{};
        void* dst = nullptr;
        if (AndroidBitmap_getInfo(e, b, &info) || info.width != uint32_t(width) || info.height != uint32_t(height) ||
            info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || AndroidBitmap_lockPixels(e, b, &dst))
            throw std::runtime_error("Cannot draw into bitmap");
        pixels = static_cast<uint32_t*>(dst);
        stride = int(info.stride / 4);
        // Session decides whether this frame starts from a previous
        // captured backdrop (command 177) or an ordinary cleared bitmap.
    }
    ~Buffer() { AndroidBitmap_unlockPixels(env, bitmap); }
};

inline int div255(int v) {
    // Bit-exact for all 0 <= v <= 65025 (255 * 255).
    return (v + 1 + (v >> 8)) >> 8;
}

class AndroidScene final : public MapScene {
    std::unordered_map<std::string, Image> textures;
    std::unordered_map<std::string, uint64_t> touched;
    uint64_t texture_tick = 0;
    std::string last_texture_name;
    const Image* last_texture = nullptr;
    std::vector<uint32_t> map_pixels;
    std::vector<int> source_x;
    size_t bytes = 0;
    Buffer* frame = nullptr;

    // Project the map before compositing screen-space pictures and text.
    void project_map(Buffer& target) {
        const auto& fx = world.effects;
        const auto shift = fx.offset();
        const float zoom = fx.scale();
        if (zoom == 1 && !shift.x && !shift.y) return;
        const int w = target.width, h = target.height;
        map_pixels.resize(size_t(w)*h);
        for (int y = 0; y < h; ++y)
            std::copy_n(target.pixels+y*target.stride,w,map_pixels.data()+y*w);
        auto source = [zoom](int pixel, int center, int offset) {
            return int(std::floor(center+(pixel+0.5f-offset-center)/zoom));
        };
        source_x.resize(w);
        for (int x = 0; x < w; ++x) source_x[x] = source(x,fx.center.x,shift.x);
        for (int y = 0; y < h; ++y) {
            auto* row = target.pixels + y*target.stride;
            const int sy = source(y,fx.center.y,shift.y);
            for (int x = 0; x < w; ++x) {
                const int sx = source_x[x];
                row[x] = sx >= 0 && sx < w && sy >= 0 && sy < h
                    ? map_pixels[sy*w+sx] : 0xff140e08u;
            }
        }
    }

    const Image& texture(const std::string& file) {
        if (last_texture && last_texture_name == file) { touched[file] = ++texture_tick; return *last_texture; }
        auto it = textures.find(file);
        if (it != textures.end()) {
            touched[file] = ++texture_tick;
            last_texture_name = file;
            last_texture = &it->second;
            return it->second;
        }
        Image image(picture_asset(world.data, file));
        constexpr size_t budget = 96ull * 1024 * 1024;
        const size_t cost = image.pixels.size() * sizeof(uint32_t);
        if (cost > budget) throw std::runtime_error("Ảnh vượt giới hạn bộ nhớ WOLF");
        while (!touched.empty() && bytes > budget - cost) {
            const auto victim = std::min_element(touched.begin(),touched.end(),
                [](const auto& a,const auto& b) { return a.second < b.second; });
            const auto old = textures.find(victim->first);
            if (old != textures.end()) {
                if (last_texture == &old->second) last_texture = nullptr;
                bytes -= old->second.pixels.size() * sizeof(uint32_t);
                textures.erase(old);
            }
            touched.erase(victim);
        }
        bytes += cost;
        auto [inserted, _] = textures.emplace(file, std::move(image));
        touched[file] = ++texture_tick;
        last_texture_name = file;
        last_texture = &inserted->second;
        return inserted->second;
    }
    Point dimensions(const std::string& file) override {
        auto& sheet = texture(file);
        return {sheet.w, sheet.h};
    }
    void blit(const std::string& file, int u, int v, int x, int y, int w, int h,
              uint8_t opacity, float flash) override {
        const auto& sheet = texture(file);
        if (u < 0 || v < 0 || u+w > sheet.w || v+h > sheet.h)
            throw std::runtime_error("Sprite outside image");
        const int j0 = std::max(0, -y), j1 = std::min(h, frame->height - y);
        const int i0 = std::max(0, -x), i1 = std::min(w, frame->width - x);
        if (j0 >= j1 || i0 >= i1) return;
        // AImageDecoder gives premultiplied RGBA. The map target is always opaque.
        if (opacity == 255 && !flash) {
            for (int j = j0; j < j1; ++j) {
                auto* row = frame->pixels + (y + j) * frame->stride + x;
                const auto* src = sheet.pixels.data() + (v + j) * sheet.w + u;
                for (int i = i0; i < i1; ++i) {
                    const uint32_t p = src[i];
                    const uint32_t a = p >> 24;
                    if (!a) continue;
                    if (a == 255) { row[i] = p; continue; }
                    const int remain = 255 - int(a);
                    const uint32_t d = row[i];
                    const uint32_t r = std::min(255, int(p & 255) + div255(int(d & 255) * remain));
                    const uint32_t g = std::min(255, int((p >> 8) & 255) + div255(int((d >> 8) & 255) * remain));
                    const uint32_t b = std::min(255, int((p >> 16) & 255) + div255(int((d >> 16) & 255) * remain));
                    row[i] = 0xff000000u | r | (g << 8) | (b << 16);
                }
            }
            return;
        }
        const int op = opacity;
        for (int j = j0; j < j1; ++j) {
            auto* row = frame->pixels + (y + j) * frame->stride + x;
            const auto* src = sheet.pixels.data() + (v + j) * sheet.w + u;
            for (int i = i0; i < i1; ++i) {
                const uint32_t p = src[i];
                const int a = int(p >> 24);
                if (!a) continue;
                const int remain = 255 - div255(a * op);
                const uint32_t d = row[i];
                int r = int(p & 255) * op;
                int g = int((p >> 8) & 255) * op;
                int b = int((p >> 16) & 255) * op;
                if (flash) {
                    r += int(r * flash * world.effects.tint[0] / 100);
                    g += int(g * flash * world.effects.tint[1] / 100);
                    b += int(b * flash * world.effects.tint[2] / 100);
                }
                const uint32_t dr = std::min(255, div255(r + int(d & 255) * remain));
                const uint32_t dg = std::min(255, div255(g + int((d >> 8) & 255) * remain));
                const uint32_t db = std::min(255, div255(b + int((d >> 16) & 255) * remain));
                row[i] = 0xff000000u | dr | (dg << 8) | (db << 16);
            }
        }
    }
public:
    using MapScene::MapScene;
    // MapScene owns the VM, follower trail and in-flight movement. Never
    // copy the locked Android bitmap or decoded texture cache into a slot.
    explicit AndroidScene(const AndroidScene& source) : MapScene(source) {}
    Point rendered_camera() const { return camera; }
    void draw(Buffer& target, uint64_t now) {
        frame = &target;
        draw_map(target.width, target.height, now);
        project_map(target);
        apply_tone(target,world.effects.screen_tone());
        frame = nullptr;
    }
    static void apply_tone(Buffer& target, const std::array<int,3>& tone) {
        if (tone == std::array<int,3>{100,100,100}) return;
        uint8_t lut[3][256];
        for (int c = 0; c < 3; ++c) {
            const int t = tone[c];
            for (int v = 0; v < 256; ++v) lut[c][v] = uint8_t(std::min(255, v * t / 100));
        }
        for (int y = 0; y < target.height; ++y) {
            auto* row = target.pixels + y * target.stride;
            for (int x = 0; x < target.width; ++x) {
                const uint32_t p = row[x];
                row[x] = 0xff000000u
                    | uint32_t(lut[0][p & 255])
                    | (uint32_t(lut[1][(p >> 8) & 255]) << 8)
                    | (uint32_t(lut[2][(p >> 16) & 255]) << 16);
            }
        }
    }
};

struct Session {
    // Error checkpoints contain only constant labels and bounded numeric IDs.
    enum class Diagnostic { bitmap, input, vm, transition, audio, map, layer, caption, texture, json };
    Diagnostic diagnostic = Diagnostic::bitmap;
    int diagnostic_picture = -1;
    const char* diagnostic_stage() const {
        switch (diagnostic) {
            case Diagnostic::bitmap: return "bitmap";
            case Diagnostic::input: return "input";
            case Diagnostic::vm: return "vm";
            case Diagnostic::transition: return "transition";
            case Diagnostic::audio: return "audio";
            case Diagnostic::map: return "map";
            case Diagnostic::layer: return "layer";
            case Diagnostic::caption: return "caption";
            case Diagnostic::texture: return "texture";
            case Diagnostic::json: return "json";
        }
        return "unknown";
    }
#ifdef WOLF_PERF_LOG
    struct PerfStats {
        int frames = 0;
        int64_t vm_us = 0, map_us = 0, pic_us = 0, json_us = 0, total_us = 0, max_us = 0;
        int64_t top_pic_us = 0;
        int top_pic_id = -1, top_pic_blend = 0, top_pic_angle = 0, top_pic_dw = 0, top_pic_dh = 0;
    } perf;
#endif
    bool pending_text_ready = false;
    std::string pending_text;
    uint16_t held_keys = 0;
    std::optional<World> opening;
    int chosen_at = 0;
    wolf::ByteLru<std::string,Image> textures{96ull*1024*1024,4096};
    // A missing optional picture must not terminate the interpreter. Cache
    // failed lookups briefly; still recheck so newly created files can appear.
    OptionalAssetRetry missing_pictures;
    std::map<int,std::string> icons;
    json text_runs(const std::vector<TextRun>& runs) {
        json result = json::array();
        for (const auto& run : runs) {
            if (run.icon < 0) {
                if (run.font == 0) result.push_back(run.text);
                else result.push_back(json{{"text",run.text},{"font",run.font}});
                continue;
            }
            if (!icons.contains(run.icon) && icons.size() >= 1024) {
                result.push_back(run.font ? json{{"icon",""},{"font",run.font}} : json{{"icon",""}});
                continue;
            }
            auto [it, added] = icons.try_emplace(run.icon);
            if (added) {
                try {
                    it->second = utf8(icon_asset(data,run.icon));
                } catch (const std::exception& error) {
                    __android_log_print(ANDROID_LOG_WARN,"WolfRuntime","Icon %d: %s",run.icon,error.what());
                }
            }
            result.push_back(run.font ? json{{"icon",it->second},{"font",run.font}}
                                      : json{{"icon",it->second}});
        }
        return result;
    }
    wolf::ByteLru<std::string,Image> captions{8ull*1024*1024,128};
    static size_t image_bytes(const Image& image) { return image.pixels.size()*sizeof(uint32_t); }
    const Image& caption(JNIEnv* env, const TitlePicture& spec) {
        json rows = json::array();
        for (const auto& row : spec.rows_text)
            rows.push_back({text_runs(row.runs),row.size,row.x,row.y,row.align,row.spacing,row.outline,row.smooth,row.color});
        const auto key = json{spec.caption_width,spec.caption_height,rows}.dump();
        return captions.get(key,[&]{ return Image(env,key); },image_bytes);
    }
    const Image& texture(const std::string& name) {
        return textures.get(name,[&]{ return Image(picture_asset(data,name)); },image_bytes);
    }

    fs::path game_root;
    fs::path data;
    Title title;
    std::unique_ptr<World> menu;
    std::optional<Image> fog;
    std::optional<uint64_t> started;
    size_t selected = 0, intro = 0, title_sound = 0;
    std::optional<Branch> branch;
    std::unique_ptr<AndroidScene> scene;
#ifdef WOLF_DEBUG
    std::unique_ptr<AndroidScene> checkpoint;
    bool replay_mode;
    bool quest_preview;

    // A live title or prologue may already be running its own event VM
    // before the first map scene is created. Never inspect a stale snapshot.
    World& replay_world() {
        if (replay_mode) {
            if (scene) return scene->world;
            if (opening) return *opening;
            if (menu) return *menu;
        }
        throw std::runtime_error("Variable check requires an active replay");
    }

    // Persisted replays must never overwrite a player's ordinary slots.
    static fs::path save_directory(const fs::path& cache, const fs::path& path,
                                   bool quest, bool replay, int profile) {
        if (quest || (replay && profile < 0)) return {};
        const auto root = cache.parent_path() / "files";
        if (!replay) return game_save_dir(root / "wolf-saves", path);
        auto base = root / "wolf-replay-saves";
        if (profile > 0) base /= "profile-" + std::to_string(profile);
        return game_save_dir(base, path);
    }

#else
    static constexpr bool replay_mode = false;
    static constexpr bool quest_preview = false;
    static fs::path save_directory(const fs::path& cache, const fs::path& path, bool, bool, int) {
        return game_save_dir(cache.parent_path() / "files" / "wolf-saves", path);
    }
#endif
    Session(fs::path path, fs::path cache, fs::path saves, bool quest, bool replay, int profile)
        : game_root(path), data(prepare_data(path, cache)),
          title(read_title_with_codec(data, saves)),
          selected(title.selection)
#ifdef WOLF_DEBUG
          , replay_mode(replay), quest_preview(quest)
#endif
    {
        prepare_title();
    }

    std::string diagnostic_context() const {
        const World* w = scene ? &scene->world : opening ? &*opening : menu.get();
        const auto loc = w ? w->last_command : World::CommandLocation{};
        return std::string("stage=")+diagnostic_stage()+
            " map="+std::to_string(w ? w->place.map_id : -1)+
            " frame="+std::to_string(w ? w->title_frame() : -1)+
            " event="+std::to_string(loc.owner)+
            " pc="+std::to_string(loc.pc)+
            " op="+std::to_string(loc.opcode)+
            " pic="+std::to_string(diagnostic_picture);
    }

    json window_art;
    json font_specs;

    json window_image(const WindowImage& image) const {
        if (image.file.empty()) return nullptr;
        try {
            const auto path = picture_asset(data,image.file);
            const auto [width,height] = image_dimensions(path);
            if (image.frames < 1 || image.frames > 1024 ||
                width < 1 || width > 4096 || height < 1 || height > 8192 ||
                height < image.frames || height % image.frames != 0 ||
                int64_t(width)*height > 1024*1024 || fs::file_size(path) > 4*1024*1024)
                throw std::runtime_error("Invalid window image dimensions or file size");
            return json::array({utf8(path),image.frames});
        } catch (const std::exception& error) {
            __android_log_print(ANDROID_LOG_WARN,"WolfRuntime","Window image %s: %s",
                                image.file.c_str(),error.what());
            return nullptr;
        }
    }

    void prepare_title() {
        const auto& art = title.window_art;
        window_art = {{"pause",window_image(art.pause)},{"frame",window_image(art.frame)},
                      {"cursor",window_image(art.cursor)},{"configured",art.configured}};
        const auto faces = resolve_font_faces({game_root, data}, title.startup.fonts);
        font_specs = json::array();
        for (size_t i = 0; i < faces.size(); ++i)
            font_specs.push_back({{"name",title.startup.fonts[i]},
                                  {"path",faces[i].empty() ? std::string{} : utf8(faces[i])}});
        if (int64_t(title.startup.width)*title.startup.height > 4096*2160)
            throw std::runtime_error("WOLF frame exceeds Android texture budget");
        missing_pictures.clear();
        for (const auto& picture : title.initial_pictures) {
            if (picture.file.empty() || picture.file.starts_with('<') || picture.opacity==0) continue;
            try { texture(picture.file); }
            catch (const fs::filesystem_error& error) {
                if (!optional_asset_missing(error)) throw;
                // Visible missing layers are reported by draw_layers.
            }
        }
        fog.reset();
        if (!title.fog.file.empty()) {
            const auto suffix = title.fog.file.ends_with(".jpg") ? ".jpg" : ".png";
            fog.emplace(asset(data, title.fog.file, suffix));
        }
    }

    // AImageDecoder already premultiplies the source channels by pixel alpha.
    struct BlendLut {
        uint8_t src[3][256];
        uint8_t alpha[256];
        bool identity;
        BlendLut(int opacity, const std::array<int,3>& tone)
            : identity(opacity == 255 && tone == std::array<int,3>{100,100,100}) {
            for (int v = 0; v < 256; ++v) {
                alpha[v] = uint8_t(div255(v * opacity));
                for (int c = 0; c < 3; ++c)
                    src[c][v] = uint8_t(std::min(255, v * opacity * tone[c] / 25500));
            }
        }
    };
    static inline void blend_lut(uint32_t& dst, uint32_t src, int mode, const BlendLut& lut) {
        const uint32_t sa = src >> 24;
        if (!sa) return;
        if (mode == 0 && sa == 255 && lut.identity) {
            dst = src;
            return;
        }
        const int a = lut.alpha[sa];
        const int sr = lut.src[0][src & 255];
        const int sg = lut.src[1][(src >> 8) & 255];
        const int sb = lut.src[2][(src >> 16) & 255];
        const uint32_t d = dst;
        const int dr = int(d & 255), dg = int((d >> 8) & 255), db = int((d >> 16) & 255);
        int rr, rg, rb;
        if (mode == 0) {
            const int inv = 255 - a;
            rr = std::min(255, sr + div255(dr * inv));
            rg = std::min(255, sg + div255(dg * inv));
            rb = std::min(255, sb + div255(db * inv));
        } else if (mode == 1) {
            rr = std::min(255, dr + sr);
            rg = std::min(255, dg + sg);
            rb = std::min(255, db + sb);
        } else if (mode == 2) {
            rr = std::max(0, dr - sr);
            rg = std::max(0, dg - sg);
            rb = std::max(0, db - sb);
        } else {
            const int inv = 255 - a;
            rr = std::min(255, div255(dr * (inv + sr) + 127));
            rg = std::min(255, div255(dg * (inv + sg) + 127));
            rb = std::min(255, div255(db * (inv + sb) + 127));
        }
        dst = 0xff000000u | uint32_t(rr) | (uint32_t(rg) << 8) | (uint32_t(rb) << 16);
    }
    // Tight row-level blenders so ARM64 Clang -O2 eliminates per-pixel mode branches and can vectorize.
    static void blend_row_direct(uint32_t* __restrict dst, const uint32_t* __restrict src,
                                 int count, int opacity, int mode, const std::array<int,3>& tone,
                                 const BlendLut& lut) {
        if (mode == 0 && lut.identity) {
            for (int i = 0; i < count; ++i) {
                const uint32_t s = src[i];
                const uint32_t a = s >> 24;
                if (!a) continue;
                if (a == 255) { dst[i] = s; continue; }
                const int inv = 255 - int(a);
                const uint32_t d = dst[i];
                const uint32_t r = std::min(255, int(s & 255) + div255(int(d & 255) * inv));
                const uint32_t g = std::min(255, int((s >> 8) & 255) + div255(int((d >> 8) & 255) * inv));
                const uint32_t b = std::min(255, int((s >> 16) & 255) + div255(int((d >> 16) & 255) * inv));
                dst[i] = 0xff000000u | r | (g << 8) | (b << 16);
            }
            return;
        }
        if (mode == 0 && tone == std::array<int,3>{100,100,100}) {
            for (int i = 0; i < count; ++i) {
                const uint32_t s = src[i];
                const uint32_t sa = s >> 24;
                if (!sa) continue;
                const int inv = 255 - div255(int(sa) * opacity);
                const uint32_t d = dst[i];
                const uint32_t r = std::min(255, div255(int(s & 255) * opacity + int(d & 255) * inv));
                const uint32_t g = std::min(255, div255(int((s >> 8) & 255) * opacity + int((d >> 8) & 255) * inv));
                const uint32_t b = std::min(255, div255(int((s >> 16) & 255) * opacity + int((d >> 16) & 255) * inv));
                dst[i] = 0xff000000u | r | (g << 8) | (b << 16);
            }
            return;
        }
        if (mode == 0) {
            for (int i = 0; i < count; ++i) {
                const uint32_t s = src[i];
                const uint32_t sa = s >> 24;
                if (!sa) continue;
                const int inv = 255 - lut.alpha[sa];
                const uint32_t d = dst[i];
                const uint32_t r = std::min(255, int(lut.src[0][s & 255]) + div255(int(d & 255) * inv));
                const uint32_t g = std::min(255, int(lut.src[1][(s >> 8) & 255]) + div255(int((d >> 8) & 255) * inv));
                const uint32_t b = std::min(255, int(lut.src[2][(s >> 16) & 255]) + div255(int((d >> 16) & 255) * inv));
                dst[i] = 0xff000000u | r | (g << 8) | (b << 16);
            }
        } else if (mode == 1) {
            for (int i = 0; i < count; ++i) {
                const uint32_t s = src[i];
                if (!(s >> 24)) continue;
                const uint32_t d = dst[i];
                const uint32_t r = std::min(255, int(d & 255) + int(lut.src[0][s & 255]));
                const uint32_t g = std::min(255, int((d >> 8) & 255) + int(lut.src[1][(s >> 8) & 255]));
                const uint32_t b = std::min(255, int((d >> 16) & 255) + int(lut.src[2][(s >> 16) & 255]));
                dst[i] = 0xff000000u | r | (g << 8) | (b << 16);
            }
        } else if (mode == 2) {
            for (int i = 0; i < count; ++i) {
                const uint32_t s = src[i];
                if (!(s >> 24)) continue;
                const uint32_t d = dst[i];
                const uint32_t r = std::max(0, int(d & 255) - int(lut.src[0][s & 255]));
                const uint32_t g = std::max(0, int((d >> 8) & 255) - int(lut.src[1][(s >> 8) & 255]));
                const uint32_t b = std::max(0, int((d >> 16) & 255) - int(lut.src[2][(s >> 16) & 255]));
                dst[i] = 0xff000000u | r | (g << 8) | (b << 16);
            }
        } else {
            for (int i = 0; i < count; ++i) {
                const uint32_t s = src[i];
                const uint32_t sa = s >> 24;
                if (!sa) continue;
                const int inv = 255 - lut.alpha[sa];
                const uint32_t d = dst[i];
                const uint32_t r = std::min(255, div255(int(d & 255) * (inv + int(lut.src[0][s & 255])) + 127));
                const uint32_t g = std::min(255, div255(int((d >> 8) & 255) * (inv + int(lut.src[1][(s >> 8) & 255])) + 127));
                const uint32_t b = std::min(255, div255(int((d >> 16) & 255) * (inv + int(lut.src[2][(s >> 16) & 255])) + 127));
                dst[i] = 0xff000000u | r | (g << 8) | (b << 16);
            }
        }
    }
    // Constant-color scanline: the RGB/opacity conversion is invariant
    // across every destination pixel. Precompute once, including mode.
    static void blend_solid_row(uint32_t* dst,int count,uint32_t src,int mode,const BlendLut& lut) {
        const int sa=src>>24;
        if (!sa) return;
        const int a=lut.alpha[sa], inv=255-a;
        const int r=lut.src[0][src&255],g=lut.src[1][(src>>8)&255],b=lut.src[2][(src>>16)&255];
        if (mode==0 && a==255) {
            std::fill_n(dst,count,0xff000000u|uint32_t(r)|(uint32_t(g)<<8)|(uint32_t(b)<<16));
            return;
        }
        if (mode==3) {
            const int mr=inv+r,mg=inv+g,mb=inv+b;
            for(int i=0;i<count;++i) {
                const auto d=dst[i];
                const uint32_t rr=std::min(255,div255(int(d&255)*mr+127));
                const uint32_t gg=std::min(255,div255(int((d>>8)&255)*mg+127));
                const uint32_t bb=std::min(255,div255(int((d>>16)&255)*mb+127));
                dst[i]=0xff000000u|rr|(gg<<8)|(bb<<16);
            }
        } else {
            for(int i=0;i<count;++i) blend_lut(dst[i],src,mode,lut);
        }
    }

    static void blend(uint32_t& dst, uint32_t src, int opacity, int mode,
                      const std::array<int,3>& tone = {100,100,100}) {
        if (!(src >> 24) || !opacity) return;
        if (mode == 0 && opacity == 255 && (src >> 24) == 255 &&
            tone == std::array<int,3>{100,100,100}) {
            dst = src;
            return;
        }
        const int alpha = div255(int(src >> 24) * opacity);
        uint32_t result = 0xff000000u;
        for (int shift : {0, 8, 16}) {
            int d = (dst >> shift) & 255;
            int s = std::min(255, int((src >> shift) & 255) * opacity * tone[shift/8] / 25500);
            int value = mode == 1 ? d+s : mode == 2 ? d-s :
                        mode == 3 ? div255(d*(255-alpha+s)+127) : s+div255(d*(255-alpha));
            result |= uint32_t(std::clamp(value, 0, 255)) << shift;
        }
        dst = result;
    }

    std::vector<int> layer_columns;
    std::vector<uint32_t> layer_row;
    std::vector<uint32_t> frozen_backdrop;
    bool previous_frame_valid=false;
    bool prepare_backdrop(Buffer& screen,const World* current) {
        const bool freeze=current && current->freeze_nonpictures();
        const size_t count=size_t(screen.width)*screen.height;
        if (freeze && frozen_backdrop.empty() && previous_frame_valid) {
            frozen_backdrop.resize(count);
            for(int y=0;y<screen.height;++y)
                std::copy_n(screen.pixels+y*screen.stride,screen.width,frozen_backdrop.data()+size_t(y)*screen.width);
        }
        if (!freeze) frozen_backdrop.clear();
        if (freeze && frozen_backdrop.size()==count) {
            for(int y=0;y<screen.height;++y)
                std::copy_n(frozen_backdrop.data()+size_t(y)*screen.width,screen.width,screen.pixels+y*screen.stride);
            return true;
        }
        for(int y=0;y<screen.height;++y)
            std::fill_n(screen.pixels+y*screen.stride,screen.width,0xff140e08u);
        return false;
    }
    bool draw_layers(Buffer& screen, int tick, json& out, const World* vm, bool preserved=false) {
        const auto& config = title.startup;
        const int width = screen.width, height = screen.height;
        // Buffer is always at the game's logical resolution. Clip only the
        // destination; sampling must stay relative to the original origin.
        const auto clip_x = [width](int64_t x) { return int(std::clamp<int64_t>(x,0,width)); };
        const auto clip_y = [height](int64_t y) { return int(std::clamp<int64_t>(y,0,height)); };
        bool active = tick < title.menu_frame;
        if (!preserved && (!vm || !vm->on_map())) {
            for (int y = 0; y < height; ++y)
                std::fill_n(screen.pixels + y * screen.stride, width, 0xff000000u);
        }
        auto draw_fog = [&] {
            if (!fog || (vm && !vm->fog_enabled())) return;
            const auto& f = title.fog;
            active |= f.speed_x != 0 || f.speed_y != 0;
            auto offset = [tick](int speed, int period) {
                return int(int64_t(tick) * speed / 100 % period);
            };
            const auto dx = offset(f.speed_x, fog->w), dy = offset(f.speed_y, fog->h);
            const BlendLut lut(std::clamp(f.opacity, 0, 255), {100, 100, 100});
            const int mode = f.blend;
            auto& sx_map=layer_columns; sx_map.resize(static_cast<size_t>(width));
            for (int x = 0; x < width; ++x)
                sx_map[size_t(x)] = (x * config.width / width - dx + fog->w) % fog->w;
            auto& tmp_row=layer_row; tmp_row.resize(static_cast<size_t>(width));
            const int fog_op = std::clamp(f.opacity, 0, 255);
            const std::array<int,3> unit_tone = {100, 100, 100};
            for (int y = 0; y < height; ++y) {
                const int sy = (y * config.height / height - dy + fog->h) % fog->h;
                const auto* src_row = fog->pixels.data() + sy * fog->w;
                for (int x = 0; x < width; ++x) tmp_row[size_t(x)] = src_row[sx_map[size_t(x)]];
                blend_row_direct(screen.pixels + y * screen.stride, tmp_row.data(),
                                 width, fog_op, mode, unit_tone, lut);
            }
        };
        bool fog_drawn = false;
        const int frame = vm ? vm->title_frame() : tick;
        for (const auto& spec : vm ? vm->layers() : title.initial_pictures) {
            diagnostic=Diagnostic::layer; diagnostic_picture=spec.id;
            if (!fog_drawn && spec.id >= 0) { draw_fog(); fog_drawn = true; }
            const auto pose=spec.pose(frame);
            if (frame < spec.start || (!spec.free_transform && (pose.sx <= 0 || pose.sy <= 0))) continue;
            const int opacity = spec.alpha(frame);
            active |= frame - spec.start < spec.duration || spec.color_animated(frame);
            const auto tone=spec.effective_tone(frame);
            if (vm) out["layers"].push_back(spec.id);
            if (spec.empty_shape() || opacity<=0) continue;
            if (spec.file.empty() && spec.rows_text.empty()) continue;
            if (replay_mode && spec.file.empty() && opacity > 0)
                out["captions"][std::to_string(spec.id)] = spec.text;
            if (spec.window_width > 0 && !spec.file.empty() && spec.file.front() == '<') {
                const auto proc = parse_procedural_window(spec.file);
                if (proc.kind == ProceduralWindow::Kind::none) continue;
                const int sw = spec.window_width, sh = spec.window_height;
                const int64_t dw = std::max<int64_t>(1, int64_t(sw)*pose.sx/100);
                const int64_t dh = std::max<int64_t>(1, int64_t(sh)*pose.sy/100);
                const auto offset = vm && spec.linked ? vm->camera_origin() : Point{};
                const int64_t left = int64_t(pose.x) - offset.x - (spec.anchor == 1 ? dw/2 : spec.anchor == 3 || spec.anchor == 4 ? dw : 0);
                const int64_t top = int64_t(pose.y) - offset.y - (spec.anchor == 1 ? dh/2 : spec.anchor == 2 || spec.anchor == 4 ? dh : 0);
                const int x0 = clip_x(left), x1 = clip_x(left+dw);
                const int y0 = clip_y(top), y1 = clip_y(top+dh);
                if (!opacity || x0 == x1 || y0 == y1) continue;
                // Large procedural gradients/squares are common as menu
                // backgrounds. Generate one scanline and use the same
                // integer row blender as sprites, rather than dividing and
                // branching for each pixel of a 1280x720 rectangle.
                using Kind = ProceduralWindow::Kind;
                if (proc.kind == Kind::square || proc.kind == Kind::grad_x || proc.kind == Kind::grad_y) {
                    const int count = x1-x0;
                    auto& row_pixels=layer_row;
                    row_pixels.resize(static_cast<size_t>(count));
                    const BlendLut lut(opacity,tone);
                    auto color=[&](int pos,int len) {
                        uint32_t pixel=0xff000000u;
                        for(int c=0;c<3;++c)
                            pixel |= uint32_t(int(proc.start_rgb[c]) -
                                (int(proc.start_rgb[c])-int(proc.end_rgb[c]))*pos/len) << (8*c);
                        return pixel;
                    };
                    if (proc.kind == Kind::grad_x)
                        for(int x=x0;x<x1;++x)
                            row_pixels[size_t(x-x0)]=color(int((x-left)*sw/dw),sw);
                    for(int y=y0;y<y1;++y) {
                        auto* dst=screen.pixels+y*screen.stride+x0;
                        if (proc.kind == Kind::grad_x)
                            blend_row_direct(dst,row_pixels.data(),count,opacity,spec.blend,tone,lut);
                        else
                            blend_solid_row(dst,count,proc.kind == Kind::grad_y ?
                                color(int((y-top)*sh/dh),sh) : color(0,1),spec.blend,lut);
                    }
                    continue;
                }
                for (int y = y0; y < y1; ++y) {
                    const int row = int((y-top) * sh / dh);
                    for (int x = x0; x < x1; ++x) {
                        const int col = int((x-left) * sw / dw);
                        uint32_t src = 0;
                        if (proc.kind == ProceduralWindow::Kind::frame) {
                            if (col != 0 && row != 0 && col != sw - 1 && row != sh - 1) continue;
                            src = 0xffffffffu;
                        } else if (proc.kind == ProceduralWindow::Kind::line) {
                            if (sw > 1 && sh > 1) {
                                const int expect = int(int64_t(col) * (sh - 1) / (sw - 1));
                                if (std::abs(row - expect) > 1) continue;
                            }
                            src = 0xffffffffu;
                        } else if (proc.kind == ProceduralWindow::Kind::circle ||
                                   proc.kind == ProceduralWindow::Kind::circle_frame) {
                            const float rx = std::max(0.5f, float(sw) * 0.5f);
                            const float ry = std::max(0.5f, float(sh) * 0.5f);
                            const float dx = (float(col) + 0.5f - rx) / rx;
                            const float dy = (float(row) + 0.5f - ry) / ry;
                            const float r2 = dx * dx + dy * dy;
                            if (r2 > 1.0f) continue;
                            if (proc.kind == ProceduralWindow::Kind::circle_frame &&
                                r2 < std::pow(1.0f - 1.5f / std::min(rx, ry), 2.0f)) continue;
                            src = 0xffffffffu;
                        } else if (proc.kind == ProceduralWindow::Kind::tri_up ||
                                   proc.kind == ProceduralWindow::Kind::tri_down ||
                                   proc.kind == ProceduralWindow::Kind::tri_left ||
                                   proc.kind == ProceduralWindow::Kind::tri_right) {
                            const float nx = (float(col) + 0.5f) / float(sw);
                            const float ny = (float(row) + 0.5f) / float(sh);
                            const bool inside =
                                proc.kind == ProceduralWindow::Kind::tri_right ? std::abs(ny - 0.5f) <= 0.5f * (1.0f - nx)
                              : proc.kind == ProceduralWindow::Kind::tri_left  ? std::abs(ny - 0.5f) <= 0.5f * nx
                              : proc.kind == ProceduralWindow::Kind::tri_up    ? std::abs(nx - 0.5f) <= 0.5f * ny
                                                                               : std::abs(nx - 0.5f) <= 0.5f * (1.0f - ny);
                            if (!inside) continue;
                            src = 0xffffffffu;
                        } else {
                            src = 0xff000000u | uint32_t(proc.start_rgb[0]) |
                                  (uint32_t(proc.start_rgb[1]) << 8) | (uint32_t(proc.start_rgb[2]) << 16);
                        }
                        blend(screen.pixels[y*screen.stride+x], src, opacity, spec.blend, tone);
                    }
                }
                continue;
            }
            diagnostic=spec.file.empty() ? Diagnostic::caption : Diagnostic::texture;
            const Image* loaded=nullptr;
            if (spec.file.empty()) loaded=&caption(screen.env,spec);
            else {
                if (missing_pictures.waiting(spec.file,frame)) {
                    if(out["missingPictures"].size()<24) out["missingPictures"].push_back(spec.id);
                    continue;
                }
                try {
                    loaded=&texture(spec.file);
                    missing_pictures.found(spec.file);
                } catch (const fs::filesystem_error& error) {
                    if (!optional_asset_missing(error)) throw;
                    missing_pictures.miss(spec.file,frame);
                    if(out["missingPictures"].size()<24) out["missingPictures"].push_back(spec.id);
                    continue;
                }
            }
            const auto& image=*loaded;
            diagnostic=Diagnostic::layer;
            if (replay_mode && spec.file.empty() && opacity > 0) {
                for (const auto& row : spec.rows_text)
                    for (const auto& run : row.runs)
                        if (run.icon >= 0 && !icons.at(run.icon).empty())
                            out["captionIcons"][std::to_string(spec.id)].push_back(run.icon);
            }
            const bool window = spec.window_width > 0 || spec.window_height > 0;
            const int sw = window ? spec.window_width : image.w / spec.columns;
            const int sh = window ? spec.window_height : image.h / spec.rows;
            if (!sw || !sh || !opacity) continue;
            std::optional<WindowAxis> horizontal, vertical;
            if (window) {
                horizontal.emplace(image.w,sw);
                vertical.emplace(image.h,sh);
            }
            if (pose.pattern<=0) continue;
            const int64_t cells=int64_t(spec.columns)*spec.rows;
            const int cell=int(std::min<int64_t>(pose.pattern,cells)-1);
            const int u = (cell % spec.columns) * sw;
            const int v = (cell / spec.columns % spec.rows) * sh;
            const int64_t dw = std::max<int64_t>(1, int64_t(sw)*pose.sx/100);
            const int64_t dh = std::max<int64_t>(1, int64_t(sh)*pose.sy/100);
            const auto offset = vm && spec.linked ? vm->camera_origin() : Point{};
            const int64_t left = int64_t(pose.x) - offset.x - (spec.anchor == 1 ? dw/2 : spec.anchor == 3 || spec.anchor == 4 ? dw : 0);
            const int64_t top = int64_t(pose.y) - offset.y - (spec.anchor == 1 ? dh/2 : spec.anchor == 2 || spec.anchor == 4 ? dh : 0);
            if (spec.free_transform && !window) {
                auto points=spec.transformed_corners(frame);
                for(auto& p:points){p[0]-=offset.x;p[1]-=offset.y;}
                int min_x=points[0][0],max_x=min_x,min_y=points[0][1],max_y=min_y;
                for(auto& p:points){min_x=std::min(min_x,p[0]);max_x=std::max(max_x,p[0]);min_y=std::min(min_y,p[1]);max_y=std::max(max_y,p[1]);}
                const QuadSampler sampler(points);
                const BlendLut lut(opacity,tone);
                for(int y=clip_y(min_y);y<clip_y(max_y);++y) {
                    auto* row=screen.pixels+y*screen.stride;
                    for(int x=clip_x(min_x);x<clip_x(max_x);++x) if(auto uv=sampler.sample(x+.5,y+.5)) {
                        const int sx=u+std::min(sw-1,int(uv->u*sw));
                        const int sy=v+std::min(sh-1,int(uv->v*sh));
                        blend_lut(row[x],image.pixels[size_t(sy)*image.w+sx],spec.blend,lut);
                    }
                }
                continue;
            }
            if (spec.angle) {
                // Inverse map pixel centres inside the rotated quad's tight bounding box.
                const double radians = (spec.angle % 3600) * std::numbers::pi / 1800;
                const double c = std::cos(radians), s = std::sin(radians);
                const double cx = left + dw * 0.5, cy = top + dh * 0.5;
                const double hx = dw * 0.5, hy = dh * 0.5;
                const double ext_x = std::abs(hx * c) + std::abs(hy * s);
                const double ext_y = std::abs(hx * s) + std::abs(hy * c);
                const int rx0 = clip_x(int64_t(std::floor(cx - ext_x)));
                const int rx1 = clip_x(int64_t(std::ceil(cx + ext_x)));
                const int ry0 = clip_y(int64_t(std::floor(cy - ext_y)));
                const int ry1 = clip_y(int64_t(std::ceil(cy + ext_y)));
                if (rx0 >= rx1 || ry0 >= ry1) continue;
                const BlendLut lut(opacity, tone);
                const int mode = spec.blend;
                const double inv_dw = 1.0 / double(dw), inv_dh = 1.0 / double(dh);
                const double step_px = c * inv_dw, step_py = -s * inv_dh;
                for (int y = ry0; y < ry1; ++y) {
                    const double dy = (y + 0.5) - cy;
                    const double dx0 = (rx0 + 0.5) - cx;
                    double px = (dx0 * c + dy * s) * inv_dw + 0.5;
                    double py = (dy * c - dx0 * s) * inv_dh + 0.5;
                    auto* dst_row = screen.pixels + y * screen.stride;
                    for (int x = rx0; x < rx1; ++x, px += step_px, py += step_py) {
                        if (px < 0.0 || px >= 1.0 || py < 0.0 || py >= 1.0) continue;
                        const int sx = u + int(px * sw), sy = v + int(py * sh);
                        blend_lut(dst_row[x], image.pixels[sy * image.w + sx], mode, lut);
                    }
                }
                continue;
            }
            const int x0 = clip_x(left), x1 = clip_x(left+dw);
            const int y0 = clip_y(top), y1 = clip_y(top+dh);
            if (x0 == x1 || y0 == y1) continue;
#ifdef WOLF_PERF_LOG
            const auto tl0 = std::chrono::steady_clock::now();
#endif
            const BlendLut lut(opacity, tone);
            const int mode = spec.blend;
            const int count = x1 - x0;
            if (!window && dw == sw && dh == sh) {
                const int src_x0 = u + int(x0 - left);
                for (int y = y0; y < y1; ++y) {
                    const int sy = v + int(y - top);
                    blend_row_direct(screen.pixels + y * screen.stride + x0,
                                     image.pixels.data() + sy * image.w + src_x0,
                                     count, opacity, mode, tone, lut);
                }
            } else {
                auto& sx_map=layer_columns; sx_map.resize(static_cast<size_t>(count));
                for (int x = x0; x < x1; ++x) {
                    const int col = int((x - left) * sw / dw);
                    sx_map[size_t(x - x0)] = window ? horizontal->sample(col) : u + col;
                }
                auto& tmp_row=layer_row; tmp_row.resize(static_cast<size_t>(count));
                for (int y = y0; y < y1; ++y) {
                    const int row = int((y - top) * sh / dh);
                    const int sy = window ? vertical->sample(row) : v + row;
                    const auto* src_row = image.pixels.data() + sy * image.w;
                    for (int i = 0; i < count; ++i) tmp_row[size_t(i)] = src_row[sx_map[size_t(i)]];
                    blend_row_direct(screen.pixels + y * screen.stride + x0,
                                     tmp_row.data(), count, opacity, mode, tone, lut);
                }
            }
#ifdef WOLF_PERF_LOG
            const int64_t lus = std::chrono::duration_cast<std::chrono::microseconds>(
                std::chrono::steady_clock::now() - tl0).count();
            if (lus > perf.top_pic_us) {
                perf.top_pic_us = lus;
                perf.top_pic_id = spec.id;
                perf.top_pic_blend = spec.blend;
                perf.top_pic_angle = spec.angle;
                perf.top_pic_dw = int(dw);
                perf.top_pic_dh = int(dh);
            }
#endif
        }
        if (!fog_drawn) draw_fog();
        return active;
    }

    json frame(Buffer& screen, uint64_t now, int key, int pointer_x, int pointer_y, int buttons, int wheel) {
        diagnostic=Diagnostic::input; diagnostic_picture=-1;
        json out = json::object();
        bool wheel_sent = false;
        auto sample = [&](World& world) {
            world.set_held_keys(held_keys);
            world.set_pointer(pointer_x, pointer_y, buttons);
            if (!wheel_sent) { world.scroll_pointer(wheel); wheel_sent = true; }
        };
        if (scene) sample(scene->world);
        if (opening) sample(*opening);
        if (menu) sample(*menu);
        if (pending_text_ready) {
            pending_text_ready = false;
            if (scene && scene->world.awaiting_text()) scene->world.submit_text(pending_text);
            else if (opening && opening->awaiting_text()) opening->submit_text(pending_text);
            else if (menu && menu->awaiting_text()) menu->submit_text(pending_text);
            pending_text.clear();
        }
        if (!started) started = now;
#ifdef WOLF_DEBUG
        if (key == -3 || key == -4) {
            if (!replay_mode || !scene || opening || !scene->world.continuous() ||
                !scene->world.save_dir.empty())
                throw std::runtime_error("TAS checkpoint requires an active memory-only replay map");
            if (key == -3) checkpoint = std::make_unique<AndroidScene>(*scene);
            else {
                if (!checkpoint) throw std::runtime_error("Missing TAS checkpoint");
                scene = std::make_unique<AndroidScene>(*checkpoint);
                sample(scene->world);
            }
            key = -1;
        }
#endif
        int tick = int(std::min<uint64_t>((now - *started) * 60 / 1000, 0x7fffffff));
        // Direction codes are WOLF's cardinal values. 5 confirms, 0 cancels,
        // -1 just advances time, and 100+i selects a visible menu entry.
        auto choose = [&](size_t& cursor, size_t count) {
            if (!count) return;
            if (key == 8 || key == 2) cursor = (cursor + (key == 8 ? count-1 : 1)) % count;
            if (key >= 100 && size_t(key-100) < count) { cursor = size_t(key-100); key = 5; }
        };
        auto emit = [&](const Sound& cue) {
            const auto previous=diagnostic; diagnostic=Diagnostic::audio;
            std::string path;
            bool long_se = false;
            if (!cue.file.empty()) {
                try {
                    const auto file = audio_asset(data, cue.file);
                    const auto sz = fs::file_size(file);
                    if (sz > 64 * 1024 * 1024)
                        throw std::runtime_error("Audio file exceeds playback limit");
                    long_se = bool(opening) || sz > 256 * 1024;
                    path = utf8(file);
                } catch (const std::runtime_error&) {
                    // Optional audio failure is not a VM failure. Asset lookup
                    // still enforces Data root and rejects unsafe paths. Never
                    // substitute a file, expose the requested name, or retry
                    // an invalid resource endlessly.
                    out["audioAssetWarning"]=true;
                    diagnostic=previous;
                    return;
                }
            }
            out["sounds"].push_back({path,cue.volume,cue.pitch,cue.pan,int(cue.channel),cue.fade,
                                     long_se,cue.seek_ms});
            diagnostic=previous;
        };
        auto play_title_sounds = [&] {
            while (title_sound < title.sounds.size() && tick >= title.sounds[title_sound].frame)
                emit(title.sounds[title_sound++]);
        };
        if (!branch) play_title_sounds();
        diagnostic=Diagnostic::vm;
        if (scene) scene->update(now);
        if (scene && scene->world.stopped()) key = -1;
        if (opening && (!opening->unsupported || key != 0)) {
            if (!opening->unsupported) {
                const int input = key == 5 ? 10 : key == 0 ? 11 : key > 0 ? key : 0;
                opening->advance_title(tick - chosen_at, input);
            }
        } else if (scene && intro >= branch->messages.size() && scene->world.awaiting_key()) {
            scene->world.press(key == 5 ? 10 : key == 0 ? 11 : key);
        } else if (key == 0) {
            if (scene && scene->world.talking() && !scene->world.continuous()) scene->world.dismiss();
            else if (scene && scene->world.continuous() && !scene->world.unsupported) {
                if (!scene->world.options.empty()) {
                    scene->world.cancel_choice();
                } else if (!scene->world.talking()) {
                    scene->world.feed_key(11);
                    scene->update(now);
                }
            } else if (branch) {
                scene.reset(); opening.reset(); branch.reset(); intro = 0;
                started = now;
                title_sound = 0;
            }
            else return {{"quit",true}};
        } else if (!branch && tick < title.menu_frame) {
            // The startup wait has not reached the choice yet.
        } else if (!branch && title.choices.empty() && title.continuation) {
            branch.emplace();
            chosen_at = tick;
            opening.emplace(*title.continuation);
            sample(*opening);
            opening->advance_title(0, -1);
        } else if (!branch) {
            choose(selected, title.choices.size());
            if (title.live_menu && !menu) {
                World::update_menu(title, menu, selected, 0);
                sample(*menu);
            }
            World::update_menu(title,menu,selected,tick-title.menu_frame);
            if (menu) {
                for (const auto& cue : menu->sounds) emit(cue);
                menu->sounds.clear();
            }
            if (key == 5) {
                // Static map previews are reserved for the opt-in quest sandbox.
                if (quest_preview) branch = preview_branch(data, title.choices.at(selected));
                else branch.emplace();
                if (branch->quit) return {{"quit",true}};
                if (!branch->target) {
                    chosen_at = tick;
                    opening.emplace(World::choose_title(title, selected, tick - title.menu_frame,
                                                        std::move(menu)));
                    sample(*opening);
                    branch->messages.clear();
                } else {
                    scene = std::make_unique<AndroidScene>(data, std::move(*branch->target));
                    sample(scene->world);
                    if (quest_preview) scene->world.enable_sample_quest();
                    branch->target.reset();
                }
            }
        } else if (intro < branch->messages.size()) {
            if (key == 5) ++intro;
        } else if (!scene) {
            if (key == 5) { branch.reset(); intro = 0; }
        } else if (!scene->walking()) {
            auto& w = scene->world;
            choose(w.selection, w.options.size());
            if (key == 5) w.interact();
            else if (key == 12 && w.continuous() && !w.talking()) {
                w.feed_key(12);
                scene->update(now);
            }
            else if (key == 2 || key == 4 || key == 6 || key == 8) scene->step(Facing(key), now);
            else if (key == 1 || key == 3 || key == 7 || key == 9) {
                const Facing h = (key == 1 || key == 7) ? Facing::left : Facing::right;
                const Facing v = (key == 1 || key == 3) ? Facing::down : Facing::up;
                scene->step_diagonal(h, v, now);
            }
        }
        auto options = [&](const std::vector<Choice>& items, size_t cursor) {
            for (const auto& c : items) {
                out["options"].push_back(c.label);
                out["colors"].push_back(c.color);
                out["optionRuns"].push_back(text_runs(inline_text(c.label)));
            }
            out["selection"] = cursor;
        };
        if ((opening && opening->quit_requested) || (scene && scene->world.quit_requested))
            return {{"quit",true}};
        diagnostic=Diagnostic::transition;
        World* pending = opening ? &*opening : scene ? &scene->world : nullptr;
        if (pending && pending->title_requested) {
            if (replay_mode)
                for (const auto& issue : pending->parallel_issues)
                    out["parallelIssues"].push_back({issue.common_id, issue.pc, issue.opcode, issue.args});
            title = std::move(*pending).restart_title();
            scene.reset();
            opening.reset();
            menu.reset();
            branch.reset();
#ifdef WOLF_DEBUG
            checkpoint.reset();
#endif
            prepare_title();
            frozen_backdrop.clear();previous_frame_valid=false;
            started = now;
            tick = chosen_at = 0;
            intro = title_sound = 0;
            selected = title.selection;
            out.erase("sounds");
            out["returnedToTitle"] = true;
            play_title_sounds();
        }
        if (opening) {
            for (const auto& cue : opening->sounds) emit(cue);
            opening->sounds.clear();
            if (opening->on_map()) {
                opening->attach_clock(now);
                scene = std::make_unique<AndroidScene>(std::move(*opening));
                opening.reset();
            } else if (!opening->talking() && !opening->live_title() && !opening->unsupported) {
                opening.reset();
                branch.reset();
            }
        }
        const World* backdrop_vm=scene ? &scene->world : opening ? &*opening : menu.get();
        const bool preserved=prepare_backdrop(screen,backdrop_vm);
        if (scene) {
            diagnostic=Diagnostic::map;
            auto& w = scene->world;
#ifdef WOLF_PERF_LOG
            const auto t_map0 = std::chrono::steady_clock::now();
#endif
            if (!preserved) scene->draw(screen, now);
#ifdef WOLF_PERF_LOG
            const auto t_map1 = std::chrono::steady_clock::now();
            perf.map_us += std::chrono::duration_cast<std::chrono::microseconds>(t_map1 - t_map0).count();
#endif
            if (replay_mode) {
                const auto view = scene->rendered_camera();
                out["camera"] = {view.x,view.y};
                if (!scene->missing_base_tiles().empty())
                    out["missingTiles"] = scene->missing_base_tiles();
            }
            out["map"] = w.place.name;
            out["x"] = w.player.x;
            out["y"] = w.player.y;
            out["item"] = w.inventory();
            out["gold"] = w.money();
            out["party"] = 1 + w.followers.size();
#ifdef WOLF_PERF_LOG
            const auto t_pic0 = std::chrono::steady_clock::now();
#endif
            const bool layers = w.continuous() && draw_layers(screen, tick, out, &w, preserved);
#ifdef WOLF_PERF_LOG
            const auto t_pic1 = std::chrono::steady_clock::now();
            perf.pic_us += std::chrono::duration_cast<std::chrono::microseconds>(t_pic1 - t_pic0).count();
#endif
            const auto flash = w.effects.screen_flash();
            if (flash[3]) out["screenFlash"] = flash;
            out["active"] = scene->walking() || w.waiting() || w.effects.animated() ||
                            (!w.unsupported && (layers || w.continuous()));
            if (w.continuous()) {
                out["event"] = w.current_event();
                if (replay_mode) {
                    auto& erased = out["erasedEvents"] = json::array();
                    for (const auto& event : w.place.map.events)
                        if (w.erased(event.id)) erased.push_back(event.id);
                }
                out["openingFrame"] = w.title_frame() - title.menu_frame;
                for (const auto& issue : w.parallel_issues)
                    out["parallelIssues"].push_back({issue.common_id, issue.pc, issue.opcode, issue.args});
                if (auto issue = w.issue())
                    out["issue"] = {issue->common_id, issue->pc, issue->opcode, issue->args};
            }
            out["walking"] = scene->walking();
            out["talking"] = w.talking();
            out["canWalk"] = w.can_walk();
            out["speaker"] = w.speaker;
            out["message"] = w.message;
            out["unsupported"] = w.unsupported;
            options(w.options, w.selection);
            for (const auto& [id, p] : w.pictures)
                out["pictures"].push_back({p.text, p.position.x, p.position.y});
            for (const auto& se : w.sounds) emit(se);
            w.sounds.clear();
        } else {
            diagnostic=Diagnostic::layer;
            const World* current = opening ? &*opening : menu.get();
            out["active"] = draw_layers(screen, tick, out, current, preserved) || menu ||
                            (opening && !opening->unsupported) || (!branch && title_sound < title.sounds.size());
            if (current) {
                if (current->is_holding_black()) AndroidScene::apply_tone(screen, {0, 0, 0});
                const auto flash = current->effects.screen_flash();
                if (flash[3]) out["screenFlash"] = flash;
            }
            out["startupMap"] = title.startup.map;
            out["deferred"] = title.deferred;
            for (const auto& issue : current ? current->parallel_issues : title.parallel_issues)
                out["parallelIssues"].push_back({issue.common_id, issue.pc, issue.opcode, issue.args});
            if (!branch && tick >= title.menu_frame) {
                options(title.choices, selected);
                out["window"] = title.window;
                if (title.continuation) out["menuSize"] = title.continuation->choice_size();
                if (title.menu_x != -1) out["menuX"] = title.menu_x * 640.0 / title.startup.width;
                if (title.menu_y != -1) out["menuY"] = title.menu_y * 480.0 / title.startup.height;
            } else if (opening) {
                out["openingFrame"] = opening->title_frame() - title.menu_frame;
                out["unsupported"] = opening->unsupported;
                if (auto issue = opening->issue())
                    out["issue"] = {issue->common_id, issue->pc, issue->opcode, issue->args};
                if (!opening->message.empty()) out["message"] = opening->message;
                options(opening->options, opening->selection);
            }
        }
        if (scene && scene->world.awaiting_text())
            out["textInput"] = scene->world.text_input_max();
        else if (opening && opening->awaiting_text())
            out["textInput"] = opening->text_input_max();
        else if (!branch && menu && menu->awaiting_text())
            out["textInput"] = menu->text_input_max();
        if (branch && intro < branch->messages.size()) out["message"] = branch->messages[intro];
        const World* vm = scene ? &scene->world : opening ? &*opening : nullptr;
        if (const World* input = vm ? vm : menu.get(); input && input->uses_pointer())
            out["usesPointer"] = true;
        if (vm) {
            out["centered"] = vm->message_centered;
            out["face"] = vm->face_id();
            if (!vm->message.empty()) {
                const auto offset = vm->pause_offset();
                out["pauseOffset"] = {offset.x,offset.y};
                if (vm->message_origin.x != -1 || vm->message_origin.y != -1 || vm->message_size > 0)
                    out["messageLayout"] = {vm->message_origin.x,vm->message_origin.y,vm->message_size};
                std::istringstream lines(vm->message);
                int line_count = 0, current_font = 0;
                for (std::string line; std::getline(lines,line);) {
                    if (++line_count > 512) break;
                    const auto runs = inline_text(line, current_font, &current_font);
                    bool icons = false, styled = false;
                    for (const auto& run : runs) {
                        icons |= run.icon >= 0;
                        styled |= run.icon >= 0 || run.font != 0;
                    }
                    if (icons) out["messageIcons"] = true;
                    if (styled) out["messageStyled"] = true;
                    out["messageRuns"].push_back(text_runs(runs));
                }
            }
            if (!vm->options.empty()) {
                const auto origin = vm->choice_origin();
                if (origin.x != -1) out["menuX"] = origin.x * 640.0 / title.startup.width;
                if (origin.y != -1) out["menuY"] = origin.y * 480.0 / title.startup.height;
                out["window"] = vm->choice_window();
                out["menuSize"] = vm->choice_size();
            }
            out["mapId"] = vm->place.map_id;
            out["saved"] = vm->games_saved;
            out["loaded"] = vm->games_loaded;
            out["keyWait"] = vm->awaiting_key();
            out["confirmReady"] = vm->accepts_auto_confirm();
            for (const auto& layer : vm->layers()) {
                if (layer.blink) { out["active"] = true; break; }
            }
        }
        if (out.contains("options") || out.contains("message")) {
            out["windowArt"] = window_art;
            out["uiFrame"] = tick;
            bool menu_onscreen = true;
            if (out.contains("options")) {
                int ox = -1, oy = -1;
                if (vm && !vm->options.empty()) {
                    const auto origin = vm->choice_origin();
                    ox = origin.x; oy = origin.y;
                } else if (!branch && tick >= title.menu_frame) {
                    ox = title.menu_x; oy = title.menu_y;
                }
                const int w = title.startup.width, h = title.startup.height;
                if ((ox != -1 && (ox < -100 || ox > w+100)) ||
                    (oy != -1 && (oy < -100 || oy > h+100)))
                    menu_onscreen = false;
            }
            if ((out.contains("options") && menu_onscreen &&
                 !window_art["cursor"].is_null() && title.window_art.cursor.frames > 1) ||
                (out.contains("message") && !window_art["pause"].is_null() && title.window_art.pause.frames > 1))
                out["active"] = true;
        }
        if (const World* input = vm ? vm : menu.get(); input && input->pending_pointer_input())
            out["active"] = true;
        previous_frame_valid=true;
        return out;
    }
};

void fail(JNIEnv* env, const std::exception& e) {
    if (!env->ExceptionCheck()) env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), e.what());
}
} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_tyranor_runtime_wolf_NativeSession_open(JNIEnv* env, jobject, jbyteArray folder,
                                            jbyteArray cache_folder, jbyteArray save_folder) {
    try {
        install_codecs(env);
        std::string path(env->GetArrayLength(folder), '\0');
        env->GetByteArrayRegion(folder, 0, jsize(path.size()), reinterpret_cast<jbyte*>(path.data()));
        std::string cache(env->GetArrayLength(cache_folder), '\0');
        env->GetByteArrayRegion(cache_folder, 0, jsize(cache.size()),
                                reinterpret_cast<jbyte*>(cache.data()));
        std::string saves(env->GetArrayLength(save_folder), '\0');
        env->GetByteArrayRegion(save_folder, 0, jsize(saves.size()), reinterpret_cast<jbyte*>(saves.data()));
        return reinterpret_cast<jlong>(new Session(fs::path(path), fs::path(cache), fs::path(saves), false, false, -1));
    } catch (const std::exception& e) { fail(env, e); return 0; }
}

#ifdef WOLF_DEBUG
extern "C" JNIEXPORT jintArray JNICALL
Java_com_tyranor_runtime_wolf_GameView_replayActor(JNIEnv* env, jobject, jlong handle, jint event) {
    try {
        const auto& session = *reinterpret_cast<Session*>(handle);
        if (!session.replay_mode || !session.scene || event < 0)
            throw std::runtime_error("Actor check requires a replay map and a valid event ID");
        const auto& world = session.scene->world;
        for (const auto& actor : world.place.map.events) {
            if (actor.id != uint32_t(event)) continue;
            const auto* page = world.active_page(actor);
            if (!page) break;
            const auto pose = world.event_pose(actor, page);
            const jint values[] = {pose.half.x, pose.half.y, int(pose.direction)};
            auto result = env->NewIntArray(3);
            if (result) env->SetIntArrayRegion(result, 0, 3, values);
            return result;
        }
        throw std::runtime_error("No active page for requested event");
    } catch (const std::exception& e) { fail(env, e); return nullptr; }
}

extern "C" JNIEXPORT jint JNICALL
Java_com_tyranor_runtime_wolf_GameView_replayGlobal(JNIEnv* env, jobject, jlong handle, jint index) {
    try {
        auto& session = *reinterpret_cast<Session*>(handle);
        return session.replay_world().global_number(index);
    } catch (const std::exception& e) { fail(env, e); return 0; }
}

extern "C" JNIEXPORT jint JNICALL
Java_com_tyranor_runtime_wolf_GameView_replayCell(JNIEnv* env, jobject, jlong handle,
                                                jint table, jint row, jint field) {
    // Only read a requested cell at an assertion boundary. No database dump
    // in the per-frame JSON and no fallback to a missing row's default.
    try {
        auto& session = *reinterpret_cast<Session*>(handle);
        auto& tables = session.replay_world().db.state;
        if (size_t(table) < tables.size()) {
            if (const auto* cell = tables[table].numeric_cell(row,field)) return *cell;
        }
        throw std::runtime_error("Missing or non-numeric database cell");
    } catch (const std::exception& e) { fail(env, e); return 0; }
}

#endif
extern "C" JNIEXPORT jint JNICALL
Java_com_tyranor_runtime_wolf_GameView_frameSize(JNIEnv*, jobject, jlong handle) {
    const auto& config = reinterpret_cast<Session*>(handle)->title.startup;
    return (config.width << 16) | config.height;
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_tyranor_runtime_wolf_GameView_fontInfo(JNIEnv* env, jobject, jlong handle) {
    try {
        const auto& session = *reinterpret_cast<Session*>(handle);
        const auto encoded = session.font_specs.dump();
        auto bytes = env->NewByteArray(jsize(encoded.size()));
        if (bytes) env->SetByteArrayRegion(bytes, 0, jsize(encoded.size()),
                                           reinterpret_cast<const jbyte*>(encoded.data()));
        return bytes;
    } catch (const std::exception& e) { fail(env, e); return nullptr; }
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_tyranor_runtime_wolf_GameView_render(JNIEnv* env, jobject, jlong handle, jobject bitmap,
                                             jlong now, jint key, jint x, jint y, jint buttons, jint wheel) {
    try {
        auto& session = *reinterpret_cast<Session*>(handle);
#ifdef WOLF_PERF_LOG
        const auto t0 = std::chrono::steady_clock::now();
        const int64_t map_before = session.perf.map_us;
        const int64_t pic_before = session.perf.pic_us;
#endif
        session.diagnostic=Session::Diagnostic::bitmap; session.diagnostic_picture=-1;
        Buffer screen(env, bitmap, session.title.startup);
        auto out = session.frame(screen, now, key, x, y, buttons, std::clamp(int(wheel),-100,100));
#ifdef WOLF_PERF_LOG
        const auto t_json0 = std::chrono::steady_clock::now();
#endif
        session.diagnostic=Session::Diagnostic::json;
        auto encoded = out.dump();
#ifdef WOLF_PERF_LOG
        const auto t1 = std::chrono::steady_clock::now();
        const int64_t total_us = std::chrono::duration_cast<std::chrono::microseconds>(t1 - t0).count();
        const int64_t json_us = std::chrono::duration_cast<std::chrono::microseconds>(t1 - t_json0).count();
        const int64_t map_us = session.perf.map_us - map_before;
        const int64_t pic_us = session.perf.pic_us - pic_before;
        session.perf.vm_us += std::max<int64_t>(0, total_us - json_us - map_us - pic_us);
        session.perf.json_us += json_us;
        session.perf.total_us += total_us;
        if (total_us > session.perf.max_us) session.perf.max_us = total_us;
        if (++session.perf.frames >= 60) {
            const double n = session.perf.frames * 1000.0;
            const std::string m = out.contains("map") && out["map"].is_string()
                ? out["map"].get<std::string>() : "(title)";
            const size_t nlayers = out.contains("layers") && out["layers"].is_array()
                ? out["layers"].size() : 0;
            __android_log_print(ANDROID_LOG_INFO, "WolfPerf",
                "avg(ms) vm=%.2f map=%.2f pic=%.2f json=%.2f total=%.2f | max=%.2f | topPic(id=%d %.2fms %dx%d b=%d a=%d) | map=%s layers=%zu",
                session.perf.vm_us / n, session.perf.map_us / n, session.perf.pic_us / n,
                session.perf.json_us / n, session.perf.total_us / n, session.perf.max_us / 1000.0,
                session.perf.top_pic_id, session.perf.top_pic_us / 1000.0,
                session.perf.top_pic_dw, session.perf.top_pic_dh,
                session.perf.top_pic_blend, session.perf.top_pic_angle,
                m.c_str(), nlayers);
            session.perf = {};
        }
#endif
        auto bytes = env->NewByteArray(jsize(encoded.size()));
        if (bytes) env->SetByteArrayRegion(bytes, 0, jsize(encoded.size()),
                                            reinterpret_cast<const jbyte*>(encoded.data()));
        return bytes;
    } catch (const std::exception& e) { fail(env, e); return nullptr; }
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_tyranor_runtime_wolf_GameView_diagnosticContext(JNIEnv* env, jobject, jlong handle) {
    if (!handle) return nullptr;
    try {
        const auto context = reinterpret_cast<Session*>(handle)->diagnostic_context();
        return env->NewStringUTF(context.c_str());
    } catch (...) { return nullptr; }
}

extern "C" JNIEXPORT void JNICALL
Java_com_tyranor_runtime_wolf_GameView_submitText(JNIEnv* env, jobject, jlong handle, jstring text) {
    if (!handle || !text) return;
    try {
        auto& session = *reinterpret_cast<Session*>(handle);
        session.pending_text=java_utf8(env,text);
        session.pending_text_ready=true;
    }catch(const std::exception& e){fail(env,e);}
}

extern "C" JNIEXPORT void JNICALL
Java_com_tyranor_runtime_wolf_GameView_clearPointer(JNIEnv*, jobject, jlong handle) {
    if (!handle) return;
    auto& session = *reinterpret_cast<Session*>(handle);
    if (session.opening) session.opening->clear_pointer();
    if (session.scene) session.scene->world.clear_pointer();
    if (session.menu) session.menu->clear_pointer();
}

extern "C" JNIEXPORT void JNICALL
Java_com_tyranor_runtime_wolf_GameView_setHeldKeys(JNIEnv*, jobject, jlong handle, jint mask) {
    if (!handle) return;
    reinterpret_cast<Session*>(handle)->held_keys = uint16_t(mask & 0x1fde);
}

extern "C" JNIEXPORT void JNICALL
Java_com_tyranor_runtime_wolf_NativeSession_close(JNIEnv*, jobject, jlong handle) {
    delete reinterpret_cast<Session*>(handle);
}
