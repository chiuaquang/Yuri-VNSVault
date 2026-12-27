<p align="center">
  <img src="docs/features/v0.2.10/banner.png" alt="Yuri VNSVault — Một thư viện, nhiều thế giới" width="900"/>
</p>
<p align="center">
  <strong>Trình chơi Visual Novel &amp; RPG Maker đa engine trên Android.</strong><br/>
  Quản lý thư viện · Khởi chạy trò chơi · Việt hóa trực tiếp
</p>
<p align="center">
  <a href="https://github.com/chiuaquang/Yuri-VNSVault/releases/latest"><img src="https://img.shields.io/github/v/release/chiuaquang/Yuri-VNSVault?style=flat-square&color=608ac2" alt="Bản mới nhất"/></a>
  <a href="https://github.com/chiuaquang/Yuri-VNSVault/releases"><img src="https://img.shields.io/github/downloads/chiuaquang/Yuri-VNSVault/total?style=flat-square&color=70a7c6" alt="Lượt tải"/></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-8268b7?style=flat-square" alt="GPL-3.0"/></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-34A853?style=flat-square&logo=android&logoColor=white" alt="Android 8.0 trở lên"/>
  <img src="https://img.shields.io/badge/ABI-arm64--v8a-526b96?style=flat-square" alt="ARM64"/>
</p>
<p align="center">
  <a href="https://github.com/chiuaquang/Yuri-VNSVault/releases/latest"><b>Tải ứng dụng</b></a> ·
  <a href="#engine-hỗ-trợ">Engine hỗ trợ</a> ·
  <a href="#việt-hóa-trò-chơi">Việt hóa</a> ·
  <a href="#models-hỗ-trợ">Models</a> ·
  <a href="Ver.md">Lịch sử phiên bản</a> ·
  <a href="BUILD.md">Build</a>
