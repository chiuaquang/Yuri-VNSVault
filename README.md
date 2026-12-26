# Yuri VNSVault

<img src="src/main/res/drawable-nodpi/yuri_brand.png" width="100" alt="Yuri VNSVault">

**Ứng dụng chơi và Việt hóa game Visual Novel, RPG Maker trên Android.**

Yuri VNSVault giúp quản lý thư viện trò chơi, khởi chạy game từ nhiều engine và dịch nội dung sang tiếng Việt ngay trong ứng dụng.

## 🎮 Tính năng nổi bật

### Thư viện trò chơi
Ảnh bìa 4:3, lưới/danh sách, danh mục, tìm kiếm theo tên, tác giả, mã RJ, tag và đường dẫn; chế độ ẩn ảnh riêng tư.

<img src="docs/features/01-library.png" width="330" alt="Thư viện game Yuri VNSVault"/>

<table>
<tr>
<td width="50%" valign="top"><b>Nhập hàng loạt</b><br/>Nhận diện engine tự động từ thư mục game lồng nhau, liên kết trực tiếp, chọn game cần thêm, chỉnh tên và kiểm tra đường dẫn. Hỗ trợ thư mục, ZIP và 7z. Game sao chép/giải nén nằm trong `/storage/emulated/0/Download/Yuri VNSVault`; liên kết nhanh không sao chép. Ảnh bìa lấy từ tài nguyên game nếu nhận diện được.<br/><img src="docs/features/02-batch-import.png" width="330" alt="Nhập hàng loạt"/></td>
<td width="50%" valign="top"><b>Quản lý engine</b><br/>Trạng thái cài đặt, số game sử dụng và khả năng Việt hóa/trainer của mỗi runtime.<br/><img src="docs/features/03-engines.png" width="330" alt="Quản lý engine"/></td>
</tr>
<tr>
<td width="50%" valign="top"><b>Chi tiết tác phẩm</b><br/>Ảnh bìa, thông tin, ảnh xem trước, phân loại, nút khởi chạy, quản lý save và cấu hình.<br/><img src="docs/features/04-work-detail.png" width="330" alt="Chi tiết tác phẩm"/></td>
<td width="50%" valign="top"><b>Xưởng Việt hóa</b><br/>Trích xuất, chọn dịch vụ và cặp ngôn ngữ, dịch/hiệu đính, áp dụng bản dịch, xuất từ điển và chỉnh hiển thị.<br/><img src="docs/features/05-translation.png" width="330" alt="Xưởng Việt hóa"/></td>
</tr>
</table>

*Ảnh giao diện Android native được dựng bằng kiểm thử với dữ liệu mẫu; ảnh xưởng Việt hóa dùng khung dài để xem đầy đủ các bước.*

Dịch trực tiếp hội thoại, lựa chọn và chữ cuộn trong **RPG Maker MV/MZ**, và dịch trực tiếp Ren’Py native với Google ML Kit (lần đầu tải model; sau đó chạy ngoại tuyến). Lưu kết quả để tái sử dụng. Hỗ trợ điều khiển cảm ứng, giao diện sáng/tối, trainer và sao lưu save trên các engine tương thích.

## 🕹️ Engine hỗ trợ

- RPG Maker MV / MZ
- RPG Maker XP / VX / VX Ace
- RPG Maker 2000 / 2003 (EasyRPG)
- Ren'Py native ARM64 (plugin riêng: 7.4.11, 7.8.4, 8.0.3, 8.1.3, 8.2.3, 8.3.7, 8.4.1, 8.5.3)
- TyranoScript
- NScripter

Khả năng tương thích và tính năng hỗ trợ khác nhau tùy engine, phiên bản và plugin của từng game.

**Chơi Ren’Py PC:** cài APK Yuri VNSVault và APK Yuri Ren’Py Plugin từ Releases, cấp quyền đọc thư mục game. Plugin chứa engine native; không tải WebAssembly, không nén lại game khi mở. Lần đầu giải nén engine đã đóng gói vào bộ nhớ riêng. Ren’Py 6.x và 8.6 chưa có engine đóng gói; những phiên bản 7 khác có thể chọn runtime gần nhất để thử, không đảm bảo tương thích. Các runtime native mới cần kiểm thử trên thiết bị thật.

## 🌐 Công cụ dịch

- **Google ML Kit**: dịch ngoại tuyến sau khi tải model.
- **Index-Translate**: 2B, 9B và 35B-A3B.
- Google Translate Free (thử nghiệm), Google Cloud Translation, DeepL và DeepLX.
- Các API AI tương thích OpenAI như OpenAI, DeepSeek và Gemini.

## 📱 Nền tảng

Android 8.0 trở lên, kiến trúc ARM64 (arm64-v8a).

---

Dự án mã nguồn mở theo giấy phép [GPL-3.0](LICENSE), tham khảo [Tsumigeya](https://github.com/Yometenma/Tsumigeya) và [TrRPG](https://github.com/chiuaquang/TrRPG).

[Tải APK trên Releases](https://github.com/chiuaquang/Yuri-VNSVault/releases/latest) · [Xem lịch sử phiên bản](Ver.md) · [Tài liệu build](BUILD.md) · [Thông tin giấy phép và nguồn mở](THIRD_PARTY_NOTICES.md)
