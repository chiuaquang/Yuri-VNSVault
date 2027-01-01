#ifndef YURI_GODOT_PACK_DIAGNOSTICS_H
#define YURI_GODOT_PACK_DIAGNOSTICS_H
#include "core/string/ustring.h"
#include "platform/android/yuri_diagnostic_budget.h"
#include <chrono>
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
inline std::mutex &log_lock(){static std::mutex m;return m;}
inline YuriDiagnosticBudget::Budget &log_budget(){static YuriDiagnosticBudget::Budget b;return b;}
inline void line(const std::string &text,bool force_summary=false) {
 if (log_path().empty()) return;
 const std::lock_guard<std::mutex> lock(log_lock());
 auto &budget=log_budget();
 const uint64_t before=budget.dropped_errors();
 const auto decision=budget.take(text,force_summary);
 const uint64_t after=budget.dropped_errors();
 const bool overflow_sample=after>before&&budget.overflow_milestone();
 if(decision==YuriDiagnosticBudget::Decision::Drop&&!overflow_sample)return;
 std::FILE *file = std::fopen(log_path().c_str(), "a");
 if (!file) return;
 if(decision==YuriDiagnosticBudget::Decision::Keep){std::fputs(text.c_str(),file);std::fputc('\n',file);}
 if(decision==YuriDiagnosticBudget::Decision::EssentialLimit)std::fputs("PACK_LOG_LIMIT\n",file);
 if(overflow_sample)std::fprintf(file,"RESOURCE_ERROR_OVERFLOW_COUNT %llu\n",static_cast<unsigned long long>(after));
 std::fclose(file);
}
inline void overflow_summary(){
 uint64_t count=0;
 {const std::lock_guard<std::mutex> lock(log_lock());count=log_budget().dropped_errors();}
 if(count)line(std::string("RESOURCE_ERROR_OVERFLOW_COUNT ")+std::to_string(count),true);
}
inline uint64_t now_ms() {
 return uint64_t(std::chrono::duration_cast<std::chrono::milliseconds>(
  std::chrono::steady_clock::now().time_since_epoch()).count());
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
// Successful variants and texture timings share no quota with actual errors.
inline std::atomic<uint64_t> decomp_count{0}, portable_count{0};
inline std::atomic<uint64_t> texture_count{0}, texture_pixels{0}, texture_us{0};
inline void decomp_fallback(const String &path) {
 const uint64_t n=decomp_count.fetch_add(1,std::memory_order_relaxed)+1;
 static YuriDiagnosticBudget::SampleGate gate;
 if(n<=8)resource("RESOURCE_DECOMP_FALLBACK",path,0);
 else if(n%64==0&&gate.take(n,now_ms(),64,5000,8))line(std::string("DECOMP_FALLBACK_COUNT ")+std::to_string(n));
}
inline void portable_fallback(const String &path) {
 const uint64_t n=portable_count.fetch_add(1,std::memory_order_relaxed)+1;
 static YuriDiagnosticBudget::SampleGate gate;
 if(n<=8)resource("RESOURCE_PC_PORTABLE_FALLBACK",path,0);
 else if(n%100==0&&gate.take(n,now_ms(),100,5000,8))line(std::string("PORTABLE_FALLBACK_COUNT ")+std::to_string(n));
}
inline void texture_summary(bool force=false) {
 const uint64_t n=texture_count.load(std::memory_order_relaxed);
 if(!n)return;
 static YuriDiagnosticBudget::SampleGate gate;
 if(!force&&(n!=1&&n%16!=0))return;
 if(!force&&!gate.take(n,now_ms(),16,5000,12))return;
 line(std::string("TEXTURE_DECODE ")+std::to_string(n)+" "+
  std::to_string(texture_pixels.load(std::memory_order_relaxed))+" "+
  std::to_string(texture_us.load(std::memory_order_relaxed)/1000),force);
}
inline void texture_decode(uint64_t pixels,uint64_t us) {
 texture_pixels.fetch_add(pixels,std::memory_order_relaxed);
 texture_us.fetch_add(us,std::memory_order_relaxed);
 texture_count.fetch_add(1,std::memory_order_relaxed);
 texture_summary();
}
inline void texture_lifecycle_summary() {
 texture_summary(true);
 const uint64_t decomp=decomp_count.load(std::memory_order_relaxed), portable=portable_count.load(std::memory_order_relaxed);
 if(decomp)line(std::string("DECOMP_FALLBACK_COUNT ")+std::to_string(decomp),true);
 if(portable)line(std::string("PORTABLE_FALLBACK_COUNT ")+std::to_string(portable),true);
}
}
#endif
