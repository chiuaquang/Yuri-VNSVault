<p align="center">
  <img src="docs/features/v0.2.10/banner.png" width="100%" alt="Yuri VNSVault — Một thư viện, nhiều thế giới">
</p>

<p align="center">
  <b>Trình chơi Visual Novel &amp; RPG Maker đa engine trên Android</b><br>
  Thư viện trò chơi · Khởi chạy · Việt hóa trực tiếp
</p>

<p align="center">
  <a href="https://github.com/chiuaquang/Yuri-VNSVault/releases/latest"><img src="docs/badges/release.svg" alt="Bản phát hành mới nhất"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-89cebd?style=flat-square&amp;logo=android&amp;logoColor=white&amp;labelColor=25324a" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/ARM64-v8a-b7aed6?style=flat-square&amp;labelColor=25324a" alt="ARM64">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-91bee9?style=flat-square&amp;labelColor=25324a" alt="GPL-3.0"></a>
  <a href="https://github.com/chiuaquang/Yuri-VNSVault/stargazers"><img src="docs/badges/stars.svg" alt="Stars"></a>
  <br>
  <a href="https://github.com/chiuaquang/Yuri-VNSVault/releases"><img src="docs/badges/downloads.svg" alt="Lượt tải"></a>
  <a href="https://youtube.com/@kiyu-uq8xt?si=4qZOlAoR0ToFHGeh"><img src="https://img.shields.io/badge/YouTube-kiyu--uq8xt-f29ca3?style=flat-square&amp;logo=youtube&amp;logoColor=white&amp;labelColor=25324a" alt="YouTube"></a>
  <a href="https://github.com/chiuaquang/Yuri-VNSVault/issues"><img src="https://img.shields.io/badge/GitHub-Báo%20lỗi-b7aed6?style=flat-square&amp;logo=github&amp;labelColor=25324a" alt="Báo lỗi"></a>
</p>

<p align="center">
  <b><a href="https://github.com/chiuaquang/Yuri-VNSVault/releases/latest">Tải ứng dụng</a></b> ✦
  <a href="#features">Tính năng</a> ✦
  <a href="#engines">Engine hỗ trợ</a> ✦
  <a href="#models">Models</a> ✦
  <a href="Ver.md">Lịch sử phiên bản</a>
</p>

---

<img src="src/main/res/drawable-nodpi/yuri_brand.png" align="right" width="132" alt="Yuri VNSVault">

**Yuri VNSVault** là ứng dụng chơi và quản lý Visual Novel, RPG Maker trên Android. Tập hợp những trò chơi bạn yêu thích vào một thư viện, tự nhận diện engine và khởi chạy trên điện thoại. Công cụ Việt hóa tích hợp giúp đọc bản dịch đã lưu hoặc dịch ngay khi chơi, với nhiều model trực tuyến và ngoại tuyến.

> [!NOTE]
> Yuri VNSVault không bán, phân phối hoặc tải game thay người dùng. Khả năng chạy từng game phụ thuộc engine, script, plugin và thiết bị.

<br clear="right">

<p align="center">
  <img src="docs/features/v0.2.10/01-library.png" width="34%" alt="Thư viện ở chế độ sáng">
  <img src="docs/features/v0.2.10/06-library-dark.png" width="34%" alt="Thư viện ở chế độ tối">
</p>

<p align="center"><sub>Giao diện thư viện Android · Sáng và tối · <a href="docs/features/SOURCES.md">Nguồn ảnh minh họa</a></sub></p>

<a id="features"></a>

## ✦ Tính năng

