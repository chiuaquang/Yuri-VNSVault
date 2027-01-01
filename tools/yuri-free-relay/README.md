# Yuri DeepSeek Free (máy chủ trung gian tùy chọn)

Model cố định: `deepseek/deepseek-v4.1-flash-1214-jb`. Không tự chuyển sang model khác. Khóa API không đặt trong GitHub/APK.

- Host Node.js 20+ chạy liên tục, cấu hình biến bí mật `MEO_API_KEY` (key của chủ app).
- `node server.mjs` (cấu hình HTTPS/TLS ở reverse proxy; không mở cổng HTTP trực tiếp ra Internet).
- Đặt `DAILY_REQUEST_LIMIT` (mặc định 250), `PER_IP_PER_MINUTE` (mặc định 6), `PORT` khi cần.
- Cấu hình endpoint Yuri DeepSeek Free cho người dùng là `https://<host>/v1`, không cần phân phối key.
- Với proxy/CDN, cấu hình gateway rate limit theo IP thật; relay không tin header do client tự gửi. Giới hạn quota theo ngày hiện nằm trong một process và mất khi restart, vì vậy hệ thống production cần gateway/durable quota, giới hạn chi phí tại upstream và theo dõi sử dụng.
- Không lưu nội dung hội thoại hoặc API key. Chỉ chấp nhận endpoint chat/completions, model cố định và request JSON bounded. Không dùng như proxy tùy ý.
- GitHub chỉ lưu source; repo/GitHub Pages không tự chạy Node relay. Chưa triển khai máy chủ nào.
