# Thông tin giấy phép và nguồn mở

## Source and licensing

- Tsumigeya: GPL-3.0 source and UI reference at commit above. `src/main/assets/tsumigeya-assist/` includes the original trainer/translation code plus Android loader/bridge and responsive panel/localization adaptations. See `LICENSE`.
- ONScripter Android Engine: GPL source at `https://github.com/matthewn4444/onscripter-engine-android`, commit `523b97af718015bb108c99b8d2ec5e628755a2f9`. Vendor source included, NDK r27c fixes preserved. Original engine copyrights and dependencies retain their own licenses.
- mkxp-z Android Reworked: upstream GPL project https://github.com/BookerRues9/mkxp-z-android-reworked tag `1.0.2`, commit `a36f0d6d77dc84bd531f5c4ce2a88a15337e1e3f`. ARM64 native libraries taken from upstream's `mkxp-z-0.3.0-arm64-v8a-release.apk`, paired with that tag's Java/SDL source. Build scripts and dependency definitions in `third_party/mkxp-z-android-reworked/`; Android library module contains adapted host, including game-specific paths and Tsumigeya command protocol. No original launcher is exposed as a separate app.
- EasyRPG Player (GPLv3): runtime downloaded on demand from easyrpg.org/play/. Ren'Py Web support 8.5.2 is downloaded on demand from renpy.org. Google ML Kit 17.0.3 for on-device translation; model download requires connectivity initially; Google's SDK terms apply.
- App branding uses the image supplied by the project owner; no game files, game music, or DRM material is included.
- TrRPG 2.2.0: [upstream](https://github.com/chiuaquang/TrRPG), MIT © Dex Bill, commit `dad4f3099c684d85193ebebb50703946907243a4`. Cơ chế chờ interpreter, cache và render hook được tham khảo cho dịch trực tiếp MV/MZ. Bản tham chiếu nguyên gốc và giấy phép nằm tại `third_party/trrpg-reference/`.

## Native Ren'Py companion (0.2.8)
Java host adapted from [RenPlay](https://github.com/Reset171/RenPlay) (GPL-3.0), and legacy runtime assets derived from [MINE-SE](https://github.com/New-Traduction-Club/MINE-SE) (MIT wrapper; upstream engines retain their own licenses). Sources, pinned hashes, and instructions: [third_party/renplay-native/NOTICE.md](third_party/renplay-native/NOTICE.md). Ren'Py and its libraries include software under different licenses including LGPL; upstream source and terms: https://www.renpy.org/doc/html/license.html. No game files or key are distributed.

## Icon (0.2.9)
[Gray cyan hair anime girl](https://commons.wikimedia.org/wiki/File:Gray_cyan_hair_anime_girl.png) by HoshinoAomi03, July 2021, [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). The existing artwork is cropped and reframed for the launcher; the image adaptations retain the same license. No generative AI was used. The original and notice are preserved in the v0.2.9 tag.

## Icon (0.2.10)
Image supplied by the project owner; resized for all app and plugin brand resources. Original artwork and copyright remain with the respective rights holder. See third_party/yuri-avatar/NOTICE.md.

## RAR import
[libarchive-android v1.1.6](https://github.com/zhanghai/libarchive-android/tree/v1.1.6) (Apache-2.0 wrapper, bundled [libarchive](https://github.com/libarchive/libarchive) 3.8.1 and its dependencies retain their own licenses) is used to extract compatible RAR/RAR5 game archives. No package from the APK is installed or executed.
