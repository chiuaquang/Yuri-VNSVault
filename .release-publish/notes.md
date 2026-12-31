## Nội dung cập nhật
- **Xuất bản dịch:** thêm nút xuất file đã dịch và đóng gói ZIP nằm ngay trên nút xuất file rời. MV/MZ xuất JSON; các engine hỗ trợ Việt hóa khác xuất đúng định dạng gốc (.rpy, .ks, Data RGSS, LCF, script). Giữ đúng cấu trúc thư mục, không đóng gói toàn bộ game.
- Tất cả thao tác xuất ZIP, JSON từ điển, JSON cạnh game, data và gói bản dịch có thông báo tiến độ nền; báo rõ số mục xác minh trong file và mục chỉ sử dụng từ điển khi chơi.
- Tối ưu Xưởng Việt hóa: chuyển trang và lọc câu chưa dịch không quét lại toàn bộ từ điển.
- Sửa câu dịch còn thiếu, lỗi mã thay thế/placeholder và hiển thị phần trăm khi chưa hoàn tất. Giữ nguyên mã game, tránh dịch code; cho phép sắp xếp đúng ngữ pháp đối với tham số đánh số hợp lệ.
- Cải thiện Yuri DeepSeek Free, xử lý lỗi xác thực và mẫu RPG Maker chuẩn tại máy; không tự đổi model.
- Cải thiện nhập RAR, kiểm tra CRC/kích thước, tự thử lại bằng nguồn mới khi lỗi; không giữ dữ liệu giải nén dở.
- Ren’Py: bổ sung tương thích bộ nạp gốc của game, ghi nhớ xác nhận khi game, loader và runtime không đổi. Bitter Rain và AD Rework đã được kiểm tra chạy trên Galaxy A17. Một số bộ nạp mới vẫn cần xác nhận.
- WOLF RPG giữ Beta; chưa hỗ trợ xuất văn bản native.

## Cài đặt
Hai APK ARM64 đã ký bằng chữ ký cũ, có thể cập nhật đè phiên bản trước. Không cần gỡ ứng dụng. Cài plugin Ren’Py nếu sử dụng engine này.

**Kiểm thử:** 28/28 kiểm thử giao diện Android mô phỏng trên CI #126. Không khẳng định đã kiểm tra hết mọi game và mọi cảnh trên máy thật.

SHA-256:
- Yuri-VNSVault-v0.2.73-arm64.apk: `265c529d15ce0522cacf3783c472a0c6cdd5e1fcd1de9dc2d3613dbb12deb9ea`
- Yuri-RenPy-Plugin-v0.2.73-arm64.apk: `294396c3bab44b0f7422c4213a908bdb5ff4fa5b9e0459000db87fb3af0ec0fa`
