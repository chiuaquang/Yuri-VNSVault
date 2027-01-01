# Godot PO/POT Beta (v0.2.74 candidate)

**Phạm vi:** Godot 3.6.3, 4.6.3 và 4.7.2 có công cụ biên tập gettext riêng trong Yuri. Đây là công cụ ngoại tuyến, không phải móc dịch trực tiếp vào runtime.

1. Mở Chi tiết tác phẩm → Xưởng Việt hóa (nút ngay ở Tổng quan), hoặc Việt hóa trong thư viện, hoặc Trợ giúp Godot → Xưởng Việt hóa. Giao diện dùng cùng bố cục thẻ ba bước và bộ chọn ngôn ngữ của Xưởng Việt hóa Yuri; tiến độ chỉ tính mục có bản dịch hợp lệ.
2. Bấm Trích xuất PO/POT rồi chọn catalog UTF-8 `.po`/`.pot` rời mà mình có quyền sử dụng. Có thể chọn nguồn `msgid` (văn bản gốc) hoặc `msgstr` (bản ngôn ngữ có sẵn). Không quét hoặc giải mã PCK/EXE, không đọc script hay dữ liệu JSON logic.
3. Tìm/sửa từng mục, lọc câu chưa dịch và chuyển trang, hoặc nhập từ điển JSON/CSV. Chỉ nhận mục khớp với catalog đang mở và vượt bộ bảo vệ biến/placeholder, thứ tự mã và xuống dòng.
4. Xuất từ điển JSON để tiếp tục biên tập/chia sẻ hoặc xuất một PO mới theo mã ngôn ngữ đích (ví dụ `vi`). Xuất từ điển trước khi đổi catalog, đổi nguồn hoặc đóng màn hình nếu muốn giữ tiến độ. Công cụ không gửi văn bản lên model hoặc máy chủ.
5. PO xuất ra chỉ chứa các mục số ít đã dịch hợp lệ, giữ nguyên `msgid`, `msgctxt` nếu có, chú thích/đường dẫn tham chiếu và thứ tự mục. Header có locale mới và UTF-8. Không sử dụng lại tên người dịch/gợi ý ngôn ngữ cũ làm ghi công giả. Các mục số nhiều, fuzzy, obsolete, mã nội bộ hoặc nguồn trùng mơ hồ không được xuất; đây không phải bản vá đầy đủ thay thế toàn bộ catalog.
6. Tệp gốc không bị ghi đè. Cần game có hệ thống localization tương ứng và đăng ký PO mới (Project Settings hoặc TranslationServer của chính game). Yuri chưa tự đăng ký, đổi locale hoặc dịch khi đang chơi; việc xuất PO không bảo đảm game cụ thể đọc PO/contexts. `.mo`, `.translation`, catalog đóng trong PCK và bản dịch động chưa được hỗ trợ trong tính năng này.

Tài liệu upstream: [Godot 3.6 gettext](https://docs.godotengine.org/en/3.6/tutorials/i18n/localization_using_gettext.html), [Godot 4.6 gettext](https://docs.godotengine.org/en/4.6/tutorials/i18n/localization_using_gettext.html). Godot 4 hỗ trợ context qua gettext; không tuyên bố tương thích context/plural của mọi game 3.x.

Giới hạn an toàn: catalog 8 MiB, tối đa 50.000 mục, chỉ UTF-8; từ điển nhập 16 MiB, giới hạn bộ nhớ nội dung đã dịch. Tệp thiếu trường, khóa native trùng, escape không hỗ trợ hoặc UTF-8 lỗi bị từ chối.

Kiểm thử codec dùng fixture tự tạo, không chứa tài sản hay mã game: 22 kiểm tra Java đạt, gồm POT header fuzzy, multiline và ký tự thoát, locale đích UTF-8, context, khóa biểu tượng giữ nguyên khi dùng msgstr, loại trừ mã/tệp, placeholder Godot `%v`, bảo vệ thứ tự và xuống dòng, từ chối catalog lỗi/trùng. UI APK và game thực trên Android vẫn cần kiểm thử. Trainer Godot tổng quát chưa hỗ trợ; chỉ triển khai khi có định dạng save hoặc API biến hợp lệ, rõ phạm vi cho từng game.
