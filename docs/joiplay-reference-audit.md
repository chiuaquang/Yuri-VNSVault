# Rà soát tương thích JoiPlay cho Yuri VNSVault

Mốc rà soát: v0.2.68, các thay đổi thử nghiệm tiếp theo thuộc v0.2.69. Cảm ơn người dùng đã cung cấp bộ tham chiếu.

## Phạm vi
Archive recovered_sources.zip có 7.383 mục, gồm JoiPlay 1.22.001, RPG Maker Plugin 1.23.00, NScripter Plugin 1.00.10 và Ruffle 1.01.20. Đây là kết quả phục hồi tĩnh Java, điểm nối JNI, cấu hình, tài nguyên và script web; không phải mã nguồn đầy đủ của các thư viện native đã strip. Không chứa Ren’Py/EasyRPG runtime gốc; phần Ren’Py chỉ có công cụ hỗ trợ đọc script. Ruffle không nằm trong danh sách engine hiện hỗ trợ của Yuri.

Yuri chỉ đối chiếu hành vi. Mã dịch ngược chưa có giấy phép rõ ràng không được chép vào app; các lớp tương thích mới dùng triển khai độc lập và kiểm thử. Mã upstream chỉ sử dụng khi xác minh được giấy phép và tuân thủ thông báo nguồn.

## Các điểm tương thích đã xử lý hoặc kiểm tra ở v0.2.69

| Phần | Điều chỉnh |
|---|---|
| MV/MZ | Cài hook sau các plugin động, trước Scene_Boot; giữ mã hiển thị và tham số động. Quét đúng thư mục JSON bản địa hóa, đọc BOM, chọn nguồn đúng bộ dữ liệu, giữ nguyên các khóa script. |
| MV | Đối chiếu lớp fs/path/process của môi trường desktop với các lệnh thật của plugin xác định; đã triển khai API tối thiểu cho dạng plugin enc_lv2d đã xác minh trong phạm vi game, không giả lập quyền hệ thống hoặc bỏ qua kiểm tra của game. |
| WebView | Giữ phím vật lý/ảo riêng và nhả phím khi mất focus; giữ ánh xạ gốc. |
| ONS/NScripter | Cân bằng chuỗi chạm và phím khi hủy, mất focus hoặc tạm dừng. Giữ đúng ID ngón tay và tránh bỏ lỡ tác vụ GL đã vào hàng đợi. |
| Lưu game | Xuất bản sao các tệp native riêng từng game, giữ nguyên dữ liệu gốc và định dạng khôi phục. |

Các kết quả host/JVM và WebView mô phỏng không chứng minh FPS, thời lượng pin hoặc gameplay đầy đủ trên Samsung Galaxy A17.

## Đề xuất các bước tiếp theo

1. **Điều khiển vật lý trên Web và ONS.** Đối chiếu xử lý generic motion/axis và pointer của JoiPlay. Yuri đã có D-pad, các nút ảo và lớp theo dõi phím; đã bổ sung giữ/nhả trạng thái theo nguồn; tiếp theo là joystick/hat axis với deadzone, hysteresis và giải phóng đúng nguồn phím khi chuyển focus. Kiểm thử trên A17 với gamepad thật.
2. **Hiệu năng MV/MZ.** JoiPlay có các lựa chọn downscale texture, cập nhật sprite/tilemap, WebGL và skip hiệu ứng. Không áp dụng hàng loạt hoặc hạ chất lượng mặc định. Xây dựng tùy chọn giảm bộ nhớ riêng theo game, đo khung hình và mức sử dụng RAM so với bản gốc trước khi đổi mặc định.
3. **RGSS XP/VX/VX Ace.** JoiPlay chọn các nhóm runtime mkxp khác nhau và có các cấu hình cache/frameskip. Yuri đang có mkxp-z, tùy chọn đường dẫn, đồ họa và chế độ tương thích. Kiểm thử A/B trên các game XP/VX/Ace mà người dùng báo; đo cold start, RSS, p95 frame time, resume và crash. Muốn dùng runtime Ruby khác cần bản build upstream hợp lệ và nguồn native thực, không chỉ đổi tên thư viện.
4. **Ren’Py, EasyRPG, Tyrano.** Giữ runtime và lưu game hiện có; dùng upstream chính thức cho những phần không có trong archive. Ưu tiên bài kiểm thử lưu/thoát/mở lại trên thiết bị, không suy diễn rằng archive này có thể giải quyết mọi game.
5. **NW.js.** Mở rộng tương thích theo các API được game thực sự gọi, từng tập chức năng có kiểm thử. Không đưa toàn bộ Node hoặc cầu nối filesystem không giới hạn vào WebView.

## Điều kiện xác nhận
- Build APK và plugin cùng phiên bản, ký đúng khóa đã dùng.
- Test nội dung dữ liệu, xuất save và hồi quy giao diện.
- Chạy game thực trên A17 (khởi động, vào bản đồ, mở menu, lưu/khôi phục, bật dịch, thoát/vào lại) trước khi công bố ngang hiệu năng hoặc độ tương thích JoiPlay.
