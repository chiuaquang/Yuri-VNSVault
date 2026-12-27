#pragma once
#include <cstddef>
// Deterministic detector stub for host regression of production iconv flow.
// Native APK uses the real vendored uchardet dependency.
extern const char* simulatedCharset;
extern bool simulatedAllocFailure;
extern int simulatedHandleFailure;
extern unsigned detectorCalls;
using uchardet_t=void*;
inline uchardet_t uchardet_new(){++detectorCalls;return simulatedAllocFailure?nullptr:reinterpret_cast<void*>(1);}
inline int uchardet_handle_data(uchardet_t,const char*,size_t){return simulatedHandleFailure;}
inline void uchardet_data_end(uchardet_t){}
inline const char* uchardet_get_charset(uchardet_t){return simulatedCharset;}
inline void uchardet_delete(uchardet_t){}