</p>
---
## ✨ Cập nhật mới nhất · v0.2.39
| Tính năng | Nội dung cập nhật |
|---|---|
| **RPG Maker XP / VX / VX Ace** | Xuất Data Việt hóa thật đúng định dạng engine; dùng lại bản dịch đã lưu, không tạo JSON công khai mới. Chữ menu trạng thái, nhiệm vụ, thông tin và thoại ưu tiên bản dịch trong game, cập nhật chữ tĩnh khi an toàn. |
| **Giao diện chơi** | Giới hạn chiều rộng khung thoại, tự xuống dòng khi đủ chỗ; icon Yuri ở gần góc trên phải, kéo thả và ghi nhớ vị trí. |
| **Trợ giúp RPG Maker** | MV/MZ có cùng bố cục với XP/VX/VX Ace: Trainer, Việt hóa, dịch trực tiếp, model, kiểu hiển thị, xuống dòng và cỡ chữ. |
| **Models** | Nhớ lựa chọn theo từng game giữa Xưởng Việt hóa, trợ giúp và trong game. Thiếu model/gói ngôn ngữ offline sẽ thông báo và yêu cầu tải trước khi dịch. |
| **Thông tin cập nhật** | Cài đặt → Thông tin cập nhật: đọc lịch sử đầy đủ 40 phiên bản và nội dung sửa lỗi ngoại tuyến. |
| **Bản dịch và dữ liệu cũ** | Tái sử dụng catalog, từ điển và tiến độ đã lưu; chuyển đổi dữ liệu cũ an toàn, không yêu cầu dịch lại các câu đã có. |
[Tải bản mới nhất](https://github.com/chiuaquang/Yuri-VNSVault/releases/latest) · [Chi tiết v0.2.39](https://github.com/chiuaquang/Yuri-VNSVault/releases/tag/v0.2.39) · [Lịch sử tất cả phiên bản](Ver.md)
### RPG Maker XP / VX / VX Ace (mkxp-z)
- Menu Yuri trong game: Việt hóa trực tiếp, dịch tự động, tiến độ, sửa câu vừa hiện, Trainer và tùy chọn hiển thị/điều khiển. Ưu tiên lời thoại hiện tại và chuẩn bị trước câu tiếp theo; cập nhật văn bản đã lưu hoặc bản dịch về muộn khi có thể làm an toàn.
- Trainer dùng API RGSS thực tế, chỉ sửa dữ liệu hỗ trợ; không chạy mã người dùng. Có xuất/nhập save ZIP, bảo toàn save gốc khi thao tác.
- Tùy chọn hình ảnh sắc nét/mượt, tỷ lệ gốc, logo và khởi động theo từng game. Giữ nguyên mã điều khiển, loại tên tài nguyên/mã kỹ thuật khỏi Xưởng Việt hóa. Tham khảo [Tsumigeya](https://github.com/Yometenma/Tsumigeya) (GPL-3.0); khả năng tương thích script tùy biến cần kiểm tra thực tế.
## Giao diện
**Thư viện, nhập game và quản lý engine**
<p align="center">
  <img src="docs/features/v0.2.10/01-library.png" width="29%" alt="Thư viện"/>
  <img src="docs/features/v0.2.10/02-batch-import.png" width="29%" alt="Nhập game hàng loạt"/>
  <img src="docs/features/v0.2.10/03-engines.png" width="29%" alt="Quản lý engine"/>
</p>
**Chi tiết tác phẩm, giới thiệu ứng dụng và xưởng Việt hóa**
<p align="center">
  <img src="docs/features/v0.2.10/04-work-detail.png" width="29%" alt="Chi tiết tác phẩm"/>
  <img src="docs/features/v0.2.10/00-introduction.png" width="29%" alt="Giới thiệu ứng dụng"/>
  <img src="docs/features/v0.2.10/05-translation.png" width="29%" alt="Xưởng Việt hóa"/>
</p>
**Chế độ sáng / tối**
<p align="center">
  <img src="docs/features/v0.2.10/01-library.png" width="33%" alt="Chế độ sáng"/>
  <img src="docs/features/v0.2.10/06-library-dark.png" width="33%" alt="Chế độ tối"/>
</p>
*Các màn hình được dựng từ giao diện Android native bằng kiểm thử với dữ liệu minh họa. Xem [nguồn ảnh demo](docs/features/SOURCES.md); đây không phải danh sách game đã kiểm chứng khả năng chạy.*
## Tính năng
| | |
|---|---|
| **Thư viện game** | Ảnh bìa, lưới/danh sách, danh mục, tìm kiếm, yêu thích, ẩn ảnh riêng tư. |
| **Nhập game hàng loạt** | Thư mục, ZIP/7z/RAR và APK game tương thích, liên kết nhanh, quét game lồng nhau, tự nhận diện engine và ảnh bìa. |
| **Chơi đa engine** | Chơi qua WebView, runtime tích hợp hoặc plugin Ren’Py native ARM64. |
| **Việt hóa** | Trích xuất, chọn ngôn ngữ và dịch vụ, dịch tự động toàn bộ văn bản nhận diện được, theo dõi tiến độ, chia sẻ/nhập gói bản dịch, hiệu đính và dịch trực tiếp khi chơi trên engine tương thích. |
| **Điều khiển &amp; lưu game** | Phím cảm ứng, cài đặt hiển thị, trainer và quản lý save tùy engine. |
| **Giao diện** | Sáng/tối, tùy chỉnh thư viện, trợ giúp RPG Maker chung, icon kéo thả, lịch sử cập nhật ngoại tuyến. |
## Engine hỗ trợ
| Game / engine | Tệp nhận diện thường gặp | Môi trường chạy |
|---|---|---|
| RPG Maker MV | `index.html`, `js/rpg_core.js` | WebView tích hợp |
| RPG Maker MZ | `index.html`, `js/rmmz_core.js` | WebView tích hợp |
| RPG Maker XP | `Data/Scripts.rxdata`, `Game.rgssad` | mkxp-z |
| RPG Maker VX | `Data/Scripts.rvdata`, `Game.rgss2a` | mkxp-z |
| RPG Maker VX Ace | `Data/Scripts.rvdata2`, `Game.rgss3a` | mkxp-z |
| RPG Maker 2000 / 2003 | `RPG_RT.ldb`, `RPG_RT.lmt` | EasyRPG |
| Ren’Py (PC) | `game/*.rpa`, `*.rpy`, `*.rpyc` | APK Yuri Ren’Py Plugin |
| Ren’Py Web | `renpy.js`, `renpy.wasm`, `game.zip` | WebView |
| TyranoScript | `index.html`, thư mục `tyrano/` | WebView |
| NScripter | `0.txt`, `00.txt`, `nscript.dat` | ONScripter |
| HTML5 | `index.html` | WebView (tùy game) |
**Ren’Py native:** plugin đóng gói 7.4.11, 7.8.4, 8.0.3, 8.1.3, 8.2.3, 8.3.7, 8.4.1 và 8.5.3. Không cần tải WebAssembly để chạy bản PC; engine được giải nén lần đầu. Các runtime 7.4/7.8/8.0 và khả năng tương thích game tùy bản vẫn cần kiểm thử thực tế. Không đảm bảo hỗ trợ Ren’Py 6.x hoặc 8.6.
## Việt hóa trò chơi
### Models hỗ trợ
Ứng dụng hiện có **12 lựa chọn** trong Cài đặt → Models, sử dụng tùy khả năng của từng engine và cặp ngôn ngữ.
| Model / dịch vụ | Kiểu dịch | Yêu cầu |
|---|---|---|
| **Google ML Kit (offline)** | Trên thiết bị | Tải model ngôn ngữ nguồn/đích; không API key |
| **Google Free (thử nghiệm)** | Online | Không API key; API không chính thức, có thể bị giới hạn |
| **Bing Free (thử nghiệm)** | Online | Không API key; dịch qua giao diện web Bing Translator, có thể bị từ chối hoặc giới hạn |
| **Index-Translate 2B** | Online | API công khai; không API key |
| **Index-Translate 9B** | Online | API công khai; không API key |
| **Index-Translate 35B-A3B** | Online | API công khai; không API key |
| **Zhiyi Translator 0.5B Q4_K_M** | Offline GGUF | Tải/xác minh model khoảng 322 MB; Android ARM64 9+ |
| **Lingva Buslik 0.8B Q4_0** | Offline GGUF | Tải/xác minh model khoảng 548 MB; Android ARM64 9+ |
| **AI / LLM (OpenAI-compatible)** | Online hoặc endpoint tương thích | Endpoint, tên model và API key nếu nhà cung cấp yêu cầu; hỗ trợ OpenAI, DeepSeek, Gemini… |
| **Google Cloud Translation v2** | Online | API key; dịch vụ chính thức, có thể tính phí |
| **DeepL API** | Online | API key; tùy gói dịch vụ |
| **DeepLX** | Online / máy chủ riêng | Endpoint DeepLX tương thích; key tùy máy chủ |
> **Lưu ý:** Google Free và Bing Free là dịch vụ thử nghiệm, không bảo đảm dịch liên tục hoặc không giới hạn. ML Kit, Zhiyi và Lingva không tải ngôn ngữ/trọng số một cách ngầm khi game đang vẽ chữ; cần xác nhận tải trước khi sử dụng. Model đã tải và bản dịch đã lưu được dùng lại. Không tự chuyển sang dịch vụ khác khi model chưa sẵn sàng.
- Dịch trực tiếp RPG Maker MV/MZ, XP/VX/VX Ace và Ren’Py native trên engine tương thích. Ưu tiên bản dịch đã có; khi chọn **Chỉ bản dịch**, hiển thị bản dịch thay văn bản gốc trong khung game nếu hỗ trợ.
- **Tự động dịch hết game:** Xưởng Việt hóa → Trích xuất → chọn dịch vụ/cặp ngôn ngữ → Tự động dịch hết game. Có thể trở về thư viện và chơi trong khi tác vụ nền tiếp tục. Xem số câu, %, lỗi và trạng thái ở Xưởng hoặc thông báo Android; tạm dừng/dừng bất kỳ lúc nào. Lần sau tiếp tục phần chưa dịch. Nếu thiếu nguồn, lỗi mạng hoặc hết hạn mức, hệ thống không báo hoàn thành giả. Công cụ chỉ có thể tự dịch các văn bản trích xuất được; văn bản động mới vẫn cần dịch trực tiếp.
- **Chia sẻ bản dịch:** Xưởng Việt hóa → Chia sẻ bản dịch → Xuất gói bản dịch; lưu file `.yuri-translation.zip` rồi chia sẻ bằng Android. Người nhận mở đúng game → Nhập gói bản dịch → Nhập và áp dụng. Những câu đã có trong gói chơi được mà không cần mạng/API cho các câu đó; câu chưa có giữ nguyên đến khi chủ động bật dịch trực tiếp. Gói chỉ chứa từ điển và thông tin tương thích, không chứa game, save, API key. Chỉ chia sẻ nội dung bạn có quyền phân phối.
- Ren’Py mặc định **English → Tiếng Việt**, bấm icon Yuri trong game → Việt hóa Ren’Py để đổi ngôn ngữ và model khi chơi: Index-Translate 2B/9B/35B-A3B, Google Free, Bing Free, ML Kit, Zhiyi, Lingva Buslik, AI/LLM, Google Cloud, DeepL và DeepLX. Kho ngôn ngữ ML Kit của plugin Ren’Py được kiểm tra riêng.
- **Cài đặt → Models:** chọn model mặc định cho game chưa cấu hình, quản lý model ngoại tuyến và nhiều API key riêng cho từng dịch vụ; API key được mã hóa trên máy. Model đã chọn riêng theo game được giữ giữa Xưởng Việt hóa, Trợ giúp và menu trong game.
- **TES/WFcrypt (VX Ace):** hỗ trợ đọc dữ liệu lời thoại theo ngôn ngữ tiếng Anh của định dạng TES đã hỗ trợ, giữ nguyên tệp mã hóa gốc; lớp tương thích native giúp game sử dụng WFcrypt không cần DLL Windows.
- **Dịch thử model:** trong Cài đặt → Models, chọn Dịch thử / Kiểm tra model hoặc nút Dịch thử trong từng dịch vụ (bao gồm API tùy chỉnh), nhập câu mẫu, chọn ngôn ngữ và xem bản dịch thực tế, thời gian, lỗi. Model offline cần tải trước; dịch vụ online chỉ nhận câu thử và có thể tính phí nếu dùng API trả phí. Không sửa game hoặc từ điển.
- **Tải danh sách model AI:** dùng endpoint OpenAI-compatible và API key của nhà cung cấp để lấy tên model; không phải tải trọng số model AI về điện thoại.
- **Model ML Kit ngoại tuyến:** tải từng ngôn ngữ, chọn nhiều, Anh → Việt hoặc tải tất cả trong Cài đặt → Models. Hiển thị số model sẵn sàng/tổng, thời gian, trạng thái kiểm tra/tải, lỗi và nút ngừng chờ/thử lại. Có lựa chọn Wi-Fi hoặc 4G/5G; model đã tải được dùng lại. [SDK của Google](https://developers.google.com/android/reference/com/google/mlkit/common/model/RemoteModelManager) cung cấp trạng thái tác vụ và model đã tải, không có tiến độ số byte. Google Free / Index-Translate là dịch vụ trực tuyến, không tải trọng số về máy. Google Free được dùng chung và giới hạn một yêu cầu cùng lúc; API không chính thức nên có thể bị giới hạn tùy máy/mạng. Tải toàn bộ SDK có thể tốn hơn 1,5 GB; các ngôn ngữ trong Xưởng là tập con đã hỗ trợ.
- **Model GGUF chạy offline:** Cài đặt → Models → Zhiyi Translator 0.5B Q4_K_M (322 MB) hoặc Lingva Buslik 0.8B Q4_0 (548 MB). Tải từ nguồn tác giả có tiến độ byte thực, hoặc đặt đúng file vào `Download/Yuri VNSVault/Offline Models` để xác minh SHA-256 và tái sử dụng. Không cần API key, không cần mạng khi đã có model; chỉ nạp một model mỗi lần để giảm RAM. Android ARM64 9+; chọn ngôn ngữ nguồn/đích cụ thể, mặc định Ren’Py Anh → Việt. Tốc độ thực tế tùy thiết bị và dung lượng game.
- **SDK ML Kit dành cho nhà phát triển:** [link tải chính thức và script xác minh SHA-256](docs/ML-KIT-SDK.md).
- **RTP XP/VX/VX Ace:** Engine → Tải RTP chính thức để mở nguồn của nhà phát hành theo từng phiên bản. Sau đó Nhập RTP → chọn đúng engine, thư mục giải nén chứa Graphics/Audio, ZIP hoặc bộ cài Inno Setup tương thích (.exe hoặc ZIP chứa bộ cài). Yuri chỉ đọc và giải nén tài nguyên, không chạy Windows; kiểu bộ cài khác phải giải nén trước. Hiển thị số tệp, MB và % khi biết tổng dung lượng. Có Hủy, tự dừng khi nguồn không phản hồi và giữ RTP cũ nếu lỗi; không chạy bộ cài Windows.
- **Chỉnh bản dịch khi chơi:** Ren’Py → icon Yuri → Việt hóa trò chơi → Chỉnh sửa bản dịch trực tiếp; MV/MZ → menu → Dịch / Việt hóa → Chỉnh sửa bản dịch trực tiếp. Chọn câu gần đây, sửa và lưu tự động vào từ điển cùng cặp ngôn ngữ.
- **Cheat Mod Ren’Py native:** trong màn chơi, bấm icon Yuri tròn → Cheat Mod • Trainer. Menu gọn, nhóm tiền, vật phẩm, thiện cảm, chỉ số và tiến độ; chỉ hiển thị giá trị số/boolean được nhận diện, không hiển thị code/biến hệ thống. Sửa hoặc khóa/bỏ khóa giá trị nhận diện. Tùy cấu trúc từng game, chỉ dành cho game một người chơi; nên sao lưu save.
- **Prompt dịch · AGENT.md:** nhập tay hoặc nhập file văn bản UTF-8, lưu quy tắc chung (xem [file mẫu AGENT.md](docs/AGENT.md.example)) cho AI/LLM và Index-Translate cả trong Xưởng và dịch trực tiếp. Các API MT như ML Kit, Google, DeepL không nhận prompt tùy chỉnh. Bản dịch đã lưu được giữ nguyên.
- Ren’Py ưu tiên nguồn `game/tl/english` khi có localization tiếng Anh; tự xuất các file `.rpy` giữ cấu trúc thư mục gốc vào `game/tl/vietnamese`. Từ điển hỗ trợ được lưu cạnh bản dịch của chính game.
**Lưu ý khi hiệu đính Ren’Py:** câu `# English` là văn bản tiếng Anh được dùng để dịch. `old` là khóa gốc của Ren’Py, có thể là tiếng Tây Ban Nha, tiếng Nhật hoặc ngôn ngữ khác; nó không được gửi tới công cụ dịch. Giữ nguyên `old` và ID `translate`, chỉ chỉnh bản tiếng Việt trong `new` hoặc lời thoại. Ví dụ:
```renpy
translate vietnamese strings:
    # English: "Start game"
    old "Iniciar juego"
    new "Bắt đầu trò chơi"
```
Xem [định dạng bản dịch Ren’Py](https://www.renpy.org/doc/html/translation.html).
### Vị trí file bản dịch
| Engine | Vị trí (ví dụ Anh → Việt) | Định dạng |
|---|---|---|
| RPG Maker MV/MZ | `<game>/Translations/patch-en-vi/data/` hoặc `www/data/` trong patch | File Data JSON đã dịch; từ điển cùng thư mục `Translations` |
| RPG Maker XP | `<game>/Translations/patch-en-vi/Data/` | `Map001.rxdata`, `Actors.rxdata`… |
| RPG Maker VX | `<game>/Translations/patch-en-vi/Data/` | `Map001.rvdata`, `Actors.rvdata`… |
| RPG Maker VX Ace | `<game>/Translations/patch-en-vi/Data/` | `Map001.rvdata2`, `Actors.rvdata2`… |
| Ren’Py | `<game>/game/tl/vietnamese/` | File `.rpy` theo cấu trúc game và từ điển hỗ trợ |
- XP/VX/VX Ace: Xưởng Việt hóa → **Xuất Data đã Việt hóa**. Tự xuất/cập nhật Data chuẩn theo tiến độ khi ở xưởng hoặc rời game. Không tạo JSON công khai mới; từ điển chạy nội bộ cho thoại trực tiếp, script/TES tùy biến. JSON cũ chỉ được dọn nếu Data xuất thành công và tất cả nội dung được xác nhận còn trong từ điển nội bộ. Không sửa/xóa game, Scripts, save hoặc archive gốc.
- Tên thư mục game giữ theo tên thật, không nối ID ngẫu nhiên; bản dịch nằm cạnh game trên bộ nhớ đã chọn. Catalog và tiến độ được tái sử dụng nếu hợp lệ, không trích xuất lại mọi lần vào Xưởng.
- MV/MZ tự cập nhật Data JSON theo tiến độ; không ghi đè game gốc.
- Giữ biến, tag và ký tự điều khiển; từ điển lưu theo game/cặp ngôn ngữ.
- Trích xuất, chỉnh sửa và nhập/xuất bản dịch. Không tuyên bố mọi plugin hoặc mọi kiểu chữ tùy biến đều tương thích.
## Cài đặt
1. Tải APK mới nhất từ [Releases](https://github.com/chiuaquang/Yuri-VNSVault/releases/latest).
2. Cài **Yuri VNSVault**. Nếu chơi Ren’Py PC, cài thêm **[Yuri Ren’Py Plugin cùng phiên bản mới nhất](https://github.com/chiuaquang/Yuri-VNSVault/releases/latest)** (cài đè bản cũ, cùng chữ ký).
3. Mở ứng dụng, cấp quyền lưu trữ, thêm thư mục game hoặc giải nén ZIP/7z/RAR hoặc nhập APK game MV/MZ/Ren’Py tương thích. APK được trích xuất dữ liệu game, không cài đặt APK gốc. Thư mục giải nén giữ tên file bỏ phần mở rộng; nếu trùng, thêm (2), (3)… để không ghi đè.
4. Thư mục mặc định: `/storage/emulated/0/Download/Yuri VNSVault`. Liên kết nhanh giữ nguyên đường dẫn gốc. Tự tạo `.nomedia` và `.nosearch` để hạn chế ảnh game xuất hiện trong ứng dụng thư viện ảnh.
5. **Quét thư mục Games của ứng dụng** tìm game đã giải nén trong thư mục mặc định và vị trí riêng cũ của ứng dụng; quét chung tìm thêm Games trên bộ nhớ trong/thẻ SD. Không sao chép, không giải nén lại, bỏ qua kho bản dịch và đường dẫn trùng.
**Yêu cầu:** Android 8.0 trở lên, thiết bị ARM64; dung lượng lưu trữ đủ cho game và runtime. Tương thích phụ thuộc phiên bản engine, script, plugin và thiết bị. App không chứa game thương mại hoặc cung cấp tải game.
## Hỗ trợ người dùng
Vào **Cài đặt → Thông tin cập nhật** để đọc lịch sử các phiên bản hoặc **Cài đặt → Hướng dẫn sử dụng** để đọc hướng dẫn đầy đủ ngay trong ứng dụng: cài đặt, nhập file/thư mục, quét game, từng engine, Xưởng Việt hóa, dịch khi chơi, Models/API key, lưu và chỉnh bản dịch, save/Trainer và xử lý lỗi thường gặp.
- **Gmail:** [chiuaquang@gmail.com](mailto:chiuaquang@gmail.com)
- **YouTube:** [@kiyu-uq8xt](https://youtube.com/@kiyu-uq8xt?si=4qZOlAoR0ToFHGeh)
- **GitHub:** [chiuaquang/Yuri-VNSVault](https://github.com/chiuaquang/Yuri-VNSVault)
- **Báo lỗi:** [GitHub Issues](https://github.com/chiuaquang/Yuri-VNSVault/issues). Trong ứng dụng, chọn Cài đặt → Báo lỗi → Sao chép mẫu báo lỗi, điền thông tin phiên bản, engine, bước tái hiện và lỗi thực tế. Ảnh/log có thể giúp kiểm tra; không đăng API key, save, file game hoặc dữ liệu riêng tư.
## Phát triển &amp; tài liệu
- [Hướng dẫn build và chuẩn bị runtime](BUILD.md)
- [Lịch sử phiên bản](Ver.md)
- [Kết quả kiểm thử và giới hạn](TEST-RESULTS.txt)
- [Giấy phép và thông báo bên thứ ba](THIRD_PARTY_NOTICES.md)
## Nguồn mở &amp; lời cảm ơn
Yuri VNSVault được phát hành theo [GPL-3.0](LICENSE). Các thành phần tích hợp giữ giấy phép của từng dự án.
| Dự án | Vai trò |
|---|---|
| [Tsumigeya](https://github.com/Yometenma/Tsumigeya) · GPL-3.0 | Tham khảo thư viện, quản lý engine và công cụ hỗ trợ |
| [TrRPG](https://github.com/chiuaquang/TrRPG) · MIT | Tham khảo dịch trực tiếp RPG Maker MV/MZ |
| [RenPlay](https://github.com/Reset171/RenPlay) · GPL-3.0 | Host Android cho Ren’Py native |
| [MINE-SE](https://github.com/New-Traduction-Club/MINE-SE) · MIT (wrapper) | Thành phần runtime Ren’Py legacy |
| [Ren’Py](https://www.renpy.org/) · [Runtime licenses](https://www.renpy.org/doc/html/license.html) | Engine Visual Novel và các thư viện đi kèm |
| [mkxp-z Android Reworked](https://github.com/BookerRues9/mkxp-z-android-reworked) | Runtime RPG Maker XP/VX/VX Ace |
| [EasyRPG Player](https://easyrpg.org/) | Runtime RPG Maker 2000/2003 |
| [ONScripter Android](https://github.com/matthewn4444/onscripter-engine-android) | Runtime NScripter |
Chi tiết phiên bản, tác giả và giấy phép: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Giao diện Cài đặt và cách trình bày tài liệu tham khảo [Tyranor-Next](https://github.com/SIRENA-Core/Tyranor-Next).
<p align="center">Yuri VNSVault · <a href="https://github.com/chiuaquang">chiuaquang</a></p>
