# Thông tin giấy phép và nguồn mở

## Source and licensing

- Tsumigeya: GPL-3.0 source and UI reference at commit above. `src/main/assets/tsumigeya-assist/` includes the original trainer/translation code plus Android loader/bridge and responsive panel/localization adaptations. See `LICENSE`.
- ONScripter Android Engine: GPL source at `https://github.com/matthewn4444/onscripter-engine-android`, commit `523b97af718015bb108c99b8d2ec5e628755a2f9`. Vendor source included, NDK r27c fixes preserved. Original engine copyrights and dependencies retain their own licenses.
- mkxp-z Android Reworked: upstream GPL project https://github.com/BookerRues9/mkxp-z-android-reworked tag `1.0.2`, commit `a36f0d6d77dc84bd531f5c4ce2a88a15337e1e3f`. ARM64 native libraries taken from upstream's `mkxp-z-0.3.0-arm64-v8a-release.apk`, paired with that tag's Java/SDL source. Build scripts and dependency definitions in `third_party/mkxp-z-android-reworked/`; Android library module contains adapted host, including game-specific paths and Tsumigeya command protocol. No original launcher is exposed as a separate app.
- EasyRPG Player 0.8.2 (GPL-3.0-or-later) embedded native runtime; pinned Player/buildscripts/liblcf and patch/build recipe under third_party/yuri-easy-native. SDL3 3.4.22 (zlib) built from pinned source in a separate Java/JNI namespace. Licensed EasyRPG/RTP graphics subset CC BY 4.0 includes attribution in assets/yuri-rtp-graphics.zip; no proprietary RTP or music. Official WebAssembly remains optional fallback. Ren'Py Web support 8.5.2 is downloaded on demand from renpy.org. Google ML Kit 17.0.3 for on-device translation; model download requires connectivity initially; Google's SDK terms apply.
- Native LCF export schema: generated from EasyRPG/liblcf commit `2df84eb9dc9ce239dc0627763f7e4c92e9a2aabb` (MIT), via `tools/generate-easy-lcf-schema.py`. Upstream copyright and license are bundled in `src/main/assets/licenses/liblcf-MIT.txt` and `third_party/yuri-easy-native/LIBLCF-LICENSE.txt`.
- App branding uses the image supplied by the project owner; no game files, game music, or DRM material is included.
- TrRPG 2.2.0: [upstream](https://github.com/chiuaquang/TrRPG), MIT © Dex Bill, commit `dad4f3099c684d85193ebebb50703946907243a4`. Cơ chế chờ interpreter, cache và render hook được tham khảo cho dịch trực tiếp MV/MZ. Bản tham chiếu nguyên gốc và giấy phép nằm tại `third_party/trrpg-reference/`.

## Native Ren'Py companion (0.2.8)
Java host adapted from [RenPlay](https://github.com/Reset171/RenPlay) (GPL-3.0), and legacy runtime assets derived from [MINE-SE](https://github.com/New-Traduction-Club/MINE-SE) (MIT wrapper; upstream engines retain their own licenses). Sources, pinned hashes, and instructions: [third_party/renplay-native/NOTICE.md](third_party/renplay-native/NOTICE.md). Ren'Py and its libraries include software under different licenses including LGPL; upstream source and terms: https://www.renpy.org/doc/html/license.html. No game files or key are distributed.

## Icon (0.2.9)
[Gray cyan hair anime girl](https://commons.wikimedia.org/wiki/File:Gray_cyan_hair_anime_girl.png) by HoshinoAomi03, July 2021, [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). The existing artwork is cropped and reframed for the launcher; the image adaptations retain the same license. No generative AI was used. The original and notice are preserved in the v0.2.9 tag.

## Icon (0.2.10)
Image supplied by the project owner; resized for all app and plugin brand resources. Original artwork and copyright remain with the respective rights holder. See third_party/yuri-avatar/NOTICE.md.

## RAR import
[Junrar v8.1.0](https://github.com/junrar/junrar/tree/v8.1.0) (UnRAR license, used only for decompression of RAR/RAR5 archives, not compression) and [Zip4j 2.11.6](https://github.com/srikanth-lingala/zip4j/tree/v2.11.6) (Apache-2.0, encrypted ZIP input) are separately licensed dependencies; their license notices apply. No package from the APK is installed or executed.

### Offline translation runtime and optional models

- [llama.cpp](https://github.com/ggml-org/llama.cpp) official CPU-only Android ARM64 release `b13368`, MIT. The APK includes the MIT notice and runtime libraries. Runtime requires Android 9+; source restoration: `tools/prepare-offline-runtime.sh` (SHA-256 pinned).
- [Zhiyi Translator 0.5B](https://huggingface.co/zhiyi-ime/zhiyi-ime-translator-0.5B), publisher declares Apache-2.0; V5-1209 Q4_K_M.
- [Lingva Buslik 0.8B](https://huggingface.co/alekringtonnn-ai/lingva-buslik-0.8b), publisher declares Apache-2.0; Q4_0, PLaMo lineage as described by publisher. Model weights are **not redistributed** by Yuri or bundled in the APK; optional downloads come directly from the respective model repository and are checked against published SHA-256 hashes. Consult upstream terms/provenance before redistributing weights.

### RGSS compatibility (0.2.23)
- Android Win32API adapter follows the pure-Ruby replacement approach in [Kawariki](https://github.com/Orochimarufan/Kawariki/tree/bb5ea9a79d5ca358c6f6bb8b3c31524beb29c7b4/mkxp) (GPL-3.0), and [Tsumigeya MkxpzCompat](https://github.com/Yometenma/Tsumigeya/blob/7bef278fb56e9612728c266b6958562b12f4c455/mac-native/Sources/TsumigeyaCore/MkxpzCompat.swift). Yuri's implementation for Android preserves the native MiniFFI class; unsupported Windows APIs are bounded compatibility stubs. No Windows DLL or third-party game scripts are redistributed.

## JoiPad input components (0.2.42)
- [JoiPad](https://github.com/joiplay/joipad), MIT, Copyright (c) 2021 JoiPlay, pinned commit `0a74ea17e224e6ef256c56d3eb5807de1a3df4c8`. The original `KeyboardUtils.java` and selected control vector resources (prefixed `joipad_`) are reused; Yuri supplies its own modern floating palette, game input and editor. Full original MIT text is bundled in `mkxp-runtime/src/main/assets/licenses/joipad-MIT.txt`. [Commons](https://github.com/joiplay/commons), MIT, commit `a389ce27960cc665b5fa05a9cf8f864ca38949f3`, was reviewed; no Commons runtime code or proprietary JoiPlay APK resources are redistributed.

### Pictogrammers Material Design Icons
The virtual-control icons under `mkxp-runtime/src/main/res/drawable/mdi_*.xml` are Android vector conversions of public SVGs from [@mdi/svg 7.0.96](https://www.npmjs.com/package/@mdi/svg/v/7.0.96), including controller/controller-off, cursor, four-point star, pencil, keyboard, undo, check, close and plus. Apache-2.0 (Pictogrammers Free License; full text in the bundled licenses directory). These are sourced from the public icon library, not from a decompiled APK.

### Additional official Ren’Py runtime packs
Yuri bundles the arm64-v8a runtime and matching Python/engine assets from official SDK and RAPT releases [7.5.3](https://www.renpy.org/release/7.5.3), [7.6.3](https://www.renpy.org/release/7.6.3), [7.7.1](https://www.renpy.org/release/7.7.1), [7.7.3](https://www.renpy.org/release/7.7.3), [7.8.7](https://www.renpy.org/release/7.8.7), [8.3.3](https://www.renpy.org/release/8.3.3), [8.3.4](https://www.renpy.org/release/8.3.4), [8.5.0](https://www.renpy.org/release/8.5.0). Official archive hashes and selected engine-only SDK member fingerprints for 7.6.3, 7.7.3 and 7.8.7 are pinned in `tools/official-renpy-pins.json`; SDK packaging and licensing details are included in each runtime asset. No commercial JoiPlay plugin binary was used.

## Ren’Py Live2D atlas rendering
The narrow cache-backed atlas texture path was adapted from upstream Ren’Py 7.7.1/8.2.1, commit 1a30d4dd8eb5d0f21ac8550703439db05fde0cc8, MIT (Tom Rothamel); the existing upstream copyright and license header are retained. Only the 7.6.3 engine Python source is patched; no JoiPlay APK binary or additional Cubism Core is distributed.

## Live2D Cubism (optional user-supplied SDK)
Yuri does not distribute Cubism Core, SDK sample models, or proprietary binaries. The optional importer accepts the Android ARM64 Core from a user-selected official [Cubism SDK for Native](https://www.live2d.com/en/sdk/download/native/) ZIP, after the user obtains it under Live2D's terms. Core is private to the installed plugin. See [Live2D licensing](https://www.live2d.com/en/sdk/license/) for publication terms, especially expandable applications.

## RPG Maker CAB self-extracting archives
- [cabextract 1.12](https://www.cabextract.org.uk/) (GPL-3.0), upstream source archive and Termux ARM64 distribution hashes in `third_party/cabextract/NOTICE.md`; the original license is bundled. The reader operates only on validated cabinet containers; Yuri never runs a Windows installer.

## Vietnamese fonts (0.2.47)
- [Noto Sans and Noto Serif](https://github.com/notofonts/noto-fonts), SIL Open Font License 1.1. The font binaries and full OFL license are bundled in `src/main/assets/yuri-fonts/`. Original font names are preserved.

### WOLF RPG (embedded ARM64 experimental)
- [Tyranor-Next-WOLF](https://github.com/SIRENA-Core/Tyranor-Next-WOLF), host pin `639be51cadbb191398a4e4bd5f307d0479cc084f`, GPL-3.0-or-later; [wolf-core](https://github.com/SIRENA-Core/wolf-core), core pin `486ae3dd4258cf8a25b93f03cd5fa3930853fbab`, Apache-2.0. Original notices and modified corresponding host/core source are under `wolf-runtime/`. LZ4 1.10.0 BSD-2-Clause; nlohmann/json 3.12.0 MIT; Kotlin stdlib Apache-2.0; Android NDK libc++ Apache-2.0 with LLVM exception. CMake dependencies are checksum-pinned. All relevant notices are packaged as APK assets. No original WOLF Editor or game content is included.
