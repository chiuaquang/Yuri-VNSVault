#ifndef YURI_GODOT_READ_FULL_H
#define YURI_GODOT_READ_FULL_H

#include <algorithm>
#include <cstdint>

// A read may return less than requested without EOF. Do not invent bytes.
// Bound each JNI/host request to 8 MiB (Java ByteBuffer has an int capacity).
template <typename Reader>
inline uint64_t yuri_read_full(uint8_t *dst, uint64_t length, Reader read) {
 constexpr uint64_t chunk = 8ULL * 1024 * 1024;
 uint64_t total = 0;
 while (total < length) {
  const uint64_t wanted = std::min(chunk, length - total);
  const uint64_t got = read(dst + total, wanted);
  if (got == 0 || got > wanted) {
   break;
  }
  total += got;
 }
 return total;
}
#endif
