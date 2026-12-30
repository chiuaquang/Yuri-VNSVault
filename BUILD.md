# Tài liệu kỹ thuật và hướng dẫn build

## GitHub checkout — khôi phục tài nguyên đóng gói
Toàn bộ mã nguồn văn bản có thể xem ngay tại repository. Tài nguyên nhị phân và các tệp legacy không phải UTF-8 được đóng gói không mất dữ liệu trong `.packed-assets/` để tránh giới hạn kích thước khi tải lên. Trước khi mở Android Studio hoặc chạy Gradle lần đầu, chạy `python3 restore-packed-assets.py`. Các script `build.sh` và `build-native.sh` tự chạy bước này nếu đang ở checkout GitHub. Script xác minh SHA-256, khôi phục đúng đường dẫn và quyền thực thi; không ghi đè bản chỉnh sửa khác với bản gốc. Không chứa keystore riêng hay dữ liệu game của người dùng.

## Build

- Android SDK platform 35, build-tools 35.0.0; JDK 17+; Gradle wrapper 8.9; Android Gradle plugin 8.7.3. Embedded WOLF uses Kotlin 2.0.21, NDK 28.0.13004108 and CMake 3.22.1 (`sdkmanager "ndk;28.0.13004108" "cmake;3.22.1"`).
- Create `local.properties` with `sdk.dir=/path/to/android-sdk` or set `ANDROID_HOME`.
- `./build.sh` creates a development keystore if none is present and packages the signed release APK. For an existing install, keep the same private signing key. To sign with a privately held release key, set the environment variables `YURI_SIGNING_STORE`, `YURI_SIGNING_STORE_PASSWORD`, `YURI_SIGNING_ALIAS` and `YURI_SIGNING_KEY_PASSWORD` before building. Never commit these values or the private keystore. The source ZIP does not include a signing key. For lint run `./gradlew lintVitalRelease` separately. Prebuilt runtime libraries are included; see license/provenance.
- `./tests/run-jvm.sh` uses `ANDROID_JAR`, `ECJ_JAR` (ECJ 3.39.0), `JSON_JAR` (org.json 20240303). Fixtures contain no commercial game files.

## WOLF RPG native module (embedded)

`:wolf-runtime` is a library in the main Yuri APK (not a separate install). Android 11/API30+ is required to launch WOLF only; existing engines retain minSdk26. `./gradlew :wolf-runtime:assembleRelease` builds the library, and the main release build compiles and packages `libwolf_android.so` automatically. The source pins and notices are in `wolf-runtime/README.md` and `wolf-runtime/NOTICE.md`; the upstream LZ4 and nlohmann/json dependency archives are verified by SHA-256. Run `bash tests/run-wolf-core.sh` for independent synthetic native regressions. The optional environment `WOLF_LZ4_ZIP` points to a local verified LZ4 archive. No game file or Windows executable is a build input.

Save ZIP exports WCS and private overlay files, not a Windows save conversion. Game compatibility and frame pacing are experimental; device rendering/playback requires separate testing. The runtime does not provide WOLF translation or Trainer yet.

## Ren'Py native companion build
The companion is an independent Android application module (`:renpy-plugin`) so Ren'Py's SDL runtime cannot conflict with mkxp-z or ONScripter. Run `./build-renpy-plugin.sh` or `python3 tools/prepare-renpy-native.py` followed by `./gradlew :renpy-plugin:packageRelease`. The preparation script downloads pinned, verified public upstream engine assets and repacks only ARM64. It does not include game files. Sign both APKs with the same private key. Install both APKs, grant the plugin storage permission, and launch a shared-folder game from Yuri. Version selection supports listed engines only; device testing is still required. See third_party/renplay-native/NOTICE.md for source and license provenance.

## Install and play

