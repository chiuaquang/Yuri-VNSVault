# Yuri VNSVault v0.2.71

## Yuri AI
- Trợ lý chat nổi với avatar Yuri, giao diện kiểu Messenger, trả lời từng tin nhắn, đính kèm văn bản/ngữ cảnh gọn hơn.
- Nhận biết tên và engine game đang chọn hoặc đang chơi; lịch sử trò chuyện được lưu riêng từng game trên thiết bị.
- **Yuri DeepSeek Free** dùng DeepSeek V4 Flash JB qua relay dùng chung, không cần nhập API key, có giới hạn lượt dùng chống spam. Không tự đổi model khi lỗi/hết hạn mức.
- Đề xuất quy tắc xưng hô riêng cho từng game và sửa bản dịch đã lưu sau khi xem trước, xác nhận; tối đa 100 câu/lượt, không thay đổi mã game. Lưu và thoát game, dừng dịch tự động trước khi sửa hàng loạt.
- Chat có trên các engine; Cheat trực tiếp qua Yuri AI hiện hỗ trợ MV/MZ (vàng, HP/MP, vật phẩm/trang bị có trong game). Các engine khác tiếp tục dùng Trainer hiện có.

## Sửa lỗi
- RPG Maker MV: hỗ trợ game L10nMV nhiều ngôn ngữ (Nhật/Anh/Trung và các bộ ngôn ngữ tương thích), giữ đúng dữ liệu gốc khi overlay thiếu dòng; sửa tình trạng vòng lặp không tiến và màn hình đen khi bật dịch.
- Nhận dạng bộ dữ liệu theo ngôn ngữ, giữ khóa bảng, placeholder và mã game khi xuất bản vá.
- Giảm cảnh báo 404 do kiểm tra tài nguyên ngôn ngữ tùy chọn; không ẩn lỗi tài nguyên thật.
- **WOLF RPG vẫn là Beta**; không khẳng định mọi game đã tương thích hoàn toàn.

## Cài đặt
Cài APK chính và plugin Ren’Py cùng phiên bản nếu chơi Ren’Py. Hai APK ARM64 ký cùng chữ ký các bản trước. Kiểm thử CI đã được xác minh trước khi phát hành; kiểm thử trên từng điện thoại/game thực tế vẫn cần phản hồi.

Cảm ơn **Huc_Zenith (Discord)** đã báo lỗi và **Yae Doro (Telegram)** đã góp ý tính năng xuất save.