<table>
  <tr>
    <td width="50%" valign="top">
      <p align="center"><img src="docs/features/v0.2.10/02-batch-import.png" width="220" alt="Nhập và quét thư mục game"></p>
      <b>📚 Thư viện của riêng bạn</b><br>
      <sub>Ảnh bìa, lưới/danh sách, phân loại, yêu thích, lịch sử chơi. Nhập nhiều game, quét thư mục và liên kết nhanh mà không cần sao chép lại.</sub>
    </td>
    <td width="50%" valign="top">
      <p align="center"><img src="docs/features/v0.2.10/03-engines.png" width="220" alt="Quản lý engine trò chơi"></p>
      <b>⚙️ Nhiều engine, một ứng dụng</b><br>
      <sub>Nhận diện định dạng game và quản lý môi trường chạy RPG Maker, Ren’Py, TyranoScript, EasyRPG, NScripter và WOLF RPG Editor.</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <p align="center"><img src="docs/features/v0.2.10/04-work-detail.png" width="220" alt="Trang chi tiết tác phẩm"></p>
      <b>🎮 Trợ giúp trong khi chơi</b><br>
      <sub>Tùy chỉnh phím cảm ứng, hình ảnh, chữ, dịch trực tiếp, Trainer/Cheat Mod và save trên engine tương thích.</sub>
    </td>
    <td width="50%" valign="top">
      <p align="center"><img src="docs/features/v0.2.10/05-translation.png" width="150" alt="Xưởng Việt hóa"></p>
      <b>🈳 Xưởng Việt hóa &amp; nhiều Models</b><br>
      <sub>Trích xuất và dịch tự động, hiệu đính, dịch khi chơi, giữ tiến độ, nhập/xuất bản dịch. Hỗ trợ model offline lẫn dịch vụ online, bảo toàn mã điều khiển của game.</sub>
    </td>
  </tr>
</table>

- **Trích xuất Ren’Py:** đọc hội thoại từ script gốc .rpy/.rpyc và archive .rpa; ưu tiên đúng thư mục tl khi chọn ngôn ngữ nguồn, tự nhận diện lấy script gốc.
- **Bản dịch theo định dạng engine:** Data JSON cho RPG Maker MV/MZ, Data `.rxdata` / `.rvdata` / `.rvdata2` cho XP/VX/VX Ace và từng tệp `.rpy` theo script gốc cho Ren’Py.
- **Giao diện riêng tư:** chế độ sáng/tối và tùy chọn ẩn ảnh thư viện.
- **Quản lý dữ liệu:** giữ bản dịch, tiến độ và cài đặt riêng theo từng game; hỗ trợ chia sẻ gói Việt hóa cho game tương thích.

<a id="install"></a>

## ✦ Tải và cài đặt

> [!IMPORTANT]
> Yêu cầu **Android 8.0 (API 26) trở lên** và thiết bị **ARM64**. Model GGUF ngoại tuyến yêu cầu Android 9 trở lên.