1. Install `Yuri-VNSVault-v<version>-arm64.apk` on Android 8+ (ARM64). Package: `yuri.vnsvault.vn`. Project policy: keep `versionCode = 1` in both Gradle and the manifest; increment only `versionName`. Android rejects a normal downgrade from a higher versionCode and cannot upgrade an installation signed with a different key. Export games, saves and dictionaries before removing the old build.
2. The default copy/import destination for all engines is `/storage/emulated/0/Download/Yuri VNSVault`. Grant storage access when prompted. Existing linked folders remain in place. Use the toolbar **+** to link a game folder directly, copy a folder, or import ZIP/7z/RAR or a compatible MV/MZ/Ren’Py APK. APK import extracts compatible game assets, never executes the APK itself. Review detected entries before adding. **Quét thư mục game** can select a game collection, rescan the last selected folder, scan standard Games folders on internal/SD storage with permission, or scan app-managed Games; direct linking reads the files without copying. Grant all-files access only if choosing direct access.
3. Select a game's gallery card for detail. Use Start game, Save or Assistance. Runtime management lists install state. EasyRPG native SDL3, mkxp-z SDL2 and ONScripter are packaged as separate native libraries in the main APK. EasyRPG uses a private Java/JNI namespace and process. Ren'Py PC requires the companion signed Yuri Ren'Py Plugin APK, which bundles eight local ARM64 engines. Supply legally owned RTP files for games requiring them.
4. For translation choose Assistance → translation, or the translation destination; enable translation/trainer independently before launch. The original game source is not changed by live helper scripts. Save edits do change the imported save and create a backup.

## Features implemented and remaining verification

| Tsumigeya feature | Android implementation in this revision | Limits / status |
|---|---|---|
| Gallery/list + categories | Layout port of IOS LibraryView: 4:3 covers, list rows, recent strip, search, favorite, auto & custom categories, filters, ordering, privacy mode, review batch import, Games scan, folder relocation | Android visual/interaction testing on actual phone pending; desktop window/sidebar geometry necessarily differs |
| Game details | Full-page artwork, play, save, assistant, metadata, developer, release, category, notes, path, edit, remove without deleting files | local preview gallery and supported Steam/VNDB preview metadata added; alternate-language sibling switching not fully ported |
| Metadata | Steam AppID and title search, VNDB search/id, DLsite ID/URL and itch.io URL via public page metadata; preview/confirm, preserve manually edited title/covers when bulk linking, local metadata inference | No guaranteed scraping for age-/region-gated or layout-changed sites; no full DLsite title search, AI-assisted search, cover/gallery bulk queue parity yet |
| RPG Maker MV/MZ | Android WebView + loopback server, original Tsumigeya translation.js/cheats.js/panel.js port, live dialogue/UI replacement, dynamic missing-text capture, trainer value search/lock/controls, save bridge, virtual buttons | NW.js-specific native/Node plugins may not work under WebView; no real game verification yet |
| RPG Maker XP/VX/VX Ace | Native ARM64 mkxp-z library and original compatible Android SDL host integrated; gamepad, configurable overlay, FPS/log, game analyzer, RTP folder; original Tsumigeya rgss.rb preload with translation/trainer protocol, native value editor, archive text extraction from RGSS archives and loose Ruby Marshal | Prebuilt native runtime from upstream release, not built anew here; runtime startup and per-game compatibility not yet device-tested. Embedded archives may need live hook instead of loose translated files |
| RPG Maker 2000/2003 | Embedded native EasyRPG SDL3, optional WASM fallback, device inputs, offline LCF read-only database extraction and save editor (gold, items, switches, variables, actor stats, preservation of unknown chunks and backup) | WebAssembly gameplay, RTP and save mirror restoration not verified on device |
| Ren'Py | Native ARM64 companion (7.4/7.8 and 8.0–8.5), direct shared folder, bundled engines, exact minor selection, optional offline dictionary hook; Ren'Py Web remains separate | 6.x/8.6 not bundled; older runtime and translation hooks experimental; physical device verification pending |
| TyranoScript | HTML5 and safe ASAR extraction; original Tyrano translation/trainer/panel, `.ks` source extraction and patch | Electron/Node-specific features need adaptation; runtime unverified on device |
| NScripter | Native ONScripter ARM64; simple quoted text extraction/encoding-preserving offline patch; global save editor and save backup | ONS-specific format variance, video, font, global alias handling and test coverage incomplete |
| Translation workflow | Original 3 steps, edit, JSON/MTool/ParaTranz/CSV, code validation, export, AI provider presets/model listing, concurrency 1–16/batch size, user glossary/prompt, Google/DeepL/DeepLX/ML Kit offline, pause/resume/retry, selected display/font/word-wrap | AI-generated glossary, every export/import variant, full live parity across platforms remain incomplete; no real API/model translation was executed during build |
| Backups | MV/MZ file bridge, WASM mirror, recognized native saves, ZIP export/import, separate .yuri-bak before editing | unknown/custom saves require test; no user data modified during development |
| Other Tsumigeya engines | Original README documents KiriKiri, Siglus, Godot, Flash, Wine, etc. | These additional runtimes are **not yet ported**; no claim of parity with all original engines |

