# Tyranor-Next-WOLF

Copyright 2026 Tyranor-Next-WOLF contributors

本仓库原创宿主代码及随附工具采用 [GNU GPL 第 3 版或更新版本](LICENSE)（SPDX `GPL-3.0-or-later`）。独立依赖沿用各自许可。分发 APK 时请向接收者提供对应版本的完整源码，包含构建脚本和所固定的核心源码。

| 组件 | 用途与许可 |
| --- | --- |
| [wolf-core](wolf-core) | 独立 C++20 核心，Apache-2.0。具体提交由 Git 子模块记录 |
| [LZ4 1.10.0](wolf-core/licenses/lz4.txt) | 核心压缩与解压，BSD-2-Clause |
| [nlohmann/json 3.12.0](wolf-core/licenses/nlohmann-json.txt) | JNI 状态序列化，MIT |
| Kotlin 标准库 | Android 宿主，Apache-2.0 |
| Android NDK libc++ | 静态链接的 C++ 运行库，Apache-2.0 with LLVM Exceptions，详见 NDK 声明 |
| Gradle Wrapper | 仓库构建工具，Apache-2.0，不打入 APK |

APK 的 `assets/licenses/` 内附宿主及核心许可、第三方文本和 NDK 工具链声明。核心的 SDL、stb 和 dr_libs 桌面组件不参与 Android 构建。

本项目独立开发，未附带原版程序、游戏素材、字体、存档或 Tyranor Next 主应用。名称、商标与游戏内容归各自权利人所有。

## Yuri VNSVault local changes (2026-12-31)

The original host is pinned at `639be51cadbb191398a4e4bd5f307d0479cc084f` and core at `486ae3dd4258cf8a25b93f03cd5fa3930853fbab`. Yuri embeds the host directly as an Android library with a nonexported lifecycle, private WCS saves, storage locking, Vietnamese UI, native/Java memory bounds, frame pacing, safe archive/path handling, standard UTF-8 JNI conversions, bounded diagnostics, and legacy WOLF VM compatibility changes. The affected source files and tests are distributed with Yuri under their applicable upstream licenses. No commercial game files, save data, or editor executables are distributed.
