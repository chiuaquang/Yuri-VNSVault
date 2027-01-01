#ifndef YURI_GODOT3_PACK_READ_H
#define YURI_GODOT3_PACK_READ_H

#include "yuri_read_full.h"

// A PCK entry is a bounded view of another file. Never claim unavailable bytes,
// and never advance the logical cursor by the requested length on a short read.
template <typename Reader>
inline uint64_t yuri_pack_read3(uint8_t *dst, uint64_t length, uint64_t size,
        uint64_t &position, bool &eof, Reader read) {
    if (eof || length == 0) return 0;
    if (position > size) { eof = true; return 0; }
    const uint64_t requested = std::min(length, size - position);
    const uint64_t got = yuri_read_full(dst, requested, read);
    position += got;
    if (length > requested || got < requested) eof = true;
    return got;
}
#endif