**This is not 100% parity or a guaranteed bug-free release.** It is a tested build and a substantially expanded Android implementation. Apple SwiftUI graphics and APIs cannot be compiled directly to Android; each native/runtime path needs separate verification. Source snapshots in `upstream-ui-reference/` show the exact mobile reference views used for the port. No screenshot is used as the functional UI. The five screenshots under docs/features are real Android activity views rendered by Robolectric with fictional sample games. Run `./gradlew testReleaseUnitTest --tests yuri.vnsvault.vn.FeaturePreviewTest` to reproduce. Real-game installation, input, save, and translation checks on an Android ARM64 device still need user-owned sample games.

Native Ren'Py live translation: the preparation script installs `renpy-plugin/runtime/yuri_native_translation.py` in the engine, without changing user game scripts. The game process initializes ML Kit separately, downloads a model once and translates locally. Tests: `python3 tests/native-hook-test.py`, `python3 tests/check-native-packs.py`, `tests/run-jvm.sh`.

### Offline translation runtime

Run `tools/prepare-offline-runtime.sh` before building a release with Zhiyi and Lingva. It fetches and verifies the official llama.cpp b13368 Android ARM64 runtime, restores only the needed ELF files to `src/main/lib/arm64-v8a`, and includes the runtime license. The launcher executable is installed as `libyuri_llama_server.so` in the extracted native-library directory, not writable app data. No model weights in the APK or source archive. Model downloads are optional inside Models; Android 9+ is required.

### Generic Inno Setup RTP reader (Android ARM64)

To prepare the pinned, separately named native Inno Setup reader libraries, install Python 3, dpkg-deb and patchelf (tested with 0.19.3), then run `python3 tools/prepare-rtp-inno.py` before building the APK. `build.sh` runs it automatically when missing. For offline build caches, use `--cache /path/to/verified-debs`; the script checks SHA-256 for every package. It downloads open-source tools only, never RPG Maker RTP assets. The reader extracts resource paths from user-selected Inno Setup archives without launching Windows executables. Unsupported installer formats and encrypted packages need an already-extracted resource folder/ZIP. See `src/main/assets/notices/rtp-inno/` for licenses and corresponding source references.

### RGSS WFcrypt helper

Build the dependency-free, 16 KiB aligned ARM64 Rijndael-CBC adapter with `ANDROID_NDK_HOME=/path/to/ndk bash tools/prepare-wfcrypt.sh` (or set `AARCH64_CC`, `AARCH64_AS`, `AARCH64_LD` to the compatible cross toolchain). `build.sh` prepares the file if missing; direct Gradle builds must prepare it first. The shared object is generated into `src/main/lib/arm64-v8a`. Host synthetic tests: `python3 tests/wfcrypt-test.py`. No game key, data, or Windows DLL is included.

### RGSS renderer scaling (current packaged runtime vs source repair)

The packaged ARM64 mkxp-z runtime supports nearest-neighbor ("Nét") and linear ("Mượt") output filtering through the existing `smoothScaling` setting. Yuri keeps the original game's logical size and aspect ratio. Optional per-game frame skipping and skipping the eager directory cache are explicit settings; the cache override needed by WFcrypt is still retained.

The bundled native library is prebuilt. Source-only repairs in `display/graphics.cpp` and `display/scaling-policy.h` guard integer scaling against zero-sized intermediate framebuffers, undersized displays, stale resize coordinates and duplicated transition blits. The host geometry test (`c++ -std=c++11 tests/rgss-scaling-policy-test.cpp -o /tmp/rgss-scaling-test && /tmp/rgss-scaling-test`) does **not** rebuild or test the Android GPU runtime. Integer mode stays disabled in the released launcher until mkxp-z is rebuilt with its full Android NDK dependencies and validated on devices. `build-native.sh` currently builds ONScripter, not mkxp-z.

### Embedded EasyRPG build
Use the source-pinned instructions in [third_party/yuri-easy-native/embedded/README.md](third_party/yuri-easy-native/embedded/README.md). The generated module is not a separately installable runtime.
