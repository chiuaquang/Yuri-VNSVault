# Yuri VNSVault — Android ARM64

**Package name:** `yuri.vnsvault.vn`  
**Version:** `0.2.5`  
**Reference:** [Tsumigeya](https://github.com/Yometenma/Tsumigeya), commit `7bef278fb56e9612728c266b6958562b12f4c455`. The user's supplied Tsumigeya-main.zip was downloaded and compared: all 27 checked README/view/theme/screenshot files matched the cloned source byte-for-byte.

This is a native Android port of the Tsumigeya mobile design and features, not a SwiftUI app wrapped in a screenshot. On a phone, the port follows the iOS layout: grouped surfaces, rose accent (#DB5985), toolbar filter/add, cover gallery 4:3, compact list, category chips, recent-play strip, full game detail, engine rows, settings and the original three-stage translation workflow. A dedicated translation destination is retained for convenience. Light theme is the default; dark and system themes are available. The new original pixel-art lily/book/keyhole icon is packaged as an actual adaptive Android launcher icon.

## Install and play

1. Install `Yuri-VNSVault-v0.2.5-ARM64.apk` on Android 8+ (ARM64). Because the package name changed from the previous test app, this installs as a separate app and will not erase the older installation. Export old saves before moving games; Android does not share private storage across packages.
2. In Settings choose an app-private internal or SD volume. Use the toolbar **+** to import a folder, ZIP or 7z; review discovered entries before adding. The game is copied into the selected app-managed Games directory. Manage or scan that directory later.
3. Select a game's gallery card for detail. Use Start game, Save or Assistance. Runtime management lists install state. Ren'Py and EasyRPG download their official runtime once; mkxp-z and ONScripter are packaged native libraries. Supply legally owned RTP files for games requiring them.
4. For translation choose Assistance → translation, or the translation destination; enable translation/trainer independently before launch. The original game source is not changed by live helper scripts. Save edits do change the imported save and create a backup.

## Features implemented and remaining verification

| Tsumigeya feature | Android implementation in this revision | Limits / status |
|---|---|---|
| Gallery/list + categories | Layout port of IOS LibraryView: 4:3 covers, list rows, recent strip, search, favorite, auto & custom categories, filters, ordering, privacy mode, review batch import, Games scan, folder relocation | Android visual/interaction testing on actual phone pending; desktop window/sidebar geometry necessarily differs |
| Game details | Full-page artwork, play, save, assistant, metadata, developer, release, category, notes, path, edit, remove without deleting files | screenshot gallery and alternate-language sibling switching not fully ported |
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

**This is not 100% parity or a guaranteed bug-free release.** It is a tested build and a substantially expanded Android implementation. Apple SwiftUI graphics and APIs cannot be compiled directly to Android; each native/runtime path needs separate verification. Source snapshots in `upstream-ui-reference/` show the exact mobile reference views used for the port. No screenshot is used as the functional UI. Real-game installation, input, save, and translation checks on an Android ARM64 device still need user-owned sample games.

## Build

- Android SDK platform 35, build-tools 35.0.0; JDK 17+; Gradle wrapper 8.9; Android Gradle plugin 8.7.3.
- Create `local.properties` with `sdk.dir=/path/to/android-sdk` or set `ANDROID_HOME`.
- `./build.sh` creates a development keystore if none is present and packages the signed release APK. For an existing install, keep the same private signing key. The source ZIP does not include a signing key. For lint run `./gradlew lintVitalRelease` separately. Prebuilt runtime libraries are included; see license/provenance.
- `./tests/run-jvm.sh` uses `ANDROID_JAR`, `ECJ_JAR` (ECJ 3.39.0), `JSON_JAR` (org.json 20240303). Fixtures contain no commercial game files.

## Source and licensing

- Tsumigeya: GPL-3.0 source and UI reference at commit above. `src/main/assets/tsumigeya-assist/` includes the original trainer/translation code plus Android loader/bridge and responsive panel/localization adaptations. See `LICENSE`.
- ONScripter Android Engine: GPL source at `https://github.com/matthewn4444/onscripter-engine-android`, commit `523b97af718015bb108c99b8d2ec5e628755a2f9`. Vendor source included, NDK r27c fixes preserved. Original engine copyrights and dependencies retain their own licenses.
- mkxp-z Android Reworked: upstream GPL project https://github.com/BookerRues9/mkxp-z-android-reworked tag `1.0.2`, commit `a36f0d6d77dc84bd531f5c4ce2a88a15337e1e3f`. ARM64 native libraries taken from upstream's `mkxp-z-0.3.0-arm64-v8a-release.apk`, paired with that tag's Java/SDL source. Build scripts and dependency definitions in `third_party/mkxp-z-android-reworked/`; Android library module contains adapted host, including game-specific paths and Tsumigeya command protocol. No original launcher is exposed as a separate app.
- EasyRPG Player (GPLv3): runtime downloaded on demand from easyrpg.org/play/. Ren'Py Web support 8.5.2 is downloaded on demand from renpy.org. Google ML Kit 17.0.3 for on-device translation; model download requires connectivity initially; Google's SDK terms apply.
- App icon is an original pixel-art design, not the original Tsumigeya icon. No commercial game content, game music, or DRM material is included.

## 0.2.1 — hotfix nhập game chậm

- **Liên kết thư mục game (nhanh):** chọn một thư mục game đã giải nén trong bộ nhớ trong hoặc thẻ SD. Kiểm tra tệp nhận diện engine ở thư mục gốc trước, không sao chép dữ liệu game. Android 11+ có thể yêu cầu quyền quản lý tất cả tệp để các runtime native đọc được đường dẫn trực tiếp; quyền chỉ được mở khi người dùng chọn. App chỉ quét thư mục đã chọn. Nếu không muốn cấp quyền, vẫn dùng sao chép có tiến độ.
- **Sao chép thư mục / ZIP / 7z:** tiến độ theo số tệp, dung lượng và tên tệp, cập nhật tối đa vài lần/giây; nút Hủy dừng đọc/ghi và dọn bản sao chưa hoàn thành. Không xóa tệp từ nguồn. ZIP/7z vẫn phải giải nén. ASAR đóng gói có thể cần chế độ sao chép.
- Liên kết được lưu trong danh sách thư viện. Native runtime có thể ghi save trong thư mục đã liên kết khi chạy game; MV/MZ vẫn dùng cầu save riêng và chỉ nhập save cũ lần đầu khi khởi chạy.
- Test fixture 5.000 tệp tài nguyên RPG nhận diện engine trực tiếp bằng marker, không sao chép game; đây là test desktop, không phải benchmark trên A17 5G. 35 kiểm thử dữ liệu passed. Không tuyên bố mọi game/RTP/plugin đã được thử trên Android.
- Package giữ `yuri.vnsvault.vn`; versionCode 3; APK ký bằng cùng khóa development của v0.2.0 để cập nhật chồng lên bản cũ.

### Việt hóa bản 0.2.1
- Giao diện dịch, Trainer, trợ giúp, thông báo và lỗi của các script hỗ trợ đã được chuyển sang tiếng Việt.
- Các chuỗi giao diện Android của mkxp-z được Việt hóa; giữ nguyên tên engine, mã lệnh, biểu thức nhận diện trò chơi và biến định dạng.
- Không tự sửa lời thoại gốc của game; dùng công cụ Việt hóa và chọn ngôn ngữ đích tiếng Việt để dịch nội dung game.

### Khắc phục âm thanh
- WebView nối lại AudioContext khi người chơi chạm màn hình hoặc quay lại game; menu trong game có mục Khôi phục âm thanh.
- Với RPG Maker MV/MZ, nếu tên tệp viết hoa/thường khác nhau hoặc game chỉ có OGG thay cho M4A (hoặc ngược lại), máy chủ cục bộ thử tệp tương ứng, kể cả tên đuôi âm thanh mã hóa của MV. Không chuyển đổi hoặc chỉnh sửa nhạc game.
- Nút âm lượng điều khiển âm lượng đa phương tiện trong trình chơi WebView. Kiểm tra thực tế trên điện thoại vẫn cần thiết.

## 0.2.2 — chọn ngôn ngữ dịch
- Trong **Việt hóa → Dịch và hiệu đính**, chọn **Ngôn ngữ gốc** (tự nhận diện hoặc chọn thủ công) và **Ngôn ngữ đích** (mặc định tiếng Việt). 21 ngôn ngữ đích, lựa chọn được lưu riêng cho từng game.
- AI, Google Translate, DeepL, DeepLX và Google ML Kit nhận mã/ngôn ngữ tương ứng. Khả năng hỗ trợ từng cặp tùy dịch vụ; ML Kit cần nguồn cụ thể, không hỗ trợ xuất Trung phồn thể. Không kiểm thử dịch thực tế bằng tài khoản/API bên ngoài.
- Từ điển lưu riêng theo cặp gốc/đích; tự nhận diện → Việt dùng tệp cũ, không xóa bản dịch đã tạo. Chọn cặp xong rồi trích xuất, dịch và bật bản dịch khi chơi.
- APK ký cùng khóa phát triển, package yuri.vnsvault.vn, versionCode 4.
- Nút **Dịch ngay** và **Áp dụng bản dịch** luôn ở đầu màn hình. Sau khi hàng chờ dịch tạo bản dịch, app tự bật bản dịch khi chơi. Nếu chưa có bản dịch, app giải thích rõ cần dịch/nhập từ điển trước.
- Menu trong game WebView có mục **Dịch / Việt hóa**: mở xưởng dịch, bật/tắt bản dịch, kiểm tra trạng thái. MV/MZ và Tyrano cập nhật từ điển cho câu tiếp theo khi quay lại từ xưởng dịch cùng cặp ngôn ngữ; đổi cặp hoặc dịch cơ sở dữ liệu đã nạp cần lưu và mở lại game. Ren'Py và engine native cần mở lại game.
- Thu thập câu chưa dịch theo lô tối đa 100 dòng/yêu cầu, gửi các lô tiếp theo thay vì chỉ 100 câu đầu tiên.

## 0.2.3 — Index-Translate và sửa hàng chờ
- Dịch vụ Index-Translate công khai của Bilibili: 2B, 9B (mặc định), 35B-A3B, endpoint chính thức và prompt JSON theo SDK mẫu [call_api.py](https://github.com/bilibili/Index-Translate/blob/main/inference/llm/call_api.py). Không cần API key, cần Internet; 35B có thể timeout. Dùng batch nhỏ và tối đa 3 luồng.
- Test API trực tiếp bằng câu giả lập: cả ba model đáp ứng Anh → Việt; kết quả lô 2B/9B giữ mã và xuống dòng; 35B-A3B lô thử gặp HTTP 504 một lần. Không gửi dữ liệu trò chơi thật trong thử nghiệm.
- Google Translate thử nghiệm: hiển thị nguyên nhân HTTP, tự dừng khi bị giới hạn/chuyển hướng hoặc lỗi liên tiếp; không chuyển hướng tới trang xác minh. Hỗ trợ ML Kit offline hoặc Index-Translate thay thế.
- Các dịch vụ đơn dòng chỉ dịch phần ngôn ngữ tự nhiên, không gửi mã định dạng và xuống dòng cho bộ dịch. Hàng chờ kiểm thử một mục trước khi chạy; lưu tiến độ định kỳ và khi dừng.
- Trích xuất có thể hủy; lần mở sau đọc cache catalog và nhập thêm câu còn thiếu. Cấu hình mở được trong lúc đọc; bắt đầu dịch được xếp hàng sau trích xuất. Dừng ngắt tác vụ dịch và yêu cầu mạng đang chạy; tải model ML Kit do Google quản lý có thể tiếp tục ở nền.
- Hiển thị phần trăm dòng đã dịch; giai đoạn tải/kiểm tra model ML Kit dùng thanh tiến độ không xác định và thời gian chờ, vì SDK không cung cấp phần trăm byte tải xuống.

## 0.2.4 — Google ML Kit tự nhận diện và Google Cloud
- ML Kit Language Identification 17.0.6 tích hợp sẵn trong APK: nếu ngôn ngữ gốc là Tự nhận diện, lấy mẫu văn bản để xác định ngôn ngữ chính, hiển thị kết quả và tải model tương ứng. Nếu không nhận diện được, báo chọn nguồn thủ công. Model dịch tải qua Wi-Fi, sau đó dịch offline.
- Google Cloud Translation Basic v2 là lựa chọn riêng, dùng API chính thức với API key do người dùng nhập và chấp nhận hạn mức/chi phí. Không lưu key. Google Free không chính thức vẫn có thể bị Google chặn HTTP 302; không tìm cách vượt xác minh.
- Khả năng nhận diện ngôn ngữ và tải model cần kiểm thử trên Android thực tế.

## 0.2.5 — dịch trực tiếp trong RPG Maker MV/MZ
- Trong game bấm **☰ → Dịch trực tiếp (Realtime)** rồi chọn Index-Translate 9B/2B/35B-A3B, Google ML Kit (offline) hoặc Google Free thử nghiệm. Chọn ngôn ngữ trong xưởng dịch trước.
- Chỉ khi người chơi bật, hook MV/MZ thu thập hội thoại/lựa chọn/chữ cuộn xuất hiện, giữ mã game, dịch theo lô nhỏ và đưa bản dịch vào cửa sổ game; không yêu cầu trích xuất/dịch hết game trước. Render hook cập nhật chữ menu từ cache và làm mới cửa sổ hợp lệ.
- Game chờ tối đa 8 giây ở tầng lệnh interpreter, có thể bấm để bỏ qua, tránh treo game. Dịch vụ trực tuyến chỉ nhận text cần dịch; bản dịch được ghi vào từ điển của cặp ngôn ngữ đã chọn. Nếu dịch vụ bị chặn, chế độ tự dừng.
- Google Free vẫn là endpoint không chính thức có thể trả HTTP 302/429; ML Kit cần các model tải lần đầu qua Wi-Fi. Index-Translate 9B là lựa chọn thử trước.
- Cơ chế chờ interpreter, cache và render hook tham khảo [TrRPG v2.2.0](https://github.com/chiuaquang/TrRPG), MIT © Dex Bill, commit dad4f3099c684d85193ebebb50703946907243a4. Nguồn gốc trong third_party/trrpg-reference; plugin gốc chỉ lưu để đối chiếu, không tự gọi dịch vụ mạng.
- Realtime hiện chỉ triển khai cho RPG Maker MV/MZ; các engine khác dùng quy trình từ điển. Kiểm thử JS giả lập xác minh chờ hội thoại/lựa chọn, hiện kết quả, cache và dừng; chưa kiểm thử game thật trên Android.

## GitHub checkout — khôi phục tài nguyên đóng gói
Toàn bộ mã nguồn văn bản có thể xem ngay tại repository. Tài nguyên nhị phân và các tệp legacy không phải UTF-8 được đóng gói không mất dữ liệu trong `.packed-assets/` để tránh giới hạn kích thước khi tải lên. Trước khi mở Android Studio hoặc chạy Gradle lần đầu, chạy `python3 restore-packed-assets.py`. Các script `build.sh` và `build-native.sh` tự chạy bước này nếu đang ở checkout GitHub. Script xác minh SHA-256, khôi phục đúng đường dẫn và quyền thực thi; không ghi đè bản chỉnh sửa khác với bản gốc. Không chứa keystore riêng hay dữ liệu game của người dùng.
