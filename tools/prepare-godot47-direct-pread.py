#!/usr/bin/env python3
"""Patch only the exact Android Filesystem backend for a trusted retained EXE descriptor."""
import pathlib, shutil, sys, subprocess
root=pathlib.Path(sys.argv[1])
assert subprocess.check_output(["git","rev-parse","HEAD"],cwd=root,text=True).strip()=="ed1daf0bf001b61586d9930840f2f1394092c079"
helper=pathlib.Path(__file__).resolve().parent/"godot"
for name in ("yuri_direct_pread.h","yuri_direct_diagnostics.h","yuri_diagnostic_budget.h"):
 shutil.copyfile(helper/name,root/"platform/android"/name)
# Keep shared diagnostics for Godot 3 / 4.6 untouched; only replace generated 4.7.2 header.
shutil.copyfile(helper/"yuri_pack_diagnostics_v6.h",root/"platform/android/yuri_pack_diagnostics.h")
def patch(path, edits):
 f=root/path
 s=f.read_text()
 for a,b in edits:
  assert s.count(a)==1,(path,a[:120],s.count(a))
  s=s.replace(a,b)
 f.write_text(s)
patch("platform/android/file_access_filesystem_jandroid.h",[
 ('#include <jni.h>', '#include "platform/android/yuri_direct_pread.h"\n\n#include <jni.h>'),
 ('\tint id;','\tint id;\n\tmutable YuriDirectPread::Reader yuri_reader;')
])
path="platform/android/file_access_filesystem_jandroid.cpp"
patch(path,[
 ('#include "file_access_filesystem_jandroid.h"', '''#include "file_access_filesystem_jandroid.h"
#include "platform/android/yuri_direct_diagnostics.h"
#include <cstdlib>
#include <limits>
#include <string>

// Frozen once at engine setup, before any project script runs. No path/FD
// can be chosen by the project, and no /proc/self/fd reopen is used.
namespace {
YuriDirectPread::Source yuri_direct_source;
std::string yuri_direct_alias;
bool yuri_direct_frozen = false;
bool yuri_direct_match(const String &p_path) {
 return yuri_direct_source.configured() && yuri_direct_alias == p_path.utf8().get_data();
}
bool decimal(const char *value, uint64_t max, uint64_t &out) {
 if (!value || !*value) return false;
 out = 0;
 for (const char *c = value; *c; ++c) {
  if (*c < '0' || *c > '9' || out > (max - uint64_t(*c - '0')) / 10) return false;
  out = out * 10 + uint64_t(*c - '0');
 }
 return true;
}
void yuri_direct_setup() {
 if (yuri_direct_frozen) return;
 yuri_direct_frozen = true;
 const char *alias = std::getenv("YURI_GODOT_DIRECT_ALIAS");
 if (!alias || !*alias) return;
 const std::string a(alias);
 uint64_t fd = 0, size = 0;
 if (a.size() < 512 && a.rfind("content://yuri.vnsvault.godot47net.direct/", 0) == 0 &&
     decimal(std::getenv("YURI_GODOT_DIRECT_FD"), uint64_t(std::numeric_limits<int>::max()), fd) &&
     decimal(std::getenv("YURI_GODOT_DIRECT_SIZE"), uint64_t(std::numeric_limits<off_t>::max()), size) &&
     yuri_direct_source.open(int(fd), size)) {
  const CharString fixed = String::utf8(alias).simplify_path().utf8();
  yuri_direct_alias = fixed.get_data();
  YuriPackDiagnostics::line("DIRECT_FD_READY");
 } else {
  // A verified read-only proxy was preflighted by the host; only fallback
  // here, before any native game file has been opened.
  YuriPackDiagnostics::line("DIRECT_FD_FALLBACK");
 }
}

}
'''),
 ('''	if (_file_open) {
		JNIEnv *env = get_jni_env();''','''	const String yuri_path = fix_path(p_path).simplify_path();
	if (yuri_direct_match(yuri_path)) {
		if (p_mode_flags != READ || !yuri_reader.open(yuri_direct_source)) return ERR_CANT_OPEN;
		path_src = p_path;
		absolute_path = yuri_path;
		return OK;
	}
	if (_file_open) {
		JNIEnv *env = get_jni_env();'''),
 ('''void FileAccessFilesystemJAndroid::_close() {
	if (!is_open())''','''void FileAccessFilesystemJAndroid::_close() {
	if (yuri_reader.is_open()) { yuri_reader.close(); return; }
	if (!is_open())'''),
 ('return id != 0;', 'return yuri_reader.is_open() || id != 0;'),
 ('''void FileAccessFilesystemJAndroid::seek(uint64_t p_position) {
	if (_file_seek)''','''void FileAccessFilesystemJAndroid::seek(uint64_t p_position) {
	if (yuri_reader.is_open()) { yuri_reader.seek(p_position); return; }
	if (_file_seek)'''),
 ('''void FileAccessFilesystemJAndroid::seek_end(int64_t p_position) {
	if (_file_seek_end)''','''void FileAccessFilesystemJAndroid::seek_end(int64_t p_position) {
	if (yuri_reader.is_open()) { yuri_reader.seek_end(p_position); return; }
	if (_file_seek_end)'''),
 ('''uint64_t FileAccessFilesystemJAndroid::get_position() const {
	if (_file_tell)''','''uint64_t FileAccessFilesystemJAndroid::get_position() const {
	if (yuri_reader.is_open()) return yuri_reader.position();
	if (_file_tell)'''),
 ('''uint64_t FileAccessFilesystemJAndroid::get_length() const {
	if (_file_get_size)''','''uint64_t FileAccessFilesystemJAndroid::get_length() const {
	if (yuri_reader.is_open()) return yuri_reader.size();
	if (_file_get_size)'''),
 ('''bool FileAccessFilesystemJAndroid::eof_reached() const {
	if (_file_eof)''','''bool FileAccessFilesystemJAndroid::eof_reached() const {
	if (yuri_reader.is_open()) return yuri_reader.eof();
	if (_file_eof)'''),
 ('''void FileAccessFilesystemJAndroid::_set_eof(bool eof) {
	if (_file_set_eof)''','''void FileAccessFilesystemJAndroid::_set_eof(bool eof) {
	if (yuri_reader.is_open()) { yuri_reader.set_eof(eof); return; }
	if (_file_set_eof)'''),
 ('''uint64_t FileAccessFilesystemJAndroid::get_buffer(uint8_t *p_dst, uint64_t p_length) const {
	if (_file_read)''','''uint64_t FileAccessFilesystemJAndroid::get_buffer(uint8_t *p_dst, uint64_t p_length) const {
	if (yuri_reader.is_open()) {
		const uint64_t got = yuri_reader.read(p_dst, p_length);
		YuriDirectDiagnostics::direct_summary();
		return got;
	}
	if (_file_read)'''),
 ('''bool FileAccessFilesystemJAndroid::store_buffer(const uint8_t *p_src, uint64_t p_length) {
	if (_file_write)''','''bool FileAccessFilesystemJAndroid::store_buffer(const uint8_t *p_src, uint64_t p_length) {
	if (yuri_reader.is_open()) return false;
	if (_file_write)'''),
 ('''Error FileAccessFilesystemJAndroid::get_error() const {
	if (eof_reached())''','''Error FileAccessFilesystemJAndroid::get_error() const {
	if (yuri_reader.is_open()) {
		const auto status = yuri_reader.status();
		return status == YuriDirectPread::Status::IO_ERROR ? ERR_FILE_CANT_READ :
		       status == YuriDirectPread::Status::EOF_REACHED ? ERR_FILE_EOF : OK;
	}
	if (eof_reached())'''),
 ('''Error FileAccessFilesystemJAndroid::resize(int64_t p_length) {
	if (_file_resize)''','''Error FileAccessFilesystemJAndroid::resize(int64_t p_length) {
	if (yuri_reader.is_open()) return ERR_UNAVAILABLE;
	if (_file_resize)'''),
 ('''void FileAccessFilesystemJAndroid::flush() {
	if (_file_flush)''','''void FileAccessFilesystemJAndroid::flush() {
	if (yuri_reader.is_open()) return;
	if (_file_flush)'''),
 ('''bool FileAccessFilesystemJAndroid::file_exists(const String &p_path) {
	if (_file_exists)''','''bool FileAccessFilesystemJAndroid::file_exists(const String &p_path) {
	if (yuri_direct_match(fix_path(p_path).simplify_path())) return yuri_direct_source.available();
	if (_file_exists)'''),
 ('''uint64_t FileAccessFilesystemJAndroid::_get_modified_time(const String &p_file) {
	if (_file_last_modified)''','''uint64_t FileAccessFilesystemJAndroid::_get_modified_time(const String &p_file) {
	if (yuri_direct_match(fix_path(p_file).simplify_path())) return 0;
	if (_file_last_modified)'''),
 ('''uint64_t FileAccessFilesystemJAndroid::_get_access_time(const String &p_file) {
	if (_file_last_accessed)''','''uint64_t FileAccessFilesystemJAndroid::_get_access_time(const String &p_file) {
	if (yuri_direct_match(fix_path(p_file).simplify_path())) return 0;
	if (_file_last_accessed)'''),
 ('''int64_t FileAccessFilesystemJAndroid::_get_size(const String &p_file) {
	if (_file_size)''','''int64_t FileAccessFilesystemJAndroid::_get_size(const String &p_file) {
	if (yuri_direct_match(fix_path(p_file).simplify_path())) return yuri_direct_source.available() ? int64_t(yuri_direct_source.size()) : -1;
	if (_file_size)'''),
 ('''void FileAccessFilesystemJAndroid::setup(jobject p_file_access_handler) {
	JNIEnv *env''','''void FileAccessFilesystemJAndroid::setup(jobject p_file_access_handler) {
	yuri_direct_setup();
	JNIEnv *env'''),
 ('''void FileAccessFilesystemJAndroid::terminate() {
	JNIEnv *env''','''void FileAccessFilesystemJAndroid::terminate() {
	yuri_direct_source.close();
	JNIEnv *env''')
])
# Resource-decoding costs are measured without changing image data, import
# remaps, hardware feature flags or rendering. Sample successful import variant
# fallback so thousands of textures don't crowd out error diagnostics.
patch("core/io/resource_importer.cpp",[
 ('YuriPackDiagnostics::resource("RESOURCE_DECOMP_FALLBACK", decomp_path, 0);\n\t\t\t}', 'YuriPackDiagnostics::decomp_fallback(decomp_path);\n\t\t\t}'),
 ('YuriPackDiagnostics::resource("RESOURCE_DECOMP_FALLBACK", decomp_path, 0);\n\t\treturn OK;', 'YuriPackDiagnostics::decomp_fallback(decomp_path);\n\t\treturn OK;')
])
patch("drivers/gles3/storage/texture_storage.cpp",[
 ('#include "texture_storage.h"', '#include "texture_storage.h"\n#include "platform/android/yuri_pack_diagnostics.h"\n#include <chrono>'),
 ('\t\t\timage->decompress();\n\t\t\tERR_FAIL_COND_V(image->is_compressed(), image);',
  '\t\t\tconst auto yuri_started = std::chrono::steady_clock::now();\n\t\t\timage->decompress();\n\t\t\tYuriPackDiagnostics::texture_decode(uint64_t(image->get_width()) * uint64_t(image->get_height()), uint64_t(std::chrono::duration_cast<std::chrono::microseconds>(std::chrono::steady_clock::now() - yuri_started).count()));\n\t\t\tERR_FAIL_COND_V(image->is_compressed(), image);')
])
# Lifecycle summaries reserve capacity independent of periodic/error logs.
patch("platform/android/java_godot_lib_jni.cpp",[
 ('#include "java_godot_lib_jni.h"', '#include "java_godot_lib_jni.h"\n#include "platform/android/yuri_direct_diagnostics.h"'),
 ('\tstep.set(STEP_TERMINATED); // Ensure no further steps are attempted and no further events are sent',
  '\tstep.set(STEP_TERMINATED); // Ensure no further steps are attempted and no further events are sent\n\tYuriDirectDiagnostics::lifecycle_summary();'),
 ('\t\tgodot_java->on_godot_setup_completed(env);','\t\tYuriDirectDiagnostics::lifecycle_summary();\n\t\tgodot_java->on_godot_setup_completed(env);')
])
print("Patched exact Godot 4.7.2 Android filesystem and bounded non-mutating texture profiling")
