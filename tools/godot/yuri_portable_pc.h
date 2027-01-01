#ifndef YURI_GODOT_PORTABLE_PC_H
#define YURI_GODOT_PORTABLE_PC_H
#include <string_view>

// Only a packed, platform-independent Godot texture resource may use an
// otherwise unsupported PC import variant. Native/mobile/default and CPU
// decompression paths always retain priority. No platform feature override.
inline bool yuri_portable_pc_path(std::string_view path) {
 constexpr std::string_view prefix = "res://.godot/imported/";
 constexpr std::string_view suffix = ".res";
 if (path.size() <= prefix.size() + suffix.size() || path.size() > 512 ||
     path.substr(0, prefix.size()) != prefix ||
     path.substr(path.size() - suffix.size()) != suffix) {
  return false;
 }
 const std::string_view name = path.substr(prefix.size());
 for (unsigned char c : name) {
  if (c == '/' || c == '\\' || c == ':' || c < 0x20 || c == 0x7f) return false;
 }
 return name != "." && name != "..";
}
inline bool yuri_portable_pc_eligible(bool normal_path, bool decompress_path,
                                     bool import_valid, std::string_view declared_type,
                                     std::string_view candidate) {
 return !normal_path && !decompress_path && import_valid &&
        declared_type == "PortableCompressedTexture2D" && yuri_portable_pc_path(candidate);
}
inline bool yuri_portable_pc_target(bool present_in_pack, std::string_view actual_type) {
 return present_in_pack && actual_type == "PortableCompressedTexture2D";
}
#endif
