# Tài liệu kỹ thuật và hướng dẫn build

## GitHub checkout — khôi phục tài nguyên đóng gói
Toàn bộ mã nguồn văn bản có thể xem ngay tại repository. Tài nguyên nhị phân và các tệp legacy không phải UTF-8 được đóng gói không mất dữ liệu trong `.packed-assets/` để tránh giới hạn kích thước khi tải lên. Trước khi mở Android Studio hoặc chạy Gradle lần đầu, chạy `python3 restore-packed-assets.py`. Các script `build.sh` và `build-native.sh` tự chạy bước này nếu đang ở checkout GitHub. Script xác minh SHA-256, khôi phục đúng đường dẫn và quyền thực thi; không ghi đè bản chỉnh sửa khác với bản gốc. Không chứa keystore riêng hay dữ liệu game của người dùng.

## Build

- Android SDK platform 35, build-tools 35.0.0; JDK 17+; Gradle wrapper 8.9; Android Gradle plugin 8.7.3.
- Create `local.properties` with `sdk.dir=/path/to/android-sdk` or set `ANDROID_HOME`.
- `./build.sh` creates a development keystore if none is present and packages the signed release APK. For an existing install, keep the same private signing key. To sign with a privately held release key, set the environment variables `YURI_SIGNING_STORE`, `YURI_SIGNING_STORE_PASSWORD`, `YURI_SIGNING_ALIAS` and `YURI_SIGNING_KEY_PASSWORD` before building. Never commit these values or the private keystore. The source ZIP does not include a signing key. For lint run `./gradlew lintVitalRelease` separately. Prebuilt runtime libraries are included; see license/provenance.
- `./tests/run-jvm.sh` uses `ANDROID_JAR`, `ECJ_JAR` (ECJ 3.39.0), `JSON_JAR` (org.json 20240303). Fixtures contain no commercial game files.

## Install and play

1. Install `Yuri-VNSVault-v0.2.6-ARM64.apk` on Android 8+ (ARM64). Package: `yuri.vnsvault.vn`. Android cannot upgrade an installation signed with a different key; export games, saves and dictionaries before uninstalling an old differently signed build.
2. In Settings choose an app-private internal or SD volume. Use the toolbar **+** to import a folder, ZIP or 7z; review discovered entries before adding. The game is copied into the selected app-managed Games directory. Manage or scan that directory later.
3. Select a game's gallery card for detail. Use Start game, Save or Assistance. Runtime management lists install state. Ren'Py and EasyRPG download their official runtime once; mkxp-z and ONScripter are packaged native libraries. Supply legally owned RTP files for games requiring them.
4. For translation choose Assistance → translation, or the translation destination; enable translation/trainer independently before launch. The original game source is not changed by live helper scripts. Save edits do change the imported save and create a backup.

## Features implemented and remaining verification

| Tsumigeya feature | Android implementation in this revision | Limits / status |
|---|---|---|
| Gallery/list + categories | Layout port of IOS LibraryView: 4:3 covers, list rows, recent strip, search, favorite, auto & custom categories, filters, ordering, privacy mode, review batch import, Games scan, folder relocation | Android visual/interaction testing on actual phone pending; desktop window/sidebar geometry necessarily differs |
| Game details | Full-page artwork, play, save, assistant, metadata, developer, release, category, notes, path, edit, remove without deleting files | local preview gallery and supported Steam/VNDB preview metadata added; alternate-language sibling switching not fully ported |
| Metadata | Steam AppID and title search, VNDB search/id, DLsite ID/URL and itch.io URL via public page metadata; preview/confirm, preserve manually edited title/covers when bulk linking, local metadata inference | No guaranteed scraping for age-/region-gated or layout-changed sites; no full DLsite title search, AI-assisted search, cover/gallery bulk queue parity yet |
| RPG Maker MV/MZ | Android WebView + loopback server, original Tsumigeya translation.js/cheats.js/panel.js port, live dialogue/UI replacement, dynamic missing-text capture, trainer value search/lock/controls, save bridge, virtual buttons | NW.js-specific native/Node plugins may not work under WebView; no real game verification yet |
| RPG Maker XP/VX/VX Ace | Native ARM64 mkxp-z library and original compatible Android SDL host integrated; gamepad, configurable overlay, FPS/log, game analyzer, RTP folder; original Tsumigeya rgss.rb preload with translation/trainer protocol, native value editor, archive text extraction from RGSS archives and loose Ruby Marshal | Prebuilt native runtime from upstream release, not built anew here; runtime startup and per-game compatibility not yet device-tested. Embedded archives may need live hook instead of loose translated files |
| RPG Maker 2000/2003 | Official EasyRPG WASM download, local manifest, device inputs, offline LCF read-only database extraction and save editor (gold, items, switches, variables, actor stats, preservation of unknown chunks and backup) | WebAssembly gameplay, RTP and save mirror restoration not verified on device |
| Ren'Py | Official 8.5.2 Web support; streaming ZIP; source .rpy extraction, original renpy.py runtime assistance adapted to WASM, experimental state/missing/extracted file bridge and trainer | Native Python extensions/older versions/compiled archive behavior and bridge require actual device tests; no guarantee all PC games launch |
| TyranoScript | HTML5 and safe ASAR extraction; original Tyrano translation/trainer/panel, `.ks` source extraction and patch | Electron/Node-specific features need adaptation; runtime unverified on device |
| NScripter | Native ONScripter ARM64; simple quoted text extraction/encoding-preserving offline patch; global save editor and save backup | ONS-specific format variance, video, font, global alias handling and test coverage incomplete |
| Translation workflow | Original 3 steps, edit, JSON/MTool/ParaTranz/CSV, code validation, export, AI provider presets/model listing, concurrency 1–16/batch size, user glossary/prompt, Google/DeepL/DeepLX/ML Kit offline, pause/resume/retry, selected display/font/word-wrap | AI-generated glossary, every export/import variant, full live parity across platforms remain incomplete; no real API/model translation was executed during build |
| Backups | MV/MZ file bridge, WASM mirror, recognized native saves, ZIP export/import, separate .yuri-bak before editing | unknown/custom saves require test; no user data modified during development |
| Other Tsumigeya engines | Original README documents KiriKiri, Siglus, Godot, Flash, Wine, etc. | These additional runtimes are **not yet ported**; no claim of parity with all original engines |

**This is not 100% parity or a guaranteed bug-free release.** It is a tested build and a substantially expanded Android implementation. Apple SwiftUI graphics and APIs cannot be compiled directly to Android; each native/runtime path needs separate verification. Source snapshots in `upstream-ui-reference/` show the exact mobile reference views used for the port. No screenshot is used as the functional UI. The five screenshots under docs/features are real Android activity views rendered by Robolectric with fictional sample games. Run `./gradlew testReleaseUnitTest --tests yuri.vnsvault.vn.FeaturePreviewTest` to reproduce. Real-game installation, input, save, and translation checks on an Android ARM64 device still need user-owned sample games.