1. Tải **[Yuri VNSVault APK](https://github.com/chiuaquang/Yuri-VNSVault/releases/latest)**. Nếu chơi Ren’Py PC, cài thêm APK **Yuri Ren’Py Plugin** cùng phiên bản.
2. Mở ứng dụng, cấp quyền bộ nhớ và thêm game đã giải nén hoặc nhập gói nén tương thích.
3. Chọn game, khởi chạy; mở Xưởng Việt hóa nếu cần dịch.

<a id="engines"></a>

## ✦ Engine hỗ trợ

| Engine | Tệp nhận diện | Runtime |
| :--- | :--- | :--- |
| RPG Maker MV | `index.html`, `js/rpg_core.js` | WebView |
| RPG Maker MZ | `index.html`, `js/rmmz_core.js` | WebView |
| RPG Maker XP | `Data/Scripts.rxdata`, `Game.rgssad` | mkxp-z |
| RPG Maker VX | `Data/Scripts.rvdata`, `Game.rgss2a` | mkxp-z |
| RPG Maker VX Ace | `Data/Scripts.rvdata2`, `Game.rgss3a` | mkxp-z |
| RPG Maker 2000 / 2003 | `RPG_RT.ldb`, `RPG_RT.lmt` | EasyRPG native ARM64 tích hợp |
| Ren’Py PC | `.rpa`, `.rpy`, `.rpyc` | Plugin native ARM64 |
| Ren’Py Web / HTML5 | `renpy.js`, `index.html` | WebView |
| TyranoScript | `index.html`, `tyrano/` | WebView |
| NScripter | `nscript.dat`, `0.txt`, `00.txt` | ONScripter |
| WOLF RPG Editor (Beta) | `Data/BasicData/Game.dat`, `Data/MapData/*.mps` hoặc `Data.wolf` | Native ARM64 tích hợp · Android 11+ |

WOLF đang ở giai đoạn Beta, chưa kiểm thử hết mọi game; có giới hạn tương thích theo phiên bản game, dùng save WCS riêng của runtime; không thay đổi save PC `.sav`. Xưởng Việt hóa/Trainer cho WOLF chưa được hỗ trợ.

<details>
<summary><b>Phiên bản Ren’Py native</b></summary>
<br>

7.3.5 · 7.4.11 · 7.5.3 · 7.6.3 · 7.7.1 · 7.7.3 · 7.8.4 · 7.8.7 · 8.0.3 · 8.1.3 · 8.2.3 · 8.3.3 · 8.3.4 · 8.3.7 · 8.4.1 · 8.5.0 · 8.5.3.

Trong Chi tiết tác phẩm hoặc Cài đặt → **Plugin Renpy**, người dùng có thể xem phiên bản được nhận diện và chọn runtime từng game. Mặc định ưu tiên phiên bản engine đi kèm game, không ép theo script_version.txt.

Các runtime ARM64 có phiên bản riêng; khả năng chạy phụ thuộc từng game. Năm bản bổ sung 7.5.3 / 7.7.1 / 8.3.3 / 8.3.4 / 8.5.0 được đóng gói từ SDK và RAPT chính thức, đang ở mức thử nghiệm tương thích. Ren’Py 7.3.5 dùng runtime ARM64 gốc (SDL tách thư viện), đang thử nghiệm. Ren’Py 7.1.3 chưa có runtime ARM64 chính thức; không gắn nhãn giả hay tự ép engine khác.

</details>

<a id="models"></a>

## ✦ Models dịch thuật

Có **12 lựa chọn** trong **Cài đặt → Models**, Xưởng Việt hóa và dịch trực tiếp khi chơi trên engine tương thích.

### Offline

| Model | Yêu cầu |
| :--- | :--- |
| **Google ML Kit** | Tải gói ngôn ngữ · không API key |
| **Zhiyi Translator 0.5B Q4_K_M** | GGUF · khoảng 322 MB |
| **Lingva Buslik 0.8B Q4_0** | GGUF · khoảng 548 MB |

### Online · Không cần API key

| Model / dịch vụ | Phương thức |
| :--- | :--- |
| **Index-Translate 2B** | API công khai |
| **Index-Translate 9B** | API công khai |
| **Index-Translate 35B-A3B** | API công khai |
| **Google Free** | Thử nghiệm |
| **Bing Free** | Thử nghiệm · Bing Translator |

### Online · API tùy chỉnh

| Dịch vụ | Yêu cầu |
| :--- | :--- |
| **AI / LLM** | OpenAI-compatible · OpenAI, DeepSeek, Gemini, endpoint khác |
| **Google Cloud Translation** | API key |
| **DeepL API** | API key |
| **DeepLX** | Endpoint tương thích, key tùy máy chủ |

> [!TIP]
> Dùng Google ML Kit hoặc model GGUF đã tải để dịch tại thiết bị. Dịch vụ Google Free/Bing Free có thể bị giới hạn; API trả phí có thể phát sinh phí. Các khóa API được lưu mã hóa trên thiết bị.

## ✦ Tài liệu &amp; liên hệ

- 📖 [Lịch sử phiên bản (Ver.md)](Ver.md)
- 🛠️ [Hướng dẫn build (BUILD.md)](BUILD.md)
- 🐞 [Báo lỗi và góp ý](https://github.com/chiuaquang/Yuri-VNSVault/issues)
- 📧 [chiuaquang@gmail.com](mailto:chiuaquang@gmail.com)

## ✦ Giấy phép &amp; lời cảm ơn

Yuri VNSVault phát hành theo [GPL-3.0](LICENSE). Mỗi runtime và thành phần bên thứ ba giữ giấy phép riêng; xem [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Cảm ơn [Tsumigeya](https://github.com/Yometenma/Tsumigeya), [TrRPG](https://github.com/chiuaquang/TrRPG), [Tyranor-Next](https://github.com/SIRENA-Core/Tyranor-Next), [Tyranor-Next-WOLF](https://github.com/SIRENA-Core/Tyranor-Next-WOLF), [wolf-core](https://github.com/SIRENA-Core/wolf-core), [JoiPad](https://github.com/joiplay/joipad) (MIT), [mkxp-z Android Reworked](https://github.com/BookerRues9/mkxp-z-android-reworked), [RenPlay](https://github.com/Reset171/RenPlay), [MINE-SE](https://github.com/New-Traduction-Club/MINE-SE), [Ren’Py](https://www.renpy.org/), [EasyRPG](https://easyrpg.org/) và [ONScripter Android](https://github.com/matthewn4444/onscripter-engine-android).

---

<p align="center">
  <img src="src/main/res/drawable-nodpi/yuri_brand.png" width="90" alt="Yuri">
  <br>
  <sub>Một thư viện, nhiều thế giới. Nếu thấy Yuri hữu ích, hãy tặng dự án một ⭐ nhé!</sub>
</p>
