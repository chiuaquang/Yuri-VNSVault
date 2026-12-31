## Yuri VNSVault v0.2.70

### Thay đổi chính
- **WOLF RPG Editor (Beta):** tích hợp ngay trong Yuri, nhận diện Data / Data.wolf; hỗ trợ điều khiển ảo, tối ưu cache ảnh và dựng hình, sửa các lệnh sự kiện, chuyển màn, kẹt nút xét giấy tờ và màn hình đen sau lưu game. Hỗ trợ save WCS riêng của Yuri; chưa hỗ trợ Việt hóa/Trainer WOLF hoặc nhập trực tiếp save .sav Windows.
- **RPG Maker MV/MZ:** sửa tương thích plugin lưu game chung/Node.js giới hạn, lỗi `require is not defined` và `path.join`; giữ nguyên các kiểm tra gốc của game. Bắt văn bản động DTextPicture và các nhãn bitmap nguyên chuỗi, bảo vệ số động, biến, xuống dòng và mã điều khiển. Ảnh chứa chữ sẵn không phải văn bản.
- **Quản lý game:** phân biệt Xóa khỏi thư viện (giữ file) và Xóa game (xóa dữ liệu thật sau cảnh báo) trong menu nhấn giữ. Có tùy chọn xuất save trước khi xóa. Xuất save ZIP dùng tên game, không thêm ngày giờ.
- **Kiểm thử:** CI đạt toàn bộ các bước, gồm 20 kiểm thử giao diện; 75 kiểm thử lõi/autorun WOLF và các luồng thử nghiệm dữ liệu game thực đã đạt. WOLF vẫn là Beta; chưa xác minh toàn bộ game/cốt truyện hay mọi thiết bị Android.

Cảm ơn **Huc_Zenith (Discord)** đã báo lỗi và **Yae Doro (Telegram)** đã đề xuất tính năng xuất save game.

### Tải xuống
- Yuri VNSVault ARM64: APK chính; cài đè phiên bản cũ, không cần xóa dữ liệu.
- Yuri Ren’Py Plugin ARM64: plugin đi kèm dành cho người chơi Ren’Py.

**SHA-256**
- Yuri-VNSVault-v0.2.70-arm64.apk: `3da8d0cef51916bfbedba5e4c0e8a57e748ee7e5483037e68e03f1e31569d274`
- Yuri-RenPy-Plugin-v0.2.70-arm64.apk: `6eff5a6b8aacc60ab1fa2d9a6f8f456d9d72f3eb87e998acbf62469bb59aa788`

Mã nguồn: [release/v0.2.70](https://github.com/chiuaquang/Yuri-VNSVault/tree/release/v0.2.70). Chi tiết hơn trong [Ver.md](https://github.com/chiuaquang/Yuri-VNSVault/blob/release/v0.2.70/Ver.md).
