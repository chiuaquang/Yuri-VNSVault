# Yuri VNSVault v0.2.72

## Thay đổi
- Gỡ giao diện AI Chat trên tất cả engine; giữ Trainer, dữ liệu trò chơi, từ điển và model **Yuri DeepSeek Free**. Lịch sử chat cũ không bị tự xóa.
- Sửa dịch trực tiếp Yuri DeepSeek Free trên RPG Maker MV/MZ, TyranoScript và tuyến dịch Ren’Py; không tự chuyển model.
- Đưa nút **Dừng dịch** ngay dưới tiến độ Xưởng Việt hóa. Ngắt công việc đang chạy và giữ tiến độ đã lưu.
- Index-Translate: chia lô theo độ dài, thử lại khi nhận lỗi giới hạn tốc độ, xử lý lô lỗi định dạng và giảm ghi đĩa lặp khi dịch game lớn.
- Không tính các câu thoại tiếng Anh rõ ràng được model trả nguyên văn là đã dịch. Thêm **Kiểm tra câu giữ nguyên** để thử lại các mục cũ có dấu hiệu chưa dịch; giữ tên riêng, nhãn mơ hồ và mã game.
- Kiểm tra dữ liệu Unholy Maiden v1.04: 345 JSON hợp lệ, 36.589 mục. Với API giả lập đã kiểm chứng luồng tiếp tục 17.810 mục còn thiếu, giữ nguyên 18.779 mục đã có và toàn bộ file gốc. Chưa xác minh chất lượng dịch toàn bộ game bằng API thật hoặc chơi trên thiết bị báo lỗi.
- WOLF RPG tiếp tục ở trạng thái Beta.

## Cài đặt
Cài đè APK chính để giữ dữ liệu. Nếu chơi Ren’Py, cập nhật plugin cùng phiên bản. Hai APK ARM64 cùng chứng chỉ ký với bản trước; 23/23 kiểm thử giao diện CI đạt cùng các bộ kiểm thử hồi quy JVM, Ren’Py và WOLF.

Cảm ơn **Sói cô độc thiện (Discord)** đã báo lỗi dịch tiếp Unholy Maiden.
