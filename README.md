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
  <a href="#models-hỗ-trợ">Models</a> ·
  <a href="Ver.md">Lịch sử phiên bản</a> ·
  <a href="#cài-đặt">Cài đặt</a>
</p>

---

## Giới thiệu

**Yuri VNSVault** là trình chơi Visual Novel và RPG Maker mã nguồn mở dành cho Android, tích hợp quản lý thư viện, nhiều engine và công cụ Việt hóa trò chơi ngay trên điện thoại.

### Tính năng

- **Thư viện:** nhập thư mục, ZIP/7z/RAR và game tương thích; tìm kiếm, phân loại, ảnh bìa và lịch sử chơi.
- **Đa engine:** chơi RPG Maker, Ren’Py, TyranoScript và NScripter trong cùng ứng dụng.
- **Xưởng Việt hóa:** trích xuất văn bản, dịch tự động, hiệu đính, lưu tiến độ và nhập/xuất bản dịch theo engine.
- **Dịch trực tiếp:** sử dụng bản dịch đã lưu hoặc dịch thêm trong khi chơi, hỗ trợ nhiều model online và offline.
- **Trợ giúp trò chơi:** phím cảm ứng, tùy chỉnh chữ, Trainer/Cheat Mod và quản lý save trên engine tương thích.
- **Giao diện:** sáng/tối, tùy chỉnh thư viện và thông tin cập nhật ngay trong ứng dụng.

## Giao diện

<p align="center">
  <img src="docs/features/v0.2.10/01-library.png" width="29%" alt="Thư viện"/>
  <img src="docs/features/v0.2.10/02-batch-import.png" width="29%" alt="Nhập trò chơi"/>
  <img src="docs/features/v0.2.10/03-engines.png" width="29%" alt="Quản lý engine"/>
</p>

<p align="center">
  <img src="docs/features/v0.2.10/04-work-detail.png" width="29%" alt="Chi tiết tác phẩm"/>
  <img src="docs/features/v0.2.10/05-translation.png" width="29%" alt="Xưởng Việt hóa"/>
  <img src="docs/features/v0.2.10/06-library-dark.png" width="29%" alt="Chế độ tối"/>
</p>

<p align="center"><em>Thư viện · Khởi chạy · Việt hóa · Quản lý engine</em></p>

<sub>Ảnh minh họa giao diện ứng dụng. Xem <a href="docs/features/SOURCES.md">nguồn ảnh demo</a>.</sub>

## Engine hỗ trợ

| Engine | Môi trường chạy |
| :--- | :--- |
| RPG Maker MV / MZ | WebView tích hợp |
| RPG Maker XP / VX / VX Ace | mkxp-z |
| RPG Maker 2000 / 2003 | EasyRPG |
| Ren’Py (PC) | Yuri Ren’Py Plugin · ARM64 |
| Ren’Py Web / HTML5 | WebView |
| TyranoScript | WebView |
| NScripter | ONScripter |

**Ren’Py native:** hỗ trợ các runtime 7.4.11, 7.8.4, 8.0.3, 8.1.3, 8.2.3, 8.3.7, 8.4.1 và 8.5.3.

> Mức độ tương thích phụ thuộc từng game, script, plugin và thiết bị.

## Models hỗ trợ

Yuri VNSVault tích hợp **12 lựa chọn dịch**. Chọn model tại **Cài đặt → Models**, Xưởng Việt hóa hoặc menu trợ giúp trong game.

### Offline · Dịch trên thiết bị

| Model | Yêu cầu |
| :--- | :--- |
| Google ML Kit | Tải gói ngôn ngữ |
| Zhiyi Translator 0.5B Q4_K_M | GGUF · khoảng 322 MB |
| Lingva Buslik 0.8B Q4_0 | GGUF · khoảng 548 MB |

### Online · Không cần API key

| Model / dịch vụ | Phương thức |
| :--- | :--- |
| Index-Translate 2B | API công khai |
| Index-Translate 9B | API công khai |
| Index-Translate 35B-A3B | API công khai |
| Google Free | Thử nghiệm |
| Bing Free | Thử nghiệm · Bing Translator |

### Online · API tùy chỉnh

| Model / dịch vụ | Cấu hình |
| :--- | :--- |
| AI / LLM | OpenAI-compatible: OpenAI, DeepSeek, Gemini và endpoint tương thích |
| Google Cloud Translation v2 | API key |
| DeepL API | API key |
| DeepLX | Endpoint tương thích; key tùy máy chủ |

> Model offline cần tải trước khi dịch. Google Free và Bing Free là dịch vụ không chính thức, có thể bị giới hạn. API thương mại có thể tính phí. Các API key được lưu mã hóa trên thiết bị.

## Cài đặt

<p align="center">
  <a href="https://github.com/chiuaquang/Yuri-VNSVault/releases/latest"><img src="https://img.shields.io/badge/Tải%20Yuri%20VNSVault-Android%20ARM64-608AC2?style=for-the-badge&logo=android&logoColor=white" alt="Tải Yuri VNSVault"/></a>
</p>

- **Android:** 8.0 trở lên, kiến trúc ARM64.
- Cài APK chính; cài thêm Yuri Ren’Py Plugin nếu chơi Ren’Py PC.
- Game không đi kèm ứng dụng. Nhập game có sẵn trên thiết bị.

## Tài liệu

- [Lịch sử phiên bản · Ver.md](Ver.md)
- [Hướng dẫn build · BUILD.md](BUILD.md)
- [Báo lỗi · GitHub Issues](https://github.com/chiuaquang/Yuri-VNSVault/issues)

## Nguồn mở

Yuri VNSVault phát hành theo giấy phép **[GPL-3.0](LICENSE)**.

Xin cảm ơn các dự án [Tsumigeya](https://github.com/Yometenma/Tsumigeya), [TrRPG](https://github.com/chiuaquang/TrRPG), [Tyranor-Next](https://github.com/SIRENA-Core/Tyranor-Next), [mkxp-z Android Reworked](https://github.com/BookerRues9/mkxp-z-android-reworked), [RenPlay](https://github.com/Reset171/RenPlay), [MINE-SE](https://github.com/New-Traduction-Club/MINE-SE), [Ren’Py](https://www.renpy.org/), [EasyRPG](https://easyrpg.org/) và [ONScripter Android](https://github.com/matthewn4444/onscripter-engine-android).

Xem [thông báo giấy phép các thành phần bên thứ ba](THIRD_PARTY_NOTICES.md).

<p align="center">
  <a href="https://github.com/chiuaquang">chiuaquang</a> ·
  <a href="mailto:chiuaquang@gmail.com">Gmail</a> ·
  <a href="https://youtube.com/@kiyu-uq8xt?si=4qZOlAoR0ToFHGeh">YouTube</a>
</p>
