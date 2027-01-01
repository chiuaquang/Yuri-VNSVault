# wolf-core

Copyright 2026 wolf-core contributors

本项目的原创代码采用 [Apache License 2.0](LICENSE)。下列组件保留各自的版权和许可。版本及校验值以 [CMakeLists.txt](CMakeLists.txt) 为准。

| 构建目标 | 组件与许可文本 |
| --- | --- |
| 核心库 | [LZ4 1.10.0 · BSD-2-Clause](licenses/lz4.txt) |
| 检查工具 | [nlohmann/json 3.12.0 · MIT](licenses/nlohmann-json.txt) |
| 桌面预览器 | [SDL3 3.4.2](licenses/SDL3.txt)、[SDL3_ttf 3.2.2](licenses/SDL3_ttf.txt) · zlib |
| 桌面图像与音频 | [stb_image、stb_vorbis](licenses/stb.txt)、[dr_mp3](licenses/dr_libs.txt) |

[第三方与参考来源清单](THIRD_PARTY_NOTICES.md) 区分构建依赖及格式、行为参考。项目不附带 WOLF RPG Editor、原版程序、游戏数据或字体。游戏和商标的权利归各权利人所有。

## Yuri VNSVault local changes (2026-12-31)

The original host is pinned at `639be51cadbb191398a4e4bd5f307d0479cc084f` and core at `486ae3dd4258cf8a25b93f03cd5fa3930853fbab`. Yuri embeds the host directly as an Android library with a nonexported lifecycle, private WCS saves, storage locking, Vietnamese UI, native/Java memory bounds, frame pacing, safe archive/path handling, standard UTF-8 JNI conversions, bounded diagnostics, and legacy WOLF VM compatibility changes. The affected source files and tests are distributed with Yuri under their applicable upstream licenses. No commercial game files, save data, or editor executables are distributed.
