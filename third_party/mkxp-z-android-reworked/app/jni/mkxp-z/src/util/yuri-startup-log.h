#ifndef YURI_STARTUP_LOG_H
#define YURI_STARTUP_LOG_H
#include <cstdio>
#include <cstdlib>
namespace YuriStartup {
inline void note(const char *stage) {
#ifdef __ANDROID__
    const char *path=std::getenv("YURI_RGSS_BOOT_LOG");
    if (!path || !*path) return;
    std::FILE *f=std::fopen(path,"ab");
    if (!f) return;
    if (std::fseek(f,0,SEEK_END)==0 && std::ftell(f)<32768)
        std::fprintf(f,"Native: %s\n",stage);
    std::fclose(f);
#else
    (void)stage;
#endif
}
}
#endif
