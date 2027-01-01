#ifndef YURI_GODOT_PACK_DIAGNOSTICS_H
#define YURI_GODOT_PACK_DIAGNOSTICS_H
#include "core/string/ustring.h"
#include <atomic>
#include <cstdio>
#include <cstdlib>
#include <mutex>
#include <string>

// Android companion only. The app sets the log path before native initialization.
// Freeze once; do not use arbitrary game-controlled paths or log game resource strings.
namespace YuriPackDiagnostics {
inline const std::string &log_path() {
 static const std::string path = []() {
  const char *value = std::getenv("YURI_GODOT_PACK_DIAG");
  return value ? std::string(value) : std::string();
 }();
 return path;
}
inline bool safe_ascii(const std::string &s, size_t max) {
 if (s.empty() || s.size() > max) return false;
 for (char c : s) {
  if (!((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '.' || c == '_' || c == '-')) return false;
 }
 return true;
}
inline std::string pack_name(const String &path) {
 const CharString utf8 = path.get_file().utf8();
 const std::string name(utf8.get_data());
 const String extension = path.get_extension().to_lower();
 return (extension == "pck" || extension == "zip") && safe_ascii(name, 80) ? name : "other";
}
inline bool is_pack(const String &path) {
 const String ext = path.get_extension().to_lower();
 return ext == "pck" || ext == "zip";
}
inline std::string category(const String &path) {
 if (path.begins_with("res://")) return "resource";
 if (path.begins_with("user://")) return "userdata";
 if (path.begins_with("uid://")) return "uid";
 return path.is_absolute_path() ? "absolute" : "relative";
}
inline void line(const std::string &text) {
 if (log_path().empty()) return;
 static std::mutex mutex;
 static unsigned count = 0;
 const std::lock_guard<std::mutex> lock(mutex);
 if (count >= 512) return;
 ++count;
 std::FILE *file = std::fopen(log_path().c_str(), "a");
 if (!file) return;
 std::fputs(text.c_str(), file);
 std::fputc('\n', file);
 std::fclose(file);
}
inline void pack(const char *kind, const String &path, bool ok, int count = -1) {
 if (is_pack(path)) line(std::string(kind) + " " + pack_name(path) + " " + category(path) + " " + (ok ? "1" : "0") + " " + std::to_string(count));
}
inline void short_read(const String &pack_path, uint64_t expected, uint64_t got) {
 line(std::string("PACK_SHORT_READ ") + pack_name(pack_path) + " " + std::to_string(expected) + " " + std::to_string(got));
}
inline void directory(const String &path, bool ok) {
 static const String root = []() {
  const char *value = std::getenv("YURI_GODOT_EXECUTABLE_HINT");
  return value ? String::utf8(value).get_base_dir().simplify_path() : String();
 }();
 if (!root.is_empty() && root == path.simplify_path()) {
  line(std::string("PACK_DIRECTORY ") + (ok ? "1" : "0"));
 }
}
inline void resource(const char *kind, const String &path, int code) {
 const CharString ext8 = path.get_extension().to_lower().utf8();
 std::string ext(ext8.get_data());
 if (!safe_ascii(ext, 12)) ext = "other";
 const CharString hash = path.sha256_text().substr(0,16).utf8();
 line(std::string(kind) + " " + ext + " " + hash.get_data() + " " + std::to_string(code));
}
// Successful variants can number in the thousands; retain mount/failure log budget.
inline void portable_fallback(const String &path) {
 static std::atomic<unsigned> count{0};
 const unsigned n = ++count;
 if (n <= 24) resource("RESOURCE_PC_PORTABLE_FALLBACK", path, 0);
 else if (n % 100 == 0) line(std::string("PORTABLE_FALLBACK_COUNT ") + std::to_string(n));
}
}
#endif
