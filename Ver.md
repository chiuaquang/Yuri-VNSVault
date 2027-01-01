## v0.2.74 · Godot Beta, Ren’Py Auto và bản vá dùng ngoài Yuri (kiểm thử)

Cảm ơn đặc biệt Ziolken đã hỗ trợ dự án.
Cảm ơn Lemmi201102 Lem đã xuất bản Godot hỗ trợ.

- Godot (Beta): nhận PCK Godot 3.6.3, 4.6.3 và 4.7.2 tương thích bằng plugin native ARM64 riêng, cùng chữ ký Yuri. PCK rời được sao chép riêng và tái sử dụng khi không thay đổi; Godot 4.7.2 đọc trực tiếp PCK nhúng trong EXE gốc, không chạy mã Windows, không giải nén hoặc sao chép EXE. Hỗ trợ runtime Spine 4.3 chính thức trong plugin tương thích. Người dùng đã xác nhận Phoenixes và Goodbye Eternity khởi chạy trên A17; chưa xác nhận mọi cảnh hay mọi game.
- Godot 4.7.2 tự chọn plugin Internet đúng chữ ký/phiên bản khi đã cài, nếu không thì dùng plugin Offline. Bỏ dòng chọn mạng thủ công; giữ nguyên EXE và dữ liệu riêng của từng plugin. Người dùng đã xác nhận đồng bộ mạng của Goodbye Eternity hoạt động trên A17. Không tự sao chép save hay dữ liệu tải giữa hai plugin.
- Godot: nhật ký lần trước ghi các mốc phiên, lỗi tải tài nguyên và thống kê đọc EXE/giải mã texture đã lọc, phân biệt dò tồn tại tài nguyên với lỗi tải thật và kết thúc tiến trình được yêu cầu. Không ghi đường dẫn, URL hay lời thoại; giữ thông báo nếu vượt giới hạn nhật ký.
- Godot: xuất/khôi phục ZIP tệp save nhận dạng được trong user:// qua plugin đúng chữ ký; kho Internet/Offline vẫn tách biệt. Plugin code 9 sửa điều kiện kiểm tra cache PCK: tệp hoặc thư mục do game tạo cạnh PCK không làm cache hợp lệ bị xóa; khi PCK lỗi và có dữ liệu khác, Yuri giữ nguyên, không xóa toàn bộ cache. Có thể xuất ZIP save nhận dạng từ kho cạnh PCK/EXE của đúng game đã xác minh, không gộp các kho mơ hồ; ZIP có đánh dấu nguồn và chưa hỗ trợ khôi phục tự động vào kho đó. Bỏ qua cache không liên quan, log, tải xuống và tên tệp gợi ý thông tin đăng nhập; chỉ chia sẻ ZIP với người tin cậy. Có mã lỗi riêng và số lượng kiểm tra theo từng loại kho. Kiểm thử host 60/60; chưa xác nhận mọi save trên A17 và không thể cam kết phục hồi dữ liệu đã bị xóa bởi phiên cũ.
- Xuất save Godot: tự chọn kho của plugin đã chạy game gần nhất, bỏ hộp chọn kho Offline/Internet khi xuất ZIP. Nếu plugin đó chưa sẵn sàng, báo lỗi đúng plugin, không tự xuất kho khác. Khôi phục vẫn xác nhận kho đích và ghi đè.
- Godot 4.6.3 code 10 (thử nghiệm): tự tạo kho bản sao `Yuri Saves` cạnh thư mục game nếu ghi được, không chuyển hoặc xóa save riêng, không ghi đè tệp đã sửa ngoài Yuri. Xuất ZIP vẫn ưu tiên save riêng; nếu không tìm thấy, chỉ đề xuất bản sao gần game thuộc đúng tác phẩm và có dấu vân tay từng tệp khớp, hỏi người chơi trước khi xuất. Khôi phục bản gần game chỉ áp dụng user://, không tự khôi phục kho cạnh PCK. Nhật ký ghi mẫu loại đường dẫn/ghi native bằng mã cố định (không ghi tên tệp, nội dung hay đường dẫn). Đã thử Godot 4.6.3 desktop với dự án vô hại ghi/đóng save và ZIP khôi phục; chưa xác minh game Phoenixes trên A17.
- Godot 4.6.3 code 11 (thử nghiệm): nhận dạng save `.phxsav` của Phoenixes tại kho Documents riêng của plugin, cho phép xuất và khôi phục ZIP đúng kho đã xác minh, giữ nguyên save gốc. Kiểm thử host đã qua; cần xác nhận xuất ZIP trên A17.
- Godot 3/4 (Beta) chỉ hỗ trợ chơi game: bỏ Xưởng Việt hóa PO/POT và các lối vào dịch riêng cho Godot; không thay đổi ngôn ngữ tích hợp của game, tính năng lưu/khôi phục ZIP, Internet, điều khiển hoặc nhật ký lỗi. Các engine khác giữ nguyên tính năng Việt hóa.
- Thư viện: tự bỏ mục game có thư mục gốc hoặc tệp EXE/PCK/ASAR đã bị xóa bên ngoài Yuri khi quay lại ứng dụng. Không nhầm mất quyền hoặc thẻ nhớ chưa kết nối; giữ dữ liệu lưu, từ điển riêng và ID để phục hồi khi nhập lại.
- Bỏ model Yuri DeepSeek Free khỏi danh sách dịch và cấu hình API. Game đã dùng model này chuyển sang chỉ dùng bản dịch có sẵn; cần chọn model khác để bật dịch trực tiếp. Các API/model khác và từ điển đã lưu giữ nguyên.
- Điều khiển ảo và hiển thị FPS thật đang được thử nghiệm trong các plugin Godot tương thích; chưa cam kết tương thích mọi game/thiết bị.
- Ren’Py: game `.g1t` đã đăng ký, có loader gốc và runtime tương thích được kiểm tra có thể mở trực tiếp khi người chơi bấm Khởi chạy, không cần bật tùy chọn hay xác nhận loader riêng. Mỗi phiên vẫn kiểm tra fingerprint và dùng runtime riêng; trường hợp khác chưa xác minh giữ xác nhận an toàn. Không sửa game/loader gốc.
- Cập nhật ảnh nhận diện Yuri trên launcher, thanh bên, plugin và icon thông báo.

- Auto → Việt: ngoài hội thoại gốc, nhận các khóa old do chính bảng bản địa hóa Ren’Py đánh dấu (không lấy new tiếng Anh/Trung hay code). Trích lại catalog Ren’Py, giữ nguyên từ điển đã lưu. RoomForRent: 3.790 → 5.459 mục, phục hồi 1.669 khóa hợp lệ, gồm tên/nhãn nhân vật, giao diện và các chữ tiếng Hàn/Anh.
- Auto ML Kit phân biệt nhãn tiếng Anh ngắn với ngữ cảnh tiếng Hàn/Nhật, nhận một âm tiết Hangul, không gửi chữ Latin sang model khác hệ chữ vì câu trước đó. Từ chưa dịch có thể kiểm tra và thử lại mà không xóa bản dịch đã hiệu đính.
- Dịch trực tiếp Ren’Py nhận cả TEXT đã token hóa ở các screen/namebox, giữ nguyên tag, hình ảnh, bố cục và token gốc.
- ZIP Ren’Py → Việt: xuất game/zz_vietnamese_lang.rpy cùng các file dịch game/tl/vietnamese/. Đặt tiếng Việt mặc định cho lượt chơi mới; nếu game có bộ LANGUAGES/LOCALE_LANGUAGE và hàm nhận diện tương thích thì thêm lựa chọn Tiếng Việt vào bộ chọn gốc. Không chỉnh screens.rpy, không nút nổi, không khóa ngôn ngữ đã chọn. Giữ fallback chữ thuần chỉ khi chọn đích.
- ZIP tiếng Việt luôn tạo mới và kiểm tra `game/zz_vietnamese_lang.rpy` bên trong gói, kể cả khi game nguồn có .rpy hoặc .rpyc cùng tên. Không sửa file game nguồn; cảnh báo khi chép vào game đích có file trùng.
- Sửa lỗi mất dấu thoát Ren’Py `[[` khiến nhãn hiển thị bị đọc thành biến Python (RoomForRent, dòng 129). Kiểm tra lại bản dịch do Yuri tạo, bỏ mục sai mã và giữ nguyên các mục hợp lệ.
- Kiểm thử dữ liệu PC RoomForRent: 7/7 khóa UI mẫu Auto và 6/6 khóa UI mẫu Anh → Việt xuất đúng native RPY, có nút chọn ngôn ngữ nội tuyến, không ép khởi động. Chọn Anh → Việt đọc 3.226 mục, không có chữ Hàn trong nguồn đã lọc. Đối chiếu data/languages.rpyc, ui/start.rpyc và screens.rpyc thực: bộ chọn ngôn ngữ dùng available_languages() và lần đầu gọi detect_language(); kiểm tra câu gốc dòng 129 giữ [[ trong ZIP. Chưa xác minh gameplay mọi cảnh trên Android, PC hoặc ứng dụng khác.

## v0.2.73 · Khôi phục câu dịch còn thiếu
- Xưởng Việt hóa có nút xuất file đã dịch và đóng gói ZIP ngay phía trên nút xuất file rời, cho MV/MZ (JSON), XP/VX/Ace (Data), Ren’Py (.rpy), TyranoScript (.ks), EasyRPG (LCF) và NScripter (script). Giữ đúng cấu trúc thư mục và không nén toàn bộ game; dùng chung tiến độ xuất patch ZIP. WOLF vẫn Beta, chưa có xuất bản dịch native.
- Tất cả thao tác xuất Patch ZIP, từ điển JSON, lưu JSON cạnh game, data và gói bản dịch đều có thông báo nền. ZIP/JSON hiển thị tiến độ ghi thật, dùng từ điển đã lưu mới nhất. Báo số mục có vị trí tĩnh xác minh được và phân biệt các mục chỉ còn trong từ điển với mục tĩnh chưa khớp.
- Xưởng Việt hóa: lập chỉ mục danh sách một lần theo game/ngôn ngữ và giữ các thẻ đang hiển thị; Trang trước/Trang sau chỉ lấy 20 mục; công tắc Chỉ hiện câu chưa dịch đổi ngay giữa hai chỉ mục. Không đọc lại toàn bộ từ điển hoặc quét mã game, cả khi dịch nền.
- Ren’Py: ghi nhớ xác nhận loader gốc theo ID game, fingerprint và runtime; không hỏi lặp khi không thay đổi. Bitter Rain và AD Rework đã được người dùng kiểm tra chạy trên A17.
- Ưu tiên lưu mẫu thông báo RPG Maker chuẩn tại máy trước khi tạo phiên API, kể cả HTTP 401/429; không gửi key riêng tới relay miễn phí mặc định. Lỗi xác thực chỉ dừng các câu thực sự cần dịch vụ.
- Dịch RPG Maker: cho phép đảo thứ tự tham số định danh %1, %2, %3 trong cùng nhóm để đúng ngữ pháp; vẫn giữ nguyên số lượng, mã điều khiển, biến không đánh số và xuống dòng. Chặn mẫu tiếng Anh bị trả nguyên; với mẫu thông báo rút HP/MP chuẩn của RPG Maker, khôi phục bản tiếng Việt đã kiểm tra nếu AI làm mất tham số. Sửa tiến độ không hiển thị 100,0% khi còn câu chưa xử lý.
- Nhập RAR: nâng Junrar lên 8.1.2, đọc file cục bộ trực tiếp nếu có; thử lại bằng nguồn mới trong vùng tạm khi lỗi header/CRC hoặc thiếu byte, không bỏ qua kiểm tra toàn vẹn, không giữ game giải nén dở. Kiểm tra kích thước thật khi nhập thư mục; báo tệp lỗi cụ thể.
- Ren’Py: bổ sung kích thước archive tùy biến và kết quả đọc cuối tệp bằng offset 64-bit vào nhật ký phiên, không ghi dữ liệu game; cần xác minh AD Rework trên thiết bị.
- Ren’Py: nhận diện archive tùy biến do game cung cấp bộ nạp riêng; thêm tùy chọn thử loader gốc chỉ khi người chơi xác nhận, trong runtime riêng từng phiên, với kiểm tra phiên bản và fingerprint. Đối chiếu ADBitterRain (8.5.2 → 8.5.3) và AD Rework (8.3.4 → 8.3.4) trên dữ liệu PC/Android. Không chỉnh archive hoặc game gốc, không đóng gói loader game. Người dùng xác nhận cả hai chạy trên Galaxy A17; chưa kiểm thử mọi cảnh và game Ren’Py khác.
- Sửa nhận nhầm mã MV/MZ liền sau chữ/số thành đường dẫn Windows; giữ biến, mã màu và giới hạn số liền kề. Kiểm tra trực tiếp cấu trúc các dòng lỗi từ Princess Quest, không thay đổi dữ liệu game gốc.
- Khi trích xuất một gói ngôn ngữ đã chọn (lang/en, data_en và các ngôn ngữ tương ứng), ưu tiên ngôn ngữ của thư mục đã xác minh; vẫn phân biệt đoạn có hệ chữ khác rõ ràng. Không loại nhầm tên, nhãn hoặc tiếng cảm thán vì nhận diện từng câu.
- Xuất file data JSON và xuất gói bản dịch chạy qua tác vụ nền có thông báo; MV/MZ hiển thị số file thực đã ghi, gói ZIP hiển thị các giai đoạn thực. Báo thành công hoặc lỗi sau khi ghi xong; không ghi đè dữ liệu gốc.
- AI và Index-Translate: thử lại riêng phần văn bản tự nhiên khi model làm sai placeholder hoặc giữ nguyên tiếng Anh; ghép lại mã và xuống dòng gốc, kiểm tra trước khi ghi. Không đổi model tự động, không ghi đè bản dịch đã có.
- AI yêu cầu kết quả JSON theo ID và giữ các mục hợp lệ ngay cả khi thiếu ID khác; không lệch thứ tự câu.
- Thêm công tắc Chỉ hiện câu chưa dịch trong Văn bản & bản dịch để tìm và hiệu đính các mục còn sót. Tiến độ không báo hoàn thành nếu còn câu lỗi.
- Kiểm thử mô phỏng 11.259/11.268 mục: phục hồi 9 mục lỗi, giữ nguyên toàn bộ 11.259 mục đã lưu; cần xác minh trên game và API thực tế.

## v0.2.72 · Gỡ AI Chat
- Kiểm tra kết quả dịch tiếng Anh có dấu hiệu model giữ nguyên: không ghi nhận lời thoại/menu chưa dịch là hoàn thành; tên riêng và chuỗi mơ hồ được bảo toàn. Thêm nút Kiểm tra câu giữ nguyên để duyệt và thử lại các mục cũ có độ tin cậy cao.
- Index-Translate: giới hạn kích thước lô theo độ dài, tách lô sai định dạng có giới hạn, chờ HTTP 429 thay vì dừng ngay, giảm ghi file lặp cho từ điển lớn. Cảm ơn Sói cô độc thiện (Discord) đã báo lỗi dịch tiếp Unholy Maiden.
- Nút Dừng dịch ngay dưới tiến độ Xưởng Việt hóa; ngắt yêu cầu đang chạy trước khi chờ checkpoint, xử lý race lúc khởi động dịch nền và giữ lại các câu đã lưu.
- Gỡ bong bóng chat, trợ lý, mở chat từ thư viện và runtime trên tất cả engine; giữ Trainer, Việt hóa, từ điển, game và save hiện có.
- Sửa dịch trực tiếp MV/MZ/Tyrano không nhận provider Yuri DeepSeek Free và Ren’Py chọn nhầm tuyến dịch đơn; giữ nguyên model, mã game và bộ đệm. Relay HTTP 429 chờ trước khi gửi tiếp, không tự đổi model.
- Yuri DeepSeek Free vẫn dùng model dịch cố định và relay như trước; cấu hình riêng trong Models. Không xóa lịch sử chat cũ trên máy.

## v0.2.71 · Bổ sung Yuri AI
- Chat nổi avatar Yuri, khung chat 2 chiều, chọn văn bản UTF-8, đề xuất quy tắc xưng hô/ngữ cảnh riêng game và sửa các câu dịch đã lưu (xem trước, duyệt tối đa 100 câu/lượt, giữ key và mã game); người dùng xem và xác nhận trước khi lưu. Không ghi đè file gốc hoặc tự xóa từ điển.
- Mở Yuri AI từ thư viện và runtime (MV/MZ, RGSS, EasyRPG, NScripter, Tyrano/HTML5, Ren’Py companion, WOLF Beta). Mở trợ lý độc lập ở runtime native; cần thử lại thiết bị thật.
- MV/MZ: Cheat theo danh sách vật phẩm/trang bị hiện tại, giới hạn số lượng, xác nhận rõ trước khi thực hiện và báo kết quả game trả về. Các runtime khác tiếp tục dùng Trainer hiện có, chưa hỗ trợ AI thực thi trực tiếp.
- Yuri DeepSeek Free (DeepSeek V4.1 Flash JB) dùng relay công khai mặc định, không cần nhập key; key chỉ lưu dưới dạng secret runtime trên relay, có hạn mức chống spam, không tự đổi model. Vẫn hỗ trợ cấu hình key riêng.
- Giao diện chat thu gọn kiểu Messenger: avatar, bong bóng, ô nhập bo tròn, nút gửi xanh, đính kèm ngữ cảnh và Reply từng tin nhắn; nhận biết tên game, engine và phân loại yêu cầu hỗ trợ/ngữ cảnh/Cheat; lưu lịch sử chat riêng từng game trên máy, mở lại không tự xóa. WOLF vẫn Beta.

# Lịch sử phiên bản Yuri VNSVault

Các phiên bản được sắp xếp từ mới nhất đến cũ nhất.

## 0.2.71 — Tương thích L10nMV đa ngôn ngữ (kiểm thử)
- RPG Maker MV: nhận dạng bản địa hóa dạng `www/lang/<ngôn ngữ>/` (bảng thưa sự kiện/map và choice), ngoài các thư mục `data_<ngôn ngữ>` cũ. Auto nhận tất cả nguồn; chọn cụ thể Nhật/Anh/Trung giản thể dùng đúng bộ dữ liệu, không trộn file; làm mới catalog cũ mà vẫn giữ từ điển đã dịch. Xuất bản vá ZIP đúng cấu trúc gốc, giữ nguyên ID, chỉ số trang, mã điều khiển, tên tài nguyên và khóa bảng. Bảng nhãn phụ JSON gốc bị lỗi được báo và giữ nguyên.
- Với plugin tương thích L10nMV, không ghi đè dữ liệu native trước/sau khi ghép ngôn ngữ hoặc lúc refresh từ điển; dịch văn bản ở lớp hiển thị. Kiểm tra kiểu, số slot text và lựa chọn trước khi ghép; nếu bản ngôn ngữ thiếu dòng, giữ nguyên event gốc và để plugin xử lý cảnh báo/chế độ strict. Sửa vòng lặp 401/405 không tiến khi gặp tham số không phải chuỗi.
- Kiểm tra trên dữ liệu mẫu do người dùng cung cấp: Map289 có 49 slot cuộn văn bản gốc và 28 slot bản địa hóa Anh/Trung, làm bản cũ treo ở vòng lặp khi bật dịch; bản sửa không còn vòng lặp, giữ nguyên trang gốc. Đối chiếu 269 map mỗi ngôn ngữ (1.105 trang sự kiện/ngôn ngữ) không thay đổi các bản ghép native hợp lệ. Trích xuất Nhật 18.972, Anh 11.322, Trung giản thể 19.062 mục; Auto 49.277 mục không trùng, đối chiếu native ZIP 30/30 mỗi nguồn. Chưa kiểm tra trực tiếp trường hợp màn đen trên điện thoại người báo.
- Nhật ký MV: không tính 404 kiểm tra tồn tại tài nguyên bản địa hóa một byte của plugin L10nMV non-strict đã xác minh. Vẫn ghi lỗi 404 tải thực, tài nguyên gốc, trang chính và lỗi máy chủ.
- Ren’Py plugin không đổi trong bản thử nghiệm lỗi MV này.

## 0.2.70 — WOLF RPG Beta tích hợp và tương thích lưu game MV
- Thêm nhận diện WOLF RPG Editor sau giải nén hoặc quét thư mục; runtime ARM64 tích hợp trong cùng APK Yuri (Android 11+), không chạy Game.exe Windows và không cần APK WOLF riêng. Dựa trên wolf-core và Tyranor-Next-WOLF, mã nguồn/giấy phép công khai.
- WOLF: đọc tên game từ Game.dat hợp lệ, nhận Data và Data.wolf; nạp dữ liệu nền tránh khóa giao diện, giới hạn bộ nhớ đệm ảnh và kích thước dữ liệu, loại đường dẫn/offset archive không an toàn, giải nén theo chỉ mục. Tùy chọn 30/60 FPS dựng hình, giữ nhịp logic gốc; quản lý chuột/cuộn, Unicode chuẩn (ưu tiên UTF-8 theo header WOLF mới) và giải phóng phiên khi đóng hoặc lỗi.
- Bổ sung tương thích WOLF 2.x với CDB động, lưu WCS chứa hàng mới, tham số common-event trùng lặp hợp lệ, hình FRAME có dấu đóng ngoặc thừa đã xác minh, lệnh trở về từ common event trong title. Nhật ký riêng chỉ lưu mã lệnh/sự kiện/vị trí, không lưu hội thoại, đối số hoặc đường dẫn.
- Lưu và xuất/khôi phục WCS riêng trong Yuri không sửa save PC .sav; từ chối bản sao thiếu slot nếu checksum lỗi. Kiểm thử logic mẫu WOLF 2.22 đã vào map 1 và chạy thêm 1.200 frame không báo lệnh chưa hỗ trợ; xuất ZIP và khôi phục WCS byte giống gốc.
- MV: sửa path.join và lưu game chung UTA_CommonSave, thành tựu Torigoya, slot AnotherNewGame; giữ tệp save riêng, đọc lại tên lưu cũ khi xác định được và không mở quyền hệ thống Node/NW.js. Cầu lưu game HTTP giữ slot tốt khi dữ liệu gửi bị ngắt, báo lỗi xóa thực sự, nhật ký không coi 404 của slot chưa tồn tại là lỗi asset.
- Bản kiểm thử sửa lỗi nút/menu WOLF bị đen: hiệu ứng cộng màu số 290 giữ RGB gốc, hỗ trợ bù màu âm/dương, flash/nhấp nháy độc lập; kích thước khung chữ lấy từ bộ vẽ chữ của host. Hỗ trợ thao tác biến theo dãy ở dạng số thực của lệnh 121 và giá trị “giữ nguyên” mẫu hình ở cửa sổ đơn giản lệnh 150. Tự động giới hạn FPS dựng hình khi quá tải (vẫn giữ logic 60 Hz), hàng đợi chạm/chuột theo frame, LRU ảnh/khung chữ và đường vẽ nhanh gradient nền; thêm checkpoint số cho tiến trình và nhận chạm. Kiểm thử host dữ liệu game thực đã vượt lỗi 121 và 150, không khẳng định FPS Android trước khi thử máy.
- Bản kiểm thử tiếp theo: xử lý tham số common-event 210/300 theo số slot được mã hóa thực tế, phép tính dãy 121 (kể cả số thực và chia cho 0 theo WOLF), reset CDB 250, biến dự trữ v1–v9, hiệu ứng ảnh rung/zoom/nhấp nháy/pulse/chuyển mẫu và biến dạng bốn góc. Hỗ trợ đóng băng nền và thay tileset; lệnh tải mạng trả trạng thái ngoại tuyến, không truy cập URL từ game. Giới hạn hàng đợi âm thanh tránh dừng sự kiện khi quá tải. Rà tĩnh dữ liệu mẫu 107.233 lệnh, 299 common event, 14 map, 55 mã lệnh được nhận diện và kiểm tra hình học 672.480 lượt vẽ tile; chưa phải kiểm thử mọi nhánh chơi.
- Tất cả engine: tên ZIP xuất save mặc định là Tên game-save.zip, bỏ ngày giờ; cảnh báo nếu ghi đè tệp đích có dữ liệu.
- Menu nhấn giữ game tại thư viện có hai lựa chọn riêng: Xóa khỏi thư viện (giữ tệp và khôi phục cùng ID) và Xóa game (xóa dữ liệu thật sau cảnh báo vĩnh viễn, hiển thị đúng đường dẫn và cho xuất save trước). Bỏ nút khỏi Tổng quan. Chỉ xóa đúng thư mục game đã xác minh; với ASAR chỉ xóa tệp archive, giữ thư mục cha dùng chung. Chặn thư mục hệ thống, vùng lưu riêng, game đang chạy/dịch/nhập và game khác bị trùng đường dẫn; không đi theo liên kết tượng trưng. Save/bản dịch bên trong dữ liệu bị xóa sẽ mất; dữ liệu bên ngoài không bị xóa.
- Fix 4 (kiểm thử): phân biệt lỗi điều khiển VM, ảnh, bộ nhớ, tài nguyên, âm thanh bằng mã cố định và vị trí số map/frame/event/lệnh/picture. Không ghi đường dẫn, đối số hoặc thoại. Khi ảnh tùy chọn không tồn tại, giữ sự kiện chạy và báo mã picture; thử lại sau 120 frame, không thay bằng ảnh đoán tên. Bỏ qua ảnh hoàn toàn trong suốt, giới hạn cache mẫu âm thanh, cô lập lỗi thiết bị/chuẩn bị phát để không kết thúc phiên chơi. Kiểm tra dữ liệu mẫu phát hiện một tham chiếu ảnh tĩnh bị thiếu, chưa xác định nó có trùng lỗi IllegalStateException trên điện thoại không.
- Fix 5 (kiểm thử): sửa chung lệnh nhảy nhãn 213 giữa các vòng lặp/nhánh. Khi hết thời gian hoặc chọn kết quả, thoát vòng lặp cũ và vào đúng vòng lặp đích; giữ bộ đếm vòng lặp đang bao quanh nhãn, không quay lại vòng lặp đã rời. Khắc phục tình huống kẹt ở màn xét giấy tờ map 11 của mẫu game WOLF: route chơi thực đã tái hiện kẹt khi hết thời gian, sau sửa chuyển sang common-event kết quả; đối chiếu checkpoint cũ 0/28, mới 28/28 lượt bấm Cho phép/Từ chối (giữ 1–60 frame); kiểm tra 467 đích nhãn tĩnh không lỗi và smoke test sự kiện 14/14 map. Nhật ký ghi đúng common-event khi thực thi trong nhánh lồng. Chưa xác nhận hiệu năng hoặc gameplay xuyên suốt trên A17.
- MV: nhận dạng hợp đồng CommonSave qua các hàm và codec thay vì tên tệp plugin, hỗ trợ UTA_CommonSave đã đổi tên. Giữ logic đường dẫn của plugin nạp muộn bằng phép toán path ảo giới hạn; tệp mẫu .rpgsave trong thư mục dữ liệu phụ chỉ được đọc, save thông thường vẫn lưu riêng. Với tích hợp Archeia Steamworks tùy chọn đã xác minh, báo không khả dụng trên Android và chạy nhánh khởi tạo thất bại gốc; không giả lập tài khoản, sở hữu, thành tựu hoặc quyền Node. Hai lỗi require ở plugin game mẫu được tái hiện rồi vượt kiểm thử bằng chính JavaScript gốc; chưa kiểm tra WebView vật lý.
- WOLF Beta: bổ sung kiểm thử đường đi thực từ tiêu đề, xét giấy tờ, quay lại menu và điểm kiểm tra tài liệu, hỏi đáp, quyết định, kết quả và người tiếp theo trong bài huấn luyện. Với điều kiện mở khóa được đặt riêng trong trạng thái RAM kiểm thử, cả 7 lựa chọn huấn luyện/thoát đi đúng nhánh; huấn luyện tự do đi tới kết quả, trở lại menu và thoát về map chính, không đổi save hoặc dữ liệu gốc. Khi thoát về map 1, trạng thái ít lớp ảnh nhất chỉ duy trì liên tiếp 3 frame logic và menu phục hồi; chưa xác minh dựng hình từng pixel trên A17 hay hoàn tất toàn bộ cốt truyện.
- WOLF Beta: sửa autorun map chạy lại khi điều kiện còn đúng, thay vì đánh dấu trang đã chạy vĩnh viễn. Giới hạn mỗi trang mỗi frame logic để tránh vòng lặp không chờ và giữ điều khiển đúng lúc. Trên dữ liệu game mẫu đã tái hiện lỗi lưu xong chỉ còn con trỏ; sau sửa lưu, đọc lại từ đĩa, mở game mới và chọn Continue đều phục hồi menu, số ngày và dữ liệu lưu đúng. Kiểm thử thêm 8 lượt xét giấy tờ, tăng bộ đếm ca làm việc và trở lại map chính với seed kiểm thử cố định (chỉ RAM); 11 kiểm thử autorun tổng quát.
- MV/MZ: bắt cả chuỗi hiển thị của renderer chữ động tương thích DTextPicture (kể cả sprite tùy biến nhận dạng qua hành vi), không dịch từng glyph hoặc tệp plugin. Bản dịch đã lưu hiện ngay, bản dịch mới cập nhật bitmap đang hiển thị, giữ nguyên nội dung nguồn/save, mã màu, số động, xuống dòng và biến điều khiển; kiểm tra placeholder trước và sau model. Bổ sung nhãn bitmap nguyên chuỗi, cho phép một ký tự CJK chỉ khi đó là toàn bộ nhãn hợp lệ của DText. Kiểm thử trên plugin gốc tái hiện 3 cụm chữ kết quả chiến đấu bỏ sót (bản cũ 0 yêu cầu dịch) và bản sửa bắt đủ 3, không đổi số EXP. Ảnh có chữ sẵn vẫn không phải text; chuỗi ghép ở runtime lưu vào từ điển nhưng chưa chắc xuất được thành bản vá JSON gốc.
- WOLF RPG được đánh dấu Beta trong thư viện, chi tiết game và tab Engine: chưa xác nhận mọi game hoặc hiệu năng trên Android vật lý; Xưởng Việt hóa/Trainer WOLF chưa có. Không yêu cầu xóa dữ liệu hoặc save cũ.

## 0.2.69 — Tương thích game, Việt hóa và xuất save
- MV/MZ: nhận dữ liệu đa ngôn ngữ theo thư mục data_<ngôn ngữ> (21 mã nguồn và alias); Auto quét mọi bộ hợp lệ, nguồn cụ thể ưu tiên bộ tương ứng. Xuất đúng cấu trúc thư mục và đối chiếu từng vị trí, không ghi đè file game.
- Đọc đúng JSON UTF-8 có BOM; không xuất JSON dạng scalar bị lỗi. Bảng N_Localize chỉ dịch trường str theo ngôn ngữ, giữ nguyên khóa jp và danh mục name. Với mẫu MV có lng.txt, đọc đúng ngôn ngữ hiện có hoặc nguồn đã chọn khi chạy qua Android, không giả lập quyền Node.
- Xuất ZIP save tại Chi tiết tác phẩm → Lưu game cho 9 engine native và Ren’Py Web; giữ file gốc, cấu trúc khôi phục và thông tin slot, kiểm tra bản sao trước khi lưu. HTML5 tùy game chưa có định dạng save chung.
- MV/MZ: cài hook Việt hóa sau khi plugin game đã được nạp, trước lúc engine bắt đầu; giữ thẻ WordWrap và mã hiển thị gốc khi dùng bản dịch đã lưu.
- RAR: nếu descriptor Android báo lỗi header ngay trước giải nén, thử đọc lại đúng một lần qua luồng tệp có kiểm tra kích thước. Không ghi đè dữ liệu đã giải nén hoặc bỏ qua mật khẩu.
- MV: bổ sung lớp tương thích fs/path/process giới hạn cho dạng plugin enc_lv2d đã xác minh, dùng tài nguyên và ghi công gốc; giữ WebView là trình duyệt, không mở quyền hệ thống, không vô hiệu hóa kiểm tra của game. Nhật ký giải thích các API Node/NW.js chưa được hỗ trợ. Chưa xác nhận gameplay đầy đủ trên Android.
- MV/MZ/Tyrano WebView: giữ riêng trạng thái phím vật lý/ảo, nhả đúng chủ sở hữu cuối cùng, giải phóng phím khi mất focus và khôi phục toàn màn hình.
- ONS/NScripter: giữ đúng ID ngón tay, giải phóng input khi hủy/chuyển nền và tránh đợi GL sai thời điểm khi có tác vụ lưu; khôi phục toàn màn hình sau hộp thoại.
- Cảm ơn **Huc_Zenith (Discord)** đã báo lỗi và **Yae Doro (Telegram)** đã đề xuất tính năng xuất save game.

## 0.2.68 — Xuất bản dịch Auto cho mọi engine
- Lấy lại từ điển nguồn–đích đã lưu ở thời điểm bấm xuất, không dùng danh sách cũ đang mở trong Xưởng Việt hóa, không gọi model dịch lại.
- MV/MZ xuất data JSON; XP/VX/VX Ace xuất Data gốc (.rxdata/.rvdata/.rvdata2); EasyRPG xuất ZIP LCF thật (.lmu/.ldb/.lmt và INI UTF-8); Tyrano thống nhất quét và xuất .ks từ thư mục lồng và ASAR; ONScripter/NScripter bổ sung xuất script .txt/.dat trực tiếp và ZIP.
- Đối chiếu text đích trong file đã xuất. Mục thoại động, encoding không biểu diễn được hoặc mã game cần bảo vệ vẫn giữ trong từ điển; không ghi đè game hoặc save.
- Giữ mặc định Auto và các cặp ngôn ngữ cũ; chưa xác minh gameplay trên điện thoại thực.

## 0.2.67 — Xuất đầy đủ bản dịch Auto Ren’Py
- Khi xuất .rpy hoặc patch ZIP, đối chiếu các câu Auto đã lưu với script gốc và bản địa hóa có sẵn trong game, kể cả nội dung RPYC/RPA. Xuất theo đường dẫn script và ID thoại/khóa old thực tế; không gửi lại câu đã dịch cho model.
- Giữ các câu chưa xác định được ID an toàn trong yuri_runtime_strings.rpy; không tự dựng lệnh game hoặc tạo ID giả. Loại trùng ID và khóa old; giữ nguyên bản dịch riêng, dữ liệu gốc và từ điển từng cặp.
- Kiểm thử đối chiếu nội dung bản dịch đã lưu, xuất và nhập lại .rpy, xung đột ID, chuyển Auto/English. Chưa xác minh gameplay trên điện thoại thực.

## 0.2.66 — Phát hiện ngôn ngữ riêng và sửa xuất patch Ren’Py
- Giữ lựa chọn Auto và ngôn ngữ cụ thể trên tất cả engine. Thêm nút Tự động phát hiện ngôn ngữ: gợi ý một ngôn ngữ cụ thể từ văn bản gốc, người dùng xác nhận trước khi đổi nguồn. Không tự sửa hoặc dịch game.
- Ren’Py: Xuất patch ZIP dùng đúng ngôn ngữ nguồn đã chọn (kể cả Auto) và đúng ngôn ngữ đích để tạo .rpy dưới tl/<ngôn ngữ> với khóa gốc; giữ nguyên từ điển và bản dịch các cặp khác.
- Kiểm thử hồi quy lựa chọn nguồn và xuất patch. Chưa xác minh gameplay trên thiết bị thực.

## 0.2.65 — Sửa bản dịch Ren’Py và chẩn đoán nạp save RGSS
- Ren’Py: sửa lỗi trùng khóa `old` hoặc ID thoại khi người dùng đã dịch Auto–Việt rồi chuyển sang Anh–Việt (và chuyển lại). Kiểm tra các file đã được Yuri tạo trước khi chạy; tái tạo đúng cặp đang chọn, không ghi đè bản dịch riêng của game.
- Giữ từ điển từng cặp ngôn ngữ, giữ bản RPY cũ tại thư mục Yuri khi cần; loại bỏ cache RPYC cũ thuộc file do Yuri tạo. Không xóa bản dịch hay save game gốc.
- Chặn tác vụ xuất bản dịch của cặp cũ ghi đè cặp đang dùng. Kiểm thử đúng trình tự Auto → English → Auto và cảnh báo xung đột, chưa kiểm chứng trên điện thoại thực.
- RPG Maker XP/VX/VX Ace: nhận diện lỗi thiếu tệp bị script game tự bắt rồi thoát với SystemExit(0); lưu thông tin nguyên nhân trước khi mất dấu. Theo dõi giai đoạn nạp save giới hạn, giữ nguyên lệnh thoát và save. Đối chiếu 3 save của game báo lỗi đều đọc được; cần nhật ký thiết bị thực để khẳng định nguyên nhân văng game.

## 0.2.64 — Sửa chữ thoại MV/MZ bị dịch từng ký tự
- Sửa lỗi ký tự bị thay thành từ khi vẽ thoại (ví dụ tên Yukine thành Yuktôine). Chỉ dịch văn bản hoàn chỉnh trước khi hiển thị; ký tự và đoạn đệm do engine vẽ được giữ nguyên, đo chiều rộng đúng với chữ vẽ.
- Ngăn dịch lại kết quả đã lưu trong các lớp hiển thị, lựa chọn và thoại trực tiếp; giữ nguyên font, mã điều khiển, công thức plugin và dữ liệu game gốc.
- Xuống dòng sau khi engine và plugin đã thiết lập khung thoại, đo theo chiều rộng bitmap thật và lề; giữ mã tên nhân vật, giọng thoại, escape và cài đặt tắt xuống dòng.
- Đối chiếu với đúng mã engine MV và từ điển người dùng cung cấp; bản dịch cũ vẫn sử dụng, không cần xóa hoặc dịch lại. Kiểm thử trên thiết bị thực vẫn cần xác nhận.

## 0.2.63 — Bảo vệ mã plugin và nhật ký lỗi RPG Maker MV/MZ
- Sửa lỗi `ReferenceError: Textsize is not defined` khi plugin MessageSkip sử dụng công thức thời gian chờ. Bộ chuyển mã escape dùng chung của engine không còn tự dịch văn bản kỹ thuật; chuyển dịch sang điểm hiển thị, giữ nguyên công thức, biến, plugin và game gốc.
- Lọc biểu thức số học/điều kiện trước khi gửi model, đọc từ điển cũ hoặc xuất bản dịch; các câu hợp lệ đã lưu vẫn hiển thị ngay. Không cần xóa từ điển hay dịch lại game.
- Chi tiết tác phẩm → Cấu hình → Nhật ký lỗi lần trước cho MV/MZ: ghi nhận ngay lỗi màn hình game, loại lỗi JavaScript, tên script tương đối và dòng lỗi nếu có. Sao chép nhật ký, không lưu URL, API key, hội thoại hoặc đường dẫn tuyệt đối.
- Đồng nhất tiến độ Xưởng Việt hóa với hàng chờ: phân biệt mục đã có kết quả, giữ nguyên, khác ngôn ngữ gốc và còn thiếu. Lưu chính xác mục khác ngôn ngữ riêng theo cặp; lần chạy lại chỉ kiểm tra mục chưa có bản dịch, không ép dịch mã game.
- Kiểm tra hồi quy với mô phỏng lỗi plugin, bộ nhớ đệm lỗi và hai engine; cần kiểm chứng chơi trên Android.

## 0.2.62 — Ưu tiên bản dịch đã có ngay khi hiển thị
- Kiểm tra GitHub ngay khi mở ứng dụng; nếu cửa sổ chưa sẵn sàng, thử lại khi có tiêu điểm hoặc sau khoảng 2 giây, không chờ 10 phút. Vẫn tôn trọng giới hạn truy cập GitHub và không gọi liên tục.
- Bảng cập nhật hiện tại thư viện nếu có bản mới. Chỉ tạm hoãn khi người dùng chọn Để sau; vuốt thông báo nổi không làm mất bảng cập nhật khi mở Yuri.
- Kiểm tra nền qua Android JobScheduler khoảng 15 phút (Android có thể trì hoãn), cần quyền thông báo. Bấm thông báo mở trực tiếp bảng cập nhật từ thông tin chính thức vừa kiểm tra; không tự cài APK.
- Nhận cả tên APK ARM64 chuẩn và tên cũ của kho chính thức; ưu tiên đuôi -arm64.apk, xác minh URL và phiên bản an toàn.
- Ren’Py: lấy bản dịch đã hoàn thành tại lần vẽ tiếp theo, không chờ chu kỳ làm mới lịch sử; xóa cache bố cục cũ khi chữ đổi, ưu tiên thoại hiện tại thay cho các nhãn nền. Hỗ trợ Text đã tách token và ghi snapshot từ điển ngoài khóa nhận kết quả.
- RPG Maker MV/MZ: hiển thị những câu đã lưu trong khung thoại ngay cả khi còn câu mới cần dịch, chỉ đưa câu thiếu vào hàng chờ. XP/VX/VX Ace: đọc cả bản sửa đã lưu từ snapshot mới trước khi chỉ mục nền xây xong.
- EasyRPG: nạp xong từ điển đúng cặp ngôn ngữ trên luồng chuẩn bị trước khi mở Player; tiếp tục dùng bản dịch đã sẵn sàng khi dịch trực tiếp tắt.
- TyranoScript: xác thực bản dịch một lần khi nạp hoặc thêm vào từ điển, tra trực tiếp khi vẽ. ONScripter: xuất kết quả câu đang chơi trước nhóm dự đoán tiếp theo. Bản dịch an toàn được dùng không phụ thuộc model. Thời gian chạy model và FPS thật trên Android vẫn cần xác nhận.

## 0.2.61 — Sửa dừng dịch trực tiếp và lọc mã game
- Ren’Py: chỉ dịch tên chỉ số hiển thị như Mood (6/10), giữ nguyên số động và dùng chung từ điển tên thay vì dịch lại mỗi khi giá trị thay đổi.
- Phân biệt văn bản không phù hợp, bản dịch không giữ mã hoặc câu tạm hoãn với lỗi kết nối, giới hạn tốc độ hay xác thực. Lỗi từng câu không dừng toàn bộ hàng chờ; giữ nguyên bản gốc của câu chưa an toàn và tiếp tục câu khác. Giới hạn số lần thử riêng.
- Dùng chung bộ lọc mã, biến, tag, đường dẫn và lệnh script trước khi gửi văn bản cho các model. Nhận diện đích đã dịch để không gửi lại văn bản, cập nhật chỉ mục khi sửa tay. Không bỏ kiểm tra an toàn để ép dịch.
- Sửa nhận diện mã xuống dòng liền từ (ví dụ `\nChoose`), tách mã khỏi phần chữ. Với Zhiyi/Lingva, kết quả nửa chừng/thiếu mã là lỗi của câu, thử lại đoạn chữ an toàn; không dừng model khi chỉ có một câu lỗi.
- Kiểm thử thực tế GGUF Zhiyi 0.5B Q4_K_M trên CPU Linux hai luồng, 8/8 mẫu đạt, giữ nguyên tag, biến và mã xuống dòng. Kiểm thử cả đường dịch trực tiếp và Xưởng Việt hóa, giữ bản dịch đã lưu. Chưa xác nhận trên điện thoại Android thực tế.

## 0.2.60 — Bản dịch hiện ngay và chọn ngôn ngữ trong Trợ giúp
- Ren’Py: tra bản dịch đã lưu cả khi dấu phần trăm trong script là `%%` nhưng văn bản đang chơi chỉ có `%`. Giữ nguyên mã, biến, bản sửa tay và định dạng RPY, không cần dịch lại những câu đã có.
- Ưu tiên từ điển đúng cặp ngôn ngữ trước khi gọi model, dùng bản dịch ngay trong khung thoại; giữ dữ liệu gốc và không gửi lại câu đã dịch. Câu mới tiếp tục dùng model đã chọn.
- Chi tiết tác phẩm → Trợ giúp: chọn ngôn ngữ nguồn (có tự nhận diện) và đích ngay tại bảng Dịch trực tiếp cho RPG Maker MV/MZ/XP/VX/VX Ace, Ren’Py, EasyRPG, TyranoScript và ONScripter. Đồng bộ Xưởng Việt hóa và lưu từ điển riêng theo cặp.
- Kiểm thử hồi quy trên host; cần xác nhận lại trên thiết bị Android thực tế.

## 0.2.59 — Tối ưu Ren’Py và sửa font, trích xuất văn bản
- Thay font và cỡ chữ 50–150% trực tiếp trong game, kể cả màn hình tùy chỉnh, chữ tiêu đề và font trong tag; giữ font biểu tượng, ảnh chữ và tùy chọn font gốc.
- Sửa bộ đọc RPYC với cấu trúc pickle dạng OrderedDict/defaultdict và container tùy chỉnh hợp lệ của Ren’Py; đọc thêm văn bản screen, làm mới danh mục trích xuất cũ nhưng giữ các bản dịch đã lưu.
- Ưu tiên thoại đang hiển thị; dùng ngay từng dòng đã có bản dịch, chỉ yêu cầu phần còn thiếu. Giới hạn công việc làm mới Text mỗi lượt, không rà lại toàn bộ những câu đã dịch mỗi lần model trả kết quả.
- Giảm quét Trainer lúc không mở bảng, giữ khóa giá trị đã đặt; lưu từ điển và xuất RPY theo lô nền, vẫn hỗ trợ xuất ngay bằng tay. Tắt dịch thì không gọi bộ dịch trên mỗi Text.
- Áp dụng cách dùng texture GPU đã lưu của Ren’Py 7.7.1 cho Live2D trong runtime 7.6.3; giữ nguyên 17 runtime, dữ liệu game và Core đã nhập, không tải thêm SDK. Thêm mục Hiệu năng / FPS: chế độ mặc định, mượt, nhẹ, chỉnh tốc độ thoại và số đo khung hình từ engine.
- Kiểm tra FPS và gameplay trên điện thoại thực tế vẫn cần thiết.

## 0.2.58 — Hỗ trợ nhập Live2D Core cho Ren’Py
- Sửa đường tải thư viện Live2D Core Android ARM64 trong những engine Ren’Py có hỗ trợ Live2D; game WitchHunter 7.6.3 báo thiếu `libLive2DCubismCore.so` vì gói game PC chỉ có thư viện Windows/Linux x86.
- Thêm mục Plugin Renpy → Live2D Core để tự tìm ZIP SDK Native chính thức trong Download, gợi ý đúng nhóm API và hỏi xác nhận một lần; không cần giải nén thủ công. Phân biệt API cũ và mới, kiểm tra ELF ARM64, thư viện phụ thuộc, ký hiệu API và kích thước trang nhớ; lưu Core trong bộ nhớ riêng của plugin. Không chạy DLL Windows/Linux và không lấy thư viện native từ thư mục game.
- Chỉ nạp Core khi game thực sự sử dụng Live2D. Giữ nguyên 17 runtime hiện có, game và save. Không phân phối Core độc quyền trong APK; người dùng tự tải và chấp nhận điều khoản Live2D. Chưa kiểm chứng gameplay trên điện thoại thật.

## 0.2.57 — Nhận diện Ren’Py, nhật ký lỗi và thư mục bản dịch
- Ren’Py nhận diện ký tự Unicode trong thông tin engine, đọc thêm script_version.rpy và dấu hiệu họ Python. Bổ sung runtime ARM64 7.6.3, 7.7.3 và 7.8.7, nâng số runtime lên 17; ưu tiên đúng phiên bản hoặc bản vá tương thích cùng nhánh; giữ lựa chọn thủ công, không nhận nhầm họ Python.
- Thêm Nhật ký lỗi lần trước trong Cấu hình Ren’Py, TyranoScript, EasyRPG và ONScripter; lưu theo game, ghi tiến độ khởi chạy và kết quả thoát khi xác định được.
- Gom dấu nhận diện bản dịch của Yuri vào thư mục `Yuri` bên trong từng `Translations/patch-nguồn-đích/`, ngang hàng với dữ liệu đã dịch. TyranoScript giữ nguyên cây data/scenario; EasyRPG giữ các Map*.lmu, RPG_RT.ldb, RPG_RT.lmt và RPG_RT.ini riêng.
- Các dấu hợp lệ từ bản trước được chuyển sang thư mục Yuri khi cập nhật bản dịch; giữ nguyên dữ liệu game và file bản dịch chỉnh tay, không tự xóa file không xác định.
- Dịch trực tiếp, dịch tự động và chỉnh sửa trong Xưởng Việt hóa giữ nguyên hoạt động. Chưa xác nhận trên thiết bị Android thực tế.

## 0.2.56 — Cải thiện đọc ASAR và định dạng bản dịch gốc (bản đang kiểm tra)
- TyranoScript: nhận diện và liên kết app.asar nguyên vẹn, đọc HTML/JS/kịch bản và từng phần tài nguyên trực tiếp qua offset, không cần bung toàn bộ gói; hỗ trợ thư mục .asar.unpacked, nếu có.
- Dịch tên nhân vật và lựa chọn TyranoScript, kể cả tên tiếng Trung ngắn. Ưu tiên bản dịch lưu sẵn, chỉ cập nhật đối tượng đang hiển thị nếu kết quả trả về muộn; không sửa ID, đích lựa chọn, biểu cảm, mã game hoặc nội dung nằm trong ảnh. Tên đăng ký jname là khóa tra cứu nhân vật nên được giữ nguyên trong script và dịch phần hiển thị khi chơi.
- TyranoScript: tự lưu kịch bản .ks đã dịch đúng cây data/scenario vào Translations/patch-nguồn-đích của game, bao gồm game ASAR. Không ghi đè script gốc hoặc bản dịch chỉnh sửa bên ngoài. Nếu thư mục game chỉ đọc, dùng thư mục Translations trong Download/Yuri VNSVault.
- EasyRPG: tự xuất dữ liệu nhị phân LCF (.lmu, .ldb, .lmt) đã dịch riêng theo cặp ngôn ngữ. Từ điển riêng vẫn được dùng khi chơi; giữ nguyên dữ liệu gốc, đồng thời giữ JSON cũ để khôi phục tiến độ. Bản LCF UTF-8 kèm INI dành cho EasyRPG tương thích; không khẳng định dùng được trong RPG Maker Windows nguyên bản.
- Game Tyrano đã nhập ở bản cũ có thể đổi thư mục về game gốc để giữ save và bản dịch. ZIP/7z/RAR chứa ASAR chỉ cần mở lớp nén ngoài. Khi nguồn SAF không truy cập trực tiếp được, chỉ sao chép nguyên tệp ASAR, không giải nén nội dung.
- Chưa xác nhận gameplay trên thiết bị Android thực tế.

## 0.2.55 — Cải thiện TyranoScript và EasyRPG (bản đang kiểm tra)
- EasyRPG: mở bảng Dịch / Font ngay trong game, chọn model, bản dịch lưu sẵn/dịch câu mới, xuống dòng hội thoại, font gốc hoặc font thư viện và cỡ 10–14 px cho hội thoại tiếp theo. Đổi cặp ngôn ngữ ngay khi chưa nạp PO; nếu PO đã nạp, cặp mới hoặc gỡ toàn bộ PO áp dụng khi mở lại game để không trộn ngôn ngữ. Font mới chỉ xác nhận khi engine nạp thành công; ảnh chữ và font riêng của game có thể giữ nguyên.
- Nhận diện gói TyranoScript Electron `app.asar` trong thư mục game, nhập tệp ASAR trực tiếp, ZIP/7z/RAR và thư mục. Quét nhanh chỉ đọc header, giải nén game đã chọn vào thư mục của Yuri, hỗ trợ thư mục `.asar.unpacked`, giữ game gốc và save đã có.
- Bản dịch TyranoScript đã lưu được dùng ngay khi hiện thoại/lựa chọn, cả đoạn có nhiều dòng; chỉ gửi những câu chưa có bản dịch cho model. Khi bản dịch mới về muộn, cập nhật văn bản thuần đang đọc nếu vẫn đúng cảnh, không chạy lại lệnh game.
- Trainer TyranoScript: bố cục sidebar và thẻ nội dung giống RPG Maker, căn giữa, cuộn bằng ngón tay trong cả danh sách lẫn khung ngoài; giữ thao tác kéo/đổi kích thước và không kích hoạt lệnh game khi vuốt.
- Kiểm tra trên thiết bị Android thực tế vẫn cần thiết.

## 0.2.54 — EasyRPG tích hợp trong Yuri VNSVault
- Tích hợp native EasyRPG SDL3 ARM64 trực tiếp trong APK chính; không cần cài Yuri EasyRPG riêng. SDL3 dùng namespace Java/JNI riêng và tiến trình riêng, giữ nguyên SDL2 của RGSS. Import/đường dẫn, model, bản dịch PO và live, RTP đồ họa và save vẫn áp dụng theo từng game. Dữ liệu cũ được đồng bộ có kiểm tra nếu bản runtime 0.2.53 cũ vẫn còn cài.
- MV/MZ/XP/VX/VX Ace: chỉnh font và tỷ lệ chữ khi đang chơi cho chữ do engine vẽ (thoại, lựa chọn, menu, HUD); chỉnh Word Wrap trong menu Việt hóa. Chữ vẽ sẵn trong hình không thay đổi; với cửa sổ đã vẽ có thể cần mở lại cửa sổ hoặc sang trang mới.
- Làm mới menu trong game EasyRPG, TyranoScript và ONScripter theo phong cách Yuri/RPG Maker, nhóm điều khiển, Việt hóa, cài đặt, chức năng trò chơi; giữ các thao tác thực của engine và thông báo khi cần lưu/mở lại.
- Đồng bộ giao diện Trợ giúp/Việt hóa trong chi tiết game EasyRPG, TyranoScript và ONScripter theo các thẻ giống RPG Maker, với chức năng/model/hiển thị và tùy chọn thực sự được engine hỗ trợ.
- TyranoScript: ưu tiên dịch trực tiếp câu đang đọc trước các câu đón trước, dùng ngay bản dịch đã lưu và cập nhật câu văn bản thuần đang hiển thị khi kết quả về muộn; giữ nguyên mã điều khiển, lựa chọn và lệnh game. Cải thiện lọc nguồn tiếng Trung và thông báo lỗi model.
- Căn giữa bảng Trợ giúp trò chơi TyranoScript khi mở, giới hạn kéo/đổi kích thước trong vùng màn hình và tự điều chỉnh theo độ phân giải. Giữ nguyên các lệnh Trainer và điều khiển ảo.
- Kiểm tra trên thiết bị Android thực tế vẫn cần thiết.

## 0.2.53 — Dịch trực tiếp và cải thiện engine (bản đang kiểm tra)
- ONScripter: thêm dịch trực tiếp và đón trước trong phạm vi thoại/lựa chọn script UTF-8 Latin tương thích. Từ điển đã lưu luôn ưu tiên, dịch mới chạy nền không chặn render, giữ vị trí script/save. Có menu trạng thái, chọn model/cặp ngôn ngữ trong Xưởng và khởi chạy lại, cỡ chữ 85–120%; đo glyph tiếng Việt khi tự xuống dòng. Script/encoding chưa tương thích vẫn dùng bản gốc.
- TyranoScript: chỉnh font đã nhập, cỡ chữ và độ rộng xuống dòng trong game, giữ nguyên khung tùy chỉnh/ảnh chữ; lựa chọn lưu riêng từng game. Dịch trực tiếp và bộ lưu game riêng được giữ.
- Yuri EasyRPG: ứng viên runtime SDL3 ARM64 riêng, đọc thư mục game đã cấp quyền, dùng bản dịch PO + dịch thoại trực tiếp, font và xuống dòng an toàn, đồng bộ save LCF sau khi thoát. Gồm bộ 128 ảnh RTP thay thế CC BY 4.0, không gồm nhạc/âm thanh thương mại; chưa xác nhận APK native trên Android.
- EasyRPG WebAssembly: chỉ xác nhận khởi động khi có hình SDL hiển thị, hiển thị chẩn đoán màn đen và giảm lớp trung gian tải dữ liệu có cookie hợp lệ; không thay đổi engine khác.
- Giải nén game: tính tiến độ theo tổng kích thước giải nén thật khi đọc được metadata; khi chưa biết tổng, hiển thị số byte/tốc độ và tiến độ không xác định, không hiển thị 0% giả. Giữ nút Nền và hàng đợi.
- Giữ versionCode 1, chưa xác nhận gameplay/FPS trên thiết bị Android.

## 0.2.52 — Việt hóa thêm engine, chỉnh font và giải nén nền
- RPG Maker XP/VX/VX Ace: giới hạn khung thoại tự đổi kích thước theo chiều rộng canvas game, không để đầu/cạnh khung bị cắt. Tự xuống dòng theo độ rộng thật, thử giảm cỡ chữ có giới hạn khi không đủ hàng; giữ nguyên câu và mã điều khiển. Trang thoại thuần chữ đủ điều kiện có thể vẽ lại an toàn sau khi chỉnh kích thước.
- Menu Việt hóa RPG Maker: chọn font đã được nạp (gốc game, Noto Sans, Noto Serif, font nhập được chọn lúc mở game), chỉnh cỡ chữ 50–100%, bật/tắt tự xuống dòng và độ rộng Word Wrap 50–100% ngay khi chơi; lưu riêng từng game. Font nhập mới chưa nạp cần mở lại game.
- Ren’Py: thêm mục Font chữ trong menu khi đang chơi; chọn font gốc, font tích hợp hoặc font đã nhập từ thư viện Yuri. Thay font thoại/giao diện chuẩn tại runtime và lưu lựa chọn riêng từng game; không thay font ảnh/icon, FontGroup hoặc font đặc biệt của game. Cập nhật cả plugin để nạp lại runtime đã vá, không cần sửa game.
- Giải nén game: nút Nền ẩn bảng tiến độ, tiếp tục xử lý khi chuyển ứng dụng hoặc trở về màn hình chính; thông báo tiến độ/hủy, hàng đợi game nhập tiếp lần lượt, tự thêm game hoàn tất vào thư viện. Thư mục chưa hoàn tất không được quét vào thư viện. Nếu buộc dừng ứng dụng, Android có thể hủy tác vụ.
- TyranoScript: từ điển hiển thị ngay câu đã dịch, dịch trực tiếp thoại và lựa chọn qua model đã chọn, ưu tiên đoạn sắp đọc, giữ mã điều khiển; câu mới quá thời hạn chờ vẫn chơi tiếp và dùng bản dịch lần sau. Hỗ trợ font đã chọn, tra tài nguyên khác chữ hoa/thường bằng chỉ mục giới hạn và bỏ ghi nhận câu trùng. Sửa lỗi save chuẩn file/webstorage của TyranoScript bằng kho JSON riêng từng game, bảo vệ save cũ, đọc đúng save PC của project ở thư mục ngoài resources/app (chỉ đọc, sao chép vào kho riêng) và không tự khởi tạo lại dữ liệu khi lỗi.
- EasyRPG (2000/2003): trích xuất database, hội thoại bản đồ, lựa chọn và sự kiện chung/chiến đấu; áp dụng bản dịch đã lưu bằng gói PO riêng khi khởi chạy, không ghi vào LCF gốc. Mở lại game sau khi cập nhật từ điển; chưa dịch trực tiếp khi chơi. Tối ưu chỉ mục tài nguyên và đọc LCF theo phần cần thiết, kiểm tra dự án/engine trước khi chạy và báo rõ lỗi khởi động. Hỗ trợ RTP 2000/2003 do người dùng cung cấp trong game/RTP hoặc Download/Yuri VNSVault/RTP/EasyRPG, không tải tài nguyên thay người dùng.
- ONScripter: áp dụng từ điển đã lưu trước khi vẽ lời thoại/lựa chọn chuẩn trên script ASCII/Latin UTF-8 phù hợp, hỗ trợ font Việt; giữ vị trí script và save gốc. Các script/encoding đặc biệt chưa tương thích sẽ báo và dùng game gốc; chưa dịch trực tiếp khi chơi. Khởi chạy native một lần ngoài luồng giao diện, giữ context đồ họa khi chuyển ứng dụng bình thường và giải phóng chờ âm thanh khi thoát; cần xác nhận trên máy thật.
- Không đổi mã game, dữ liệu gốc hoặc save. Kết quả mô phỏng khung thoại tràn và tùy chỉnh đang chơi đã đạt; cần xác nhận trên thiết bị Android thực tế.
- Giữ versionCode 1 và chữ ký cũ.

## 0.2.51 — Thông báo cập nhật nhanh hơn và hiển thị bản dịch RPG Maker
- XP/VX/VX Ace: ưu tiên bản dịch có sẵn trước khi vẽ menu khởi động và hội thoại, không dùng cache chữ gốc nếu đã có bản dịch. Việt hóa trực tiếp các lựa chọn xác nhận Yes/No và hướng dẫn phím F5 chuẩn; bản dịch đã hiệu đính luôn ưu tiên.
- Tự gắn font Noto Sans có đủ dấu tiếng Việt làm dự phòng khi font gốc/font nhập không hỗ trợ, chỉ dùng cho chữ Việt cần hiển thị; giữ font đã chọn nếu hỗ trợ tiếng Việt. Không sửa font hoặc dữ liệu trò chơi gốc.
- Kiểm tra phiên bản GitHub ngay khi mở ứng dụng (giới hạn chống gửi trùng khi chuyển cửa sổ), lặp khoảng 10 phút khi Yuri đang mở; bỏ cache 12 giờ cũ.
- Thông báo nổi khi thoát ứng dụng: kiểm tra nền theo chu kỳ tối thiểu 15 phút, Android có thể trì hoãn; thay thế lịch 1 giờ từ phiên bản cũ. Không dùng Firebase, không yêu cầu dịch vụ chạy thường trực và không tự cài APK.
- Giữ kiểm tra thủ công, nội dung cập nhật chính thức, quyền thông báo và chống báo trùng. Nếu GitHub giới hạn truy cập sẽ tạm lùi theo thời gian máy chủ, không gửi yêu cầu liên tục.
- XP/VX: dịch đón trước ngay lúc interpreter chuẩn bị sự kiện, ưu tiên sự kiện chính/common event đang chạy thay vì sự kiện song song; giữ ngân sách quét rất nhỏ. Bản dịch từng dòng được áp dụng ngay ở lần hiển thị đầu hoặc cập nhật trang thoại an toàn khi từng dòng trả về, không đợi toàn đoạn dịch xong. Không chặn khung hình, không dịch lại câu đã lưu.
- Tự xuống dòng cả đoạn đã Việt hóa sẵn trong Data lẫn đoạn tra từ điển, đo phần nhìn thấy của hộp thoại XP/VX/VX Ace; giữ mã điều khiển và giới hạn trang hiện tại. Giữ font Việt đồng nhất cả khi game tự vẽ từng ký tự; tránh cắt trái khi hộp thoại tùy chỉnh căn giữa.
- Khắc phục nguy cơ mất tín hiệu resume khi chuyển ứng dụng: đồng bộ mutex/condition của RGSS, khôi phục đúng context GL cũ và chờ bề mặt có giới hạn. Không khởi động lại game khi trở về.
- Bổ sung checkpoint native trước Ruby, bảo vệ đọc Marshal và giải nén script, tự thử cấu hình khởi chạy an toàn hơn ở lần mở tiếp theo nếu thoát lỗi trước Ruby. Kiểm tra gói script Träumerei Chapter 1 (142 section, giải nén hợp lệ); chưa xác định chính xác lý do status=1 trên máy Android.
- Biên dịch lại engine ARM64, versionCode 1 và chữ ký cũ. Cần xác nhận trực tiếp trên điện thoại.

## 0.2.50 — Tối ưu native RGSS, save và hiển thị thoại đã dịch
- Sửa crash native khi khởi chạy game có tên UTF-8/ANSI trong Game.ini: kiểm tra UTF-8 trước khi dò encoding, kiểm tra kết quả iconv_open trước khi chuyển mã và có phương án Windows-1252 chỉ cho tên hiển thị. Log Traumerei Chapter 1 chỉ ra SIGSEGV trong libiconv / Config::readGameINI; đã kiểm tra lại đúng byte tiêu đề trên máy phát triển, không sửa file Game.ini của game.
- RPG Maker XP/VX/VX Ace: mở trực tiếp tệp save/ảnh save mới theo đường dẫn hiện tại, không quét lại toàn bộ cache tài nguyên khi đang chơi. Giữ cache tĩnh cho Graphics/Audio/RTP, không tạo save giả, không sửa dữ liệu game.
- Dùng bản dịch đã lưu với biến thể CRLF/LF và dấu xuống dòng cuối, giữ nguyên mã điều khiển và dấu phân trang. Nhận thay đổi file từ điển được ghi nguyên tử kể cả kích thước và thời gian giống nhau. Ưu tiên câu đã dịch trước lần vẽ thoại.
- Giảm kiểm tra lặp trên bitmap không có vùng chữ cần cập nhật, tránh đo glyph khi cửa sổ thoại vẽ từng ký tự. Không chặn luồng game để đợi model dịch; không dịch lại câu có bản dịch hợp lệ.
- Sửa chờ hộp thoại SDL để không mất tín hiệu khi đóng nhanh hoặc khi Activity kết thúc; bổ sung chẩn đoán lỗi Ruby nghiêm trọng và thời gian khung trợ giúp bất thường.
- Đối chiếu cách tìm tài nguyên của mã nguồn mở JoiPlay mkxp, cấu hình RPG Maker trong bộ nguồn anh cung cấp; không đưa mã giải ngược vào repo, không tự thay runtime Ruby của game.
- Giữ versionCode 1, chữ ký cũ; cần kiểm tra thiết bị Android thực tế để xác nhận độ mượt và crash cụ thể.

## 0.2.49 — Dịch đón trước và giảm tải RPG Maker XP/VX/VX Ace
- Thông báo nổi Android: xin quyền thông báo sau quyền bộ nhớ, kiểm tra nền định kỳ khoảng 1 giờ khi có mạng (Android có thể trì hoãn); một thông báo mỗi phiên bản. Có thể tắt trong Cài đặt; chạm thông báo để xem nội dung và tải, không chạy dịch vụ thường trực.
- Bổ sung cùng phiên bản: tự kiểm tra bản ổn định trên GitHub Releases khi mở Yuri; hiển thị phiên bản đang dùng, phiên bản mới, dung lượng và nội dung cập nhật, nút Tải cập nhật / Chi tiết / Để sau. Có kiểm tra thủ công và bật/tắt trong Cài đặt → Thông tin cập nhật; không tự tải hoặc cài APK.
- Bản dịch đã lưu hoặc đã dịch trước được dùng ngay ở lần vẽ đầu; không mất câu vừa dịch khi thay chỉ mục từ điển lớn. Giữ phản hồi nhỏ có giới hạn dù người chơi chuyển sự kiện/bản đồ. Dịch trực tiếp và tự động đều ưu tiên sự kiện sắp gặp, hội thoại hiện tại được ưu tiên cao nhất.
- ML Kit dịch đón trước theo nhóm tối đa 6 câu, dừng nhóm sau câu đang xử lý nếu hội thoại thay đổi; lưu tiến độ một lần mỗi nhóm thay vì ghi cả từ điển sau từng câu. Hạn chế quét bản đồ, truy vấn font, tăng tốc trao đổi bản dịch; giữ nguyên mã điều khiển và lựa chọn ngôn ngữ.
- Trainer chỉ quét bảng biến/trang bị khi mở giao diện hoặc có lệnh mới, vẫn áp dụng giá trị đã khóa khi đóng. Tách checkpoint bản dịch khỏi việc xuất toàn bộ Data khi tự động dịch: vẫn lưu tiến độ, đồng bộ/xuất theo cụm và lúc kết thúc.
- Tham khảo luồng dịch nguyên câu trước vẽ chữ của Tsumigeya và tùy chọn hiệu năng mkxp-z. Kiểm thử fixture với 16.430+ câu; chưa xác nhận FPS/tốc độ ML Kit trên điện thoại. Với câu thực sự chưa dịch, không hứa xuất hiện ngay nếu model chưa trả kết quả hoặc thiếu model.
- Giữ versionCode 1, chữ ký cũ.

## 0.2.48 — Giảm lag RPG Maker và tương thích save tùy chỉnh
- XP/VX/VX Ace: tái sử dụng kết quả tra từ điển/đo chữ, giảm tải khi cập nhật từ điển lớn trong vòng vẽ game; chia việc lập chỉ mục thành nhiều khung, giữ bản dịch đang đọc và lựa chọn. Bản dịch câu thoại hoặc chữ vừa hiển thị được chuyển qua phản hồi nhỏ trước khi đồng bộ cả từ điển.
- Dịch trực tiếp: giảm đọc JSON/IPC lặp khi không có thay đổi, ưu tiên câu hiện tại và chữ mới thấy trước nội dung dự đoán, chỉ dịch một câu dự đoán mỗi lần; giới hạn đồng bộ toàn bộ từ điển và xuất Data nền để giảm tranh CPU/I/O. Giữ mã điều khiển, model, dữ liệu dịch.
- Tương thích save XP/VX/VX Ace: xử lý tên thư mục/save Windows theo đường dẫn đã xác minh, nhất là .cdat đang tồn tại; đọc/ghi cùng tệp cũ thay vì tạo slot trùng, làm mới cache ảnh save native khi cần. Bổ sung thuộc tính Windows ẩn/archive cho save hiện có, không thay quyền hay dữ liệu file. Không tạo save giả khi tệp thực sự bị thiếu.
- Kiểm thử mô phỏng hơn 16.000 bản dịch và các đường đọc/ghi save, chưa xác nhận The Witch’s House 1.09a trên Android hoặc đo FPS thực tế. Khi cần chẩn đoán tiếp, nhật ký phân biệt đường đọc save và trạng thái tệp có thật.
- Giữ versionCode 1, chữ ký cũ và các tính năng v0.2.47.

## 0.2.47 — Dịch trực tiếp, hiệu năng RPG Maker và Fonts
- ML Kit tự nhận diện nguồn theo từng câu, dùng ngữ cảnh khi câu ngắn hoặc chưa đủ rõ; hỗ trợ nội dung nhiều ngôn ngữ. Thiếu gói ngôn ngữ hoặc chưa nhận diện được một câu không chặn các câu khác. Chọn nguồn cụ thể thì bỏ qua văn bản nhận diện chắc chắn thuộc ngôn ngữ khác, giữ nguyên nội dung kỹ thuật.
- RPG Maker XP/VX: không khóa vòng cập nhật khung thoại 12–35 giây khi chưa có bản dịch. Hiển thị câu gốc ngay, cập nhật bản dịch đến sau khi trang thoại còn phù hợp; giữ mã điều khiển, lựa chọn và tiến trình game.
- Fonts: tích hợp Noto Sans, Noto Serif có dấu tiếng Việt, quản lý/nhập TTF hoặc OTF, chọn riêng từng game RPG Maker MV/MZ/XP/VX/VX Ace và Ren’Py, có tùy chọn giữ font gốc. Không ghi đè font trong game.
- Kiểm thử máy phát triển xác nhận các đường xử lý trên; chưa xác nhận gameplay trực tiếp trên Samsung Galaxy A17 5G.
- Bỏ bước chặn khởi chạy để tải ngôn ngữ/model dịch cho RPG Maker và Ren’Py. Game mở bình thường, sử dụng bản dịch đã lưu hoặc nguyên bản nếu model chưa có. Người dùng vẫn có thể kiểm tra/tải model khi chủ động chọn dịch; không tự bật hộp thoại yêu cầu tải khi đang chơi.
- RPG Maker XP Pokémon Essentials: xử lý đường thoại riêng ghép nhiều dòng bằng dấu cách, dùng bản dịch đã lưu theo từng dòng và giữ nguyên dữ liệu/lệnh sự kiện; bổ sung nhận dạng hàm hiển thị toàn câu.
- XP/VX/VX Ace: thêm chẩn đoán số mục từ điển đã nạp, chế độ và hook thoại thực tế; nhật ký chỉ lấy module, symbol và địa chỉ tương đối của luồng native bị lỗi trên Android 12+, không lấy bộ nhớ thô hoặc data game.
- Khi lần chơi trước gặp native crash sớm trước Ruby, lần khởi chạy thường tiếp theo thử bỏ quét toàn bộ hoặc dùng thông số renderer an toàn hơn (không tắt Việt hóa, không tự khởi chạy lại, không thay file game/save/RTP). Đây là hướng phục hồi thử nghiệm; không khẳng định đã sửa dứt điểm native crash Pokémon Rizu nếu chưa thử trên máy thật.
- Giữ versionCode 1 và chữ ký cũ.

## 0.2.46 — Hoàn thiện RPG Maker XP/VX/VX Ace, nhập RTP và Word Wrap
- RTP RPG Maker XP: chấp nhận riêng dòng thư mục Inno Setup không kèm kích thước, đối chiếu an toàn với danh sách file, giữ RTP đang dùng nếu lỗi. Tái hiện lỗi bằng chính `xp_rtp104e.exe` người dùng cung cấp; bản sửa nhập 881 tệp, 21.310.413 byte trên máy kiểm thử.
- Nhập trò chơi: khi ZIP/RAR/7z không chứa game trực tiếp, tìm bộ cài tự giải nén RPG Maker XP/VX/VX Ace chứa CAB độc lập. Đọc CAB bằng cabextract ARM64 1.12, không chạy EXE Windows, kiểm tra đường dẫn/kích thước, giải nén vào thư mục tạm, nhận đúng engine và dọn bản sao bộ cài sau khi xác minh. Hỗ trợ tên ASCII/UTF-8; không giải nén bộ cài đa phần hoặc định dạng EXE không phải CAB.
- Tái hiện bằng file Creepypasta Land RAR của người dùng: bên trong chứa EXE CAB, giải nén 1.213 tệp/515.411.460 byte và nhận đúng RPG Maker VX Ace (không phải VX). Không đưa file game hoặc RTP vào mã nguồn.
- RPG Maker XP/VX/VX Ace: trích xuất đồng thời Data rời và archive RGSS, nhận đúng tên không phân biệt hoa thường; giữ ưu tiên Data rời. Không bỏ sót map chỉ vì game có sẵn một phần database rời. Bản dịch đã lưu giữ nguyên, bấm Trích xuất để bổ sung văn bản còn thiếu.
- Sửa hiển thị thoại XP/VX với chuỗi legacy có dấu câu UTF-8 và phương thức `start_message`/`refresh` private; không nhầm custom `process_all_text` của VX là fiber VX Ace. Cho phép đọc dòng text US-ASCII hợp lệ vào từ điển, nhưng không xuất đè chuỗi có encoding không tương thích. Khi chọn dịch trong game, thoát chế độ chỉ hiện nguyên bản, giữ lựa chọn song ngữ nếu đã đặt.
- Sửa đọc/ghi save RGSS tùy chỉnh: nếu bộ đọc native không tìm thấy tệp, thử đọc tệp save thực trong thư mục game theo tên khớp duy nhất (kể cả .cdat), không tạo dữ liệu save giả hoặc đụng file game khác. Hỗ trợ sao lưu/phục hồi .cdat trong thư mục save. Kiểm thử mô phỏng đạt; chưa xác nhận trực tiếp The Witch’s House 1.09a trên Android.
- XP Pokémon Essentials: nhận thêm `Data/messages_core.dat`, `Data/messages_game.dat`, chỉ đọc giá trị hiển thị (không sửa khóa tra cứu). Bản dịch script/map được áp dụng trước khi game thay biến `{1}`. Xuất DAT gốc với giá trị thay được an toàn; giá trị dùng chung object với khóa vẫn dịch bằng từ điển khi chơi. File Pokémon Rizu của người dùng tăng từ 1.976 lên 15.813 mục, không có lỗi trích xuất. Kiểm thử xuất DAT bằng dữ liệu mẫu giữ toàn bộ khóa tra cứu hai bảng.
- RPG Maker XP/VX/VX Ace: nhận thêm database tùy chỉnh có phần mở rộng native tương ứng (.rxdata/.rvdata/.rvdata2) hoặc .rbdata khi xác minh được cấu trúc Ruby Marshal và trường văn bản hiển thị; bổ sung thuật ngữ System::Terms của VX và đọc chuỗi tiếng Nhật CP932 legacy vào từ điển (không ghi UTF-8 đè encoding cũ). Không quét bừa file script/save/config hoặc dữ liệu không nhận diện.
- Tăng lọc mã Ruby, lệnh script/plugin, khóa tài nguyên và chuỗi định danh; kiểm tra cả bản dịch đầu ra, giữ nguyên biến, mã điều khiển, đường dẫn, ký hiệu và xuống dòng. Bản dịch cũ được kiểm tra lại; không xóa từ điển hoặc sửa Data gốc.
- Word Wrap RPG Maker: XP/VX đo độ rộng chữ thực, không tính mã màu \C[n] như văn bản; MV/MZ đo theo cỡ chữ thay đổi trong câu, giữ nguyên mã, ngắt trang và tọa độ riêng của plugin. Không tự chia trang XP/VX nếu có nguy cơ làm đổi trình tự sự kiện game.
- Chưa kiểm tra trực tiếp trên thiết bị Android của người dùng.

## 0.2.45 — Ren’Py 7.3.5 và icon mới
- Bổ sung runtime Ren’Py 7.3.5 ARM64 chính thức từ SDK/RAPT, với lớp tương thích SDL/JNI tách thư viện và tiến trình riêng trong cùng plugin Yuri. Tổng 14 runtime. 7.3.5 đang thử nghiệm; Ren’Py 7.1.3 bản Android gốc và APK được cung cấp không chứa ARM64, chưa có trong Yuri. Game 7.1.x có thể chủ động thử 7.3.5, không tự động thay engine.
- Thay icon ứng dụng chính, Plugin Ren’Py và icon nổi đồng bộ bằng hình anh cung cấp. Giữ nguyên dữ liệu, chữ ký và versionCode.
- Khi bật dịch trực tiếp bằng ML Kit hoặc model offline, kiểm tra và yêu cầu tải đủ model trước khi khởi chạy Ren’Py hoặc RPG Maker. Nếu thiếu model, hỏi Tải ngôn ngữ/Model hoặc Có, vào game bằng bản dịch đã lưu/văn bản gốc (chỉ phiên chơi đó), không thay đổi lựa chọn đã lưu. Hủy thì không mở game. Nguồn tự nhận diện sẽ yêu cầu chọn gói ngôn ngữ gốc mà không đổi nguồn trích xuất.
- RPG Maker MV/MZ, XP/VX/VX Ace: thêm thanh chỉnh Word Wrap 50–100% theo chiều rộng vùng chữ gốc, lưu theo game trong Xưởng Việt hóa và Trợ giúp RPG Maker; mặc định 100%, giữ mã game, bản dịch và bố cục gốc.
- Nhập ZIP/7z/RAR/APK từ tệp đã chọn: ưu tiên descriptor có thể đọc trực tiếp, không phải sao chép cả file vào cache; ZIP dùng bộ đọc seekable và buffer lớn, kiểm tra CRC/kích thước, hiển thị MB/s và phần trăm khi biết tổng dung lượng. Kiểm thử file RAR thực của người dùng, 597.966.058 byte: giải nén 19.846 tệp, 685.477.512 byte, nhận RPG Maker XP; tối ưu chỉ mục giảm 48,77 giây xuống 23,93 giây trên máy kiểm thử. ZIP mẫu 64 MiB nhanh khoảng 2 lần so với luồng cũ (chưa đo trên điện thoại).
- Hỗ trợ nhập mật khẩu ZIP (ZipCrypto/AES), 7z (AES), và RAR (Junrar 8.1.0, giới hạn bộ nhớ và không hỗ trợ nhập riêng file nén nhiều phần); mật khẩu chỉ dùng cho lần giải nén và không lưu. RAR dùng một bộ đọc mới cho cả có và không có mật khẩu, không dùng bộ đọc dự phòng. APK chỉ trích xuất dữ liệu game, không cài APK.
- Nhập RTP XP/VX/VX Ace: tách cảnh báo của bộ đọc Inno Setup khỏi danh sách tài nguyên, đối chiếu tên tệp không phân biệt chữ hoa/thường nhưng vẫn kiểm tra kích thước, ghi nhận lỗi cụ thể; không chạy bộ cài EXE và chỉ cài tài nguyên đã xác minh, giữ RTP đang dùng nếu lỗi.
- Kiểm tra tương thích trên thiết bị Android thật vẫn cần xác nhận.

## 0.2.44 — Ren’Py trích xuất script gốc và điều khiển chuột
- Xưởng Việt hóa đọc script .rpy, .rpyc (RPYC1/RPYC2) và script đóng gói .rpa (RPA 2/3) mà không chạy mã Python của game; trích hội thoại, lựa chọn và văn bản giao diện nhận diện được. Tự nhận diện đọc gốc; nếu chọn ngôn ngữ cụ thể, ưu tiên tl tương ứng nếu có, nếu không dùng gốc, không trộn tl khác.
- Catalog cũ thiếu script sẽ được quét lại; giữ nguyên từ điển và tiến độ dịch. Plugin chọn nguồn khi chơi theo cùng quy tắc. Game archive 1,5 GB do người dùng cung cấp đọc được 39.586 chuỗi tiếng Anh từ 6 script, không báo lỗi đọc trên máy kiểm thử (~17 giây sau tối ưu).
- Xuất bản dịch .rpy theo từng tên script/chương trong tl/vietnamese, cả script đóng gói; giữ nguyên khóa old và ID translate có sẵn. Với thoại chỉ có AST biên dịch không xác minh được ID, sử dụng từ điển lúc chạy, không tự bịa ID hoặc sửa mã game. Hỗ trợ nguồn đã chọn sang tiếng Việt.
- RPG Maker MV/MZ, XP/VX/VX Ace: con trỏ mũi tên tự ẩn sau 3 giây không thao tác, hiện lại khi chạm/di chuyển; chạm vùng game chỉ di chuyển, nút L/M/R thực hiện nhấp chuột. Giữ nút khi kéo, không gửi nhấp ngoài ý muốn.
- Chưa xác minh chơi lâu trên Android vật lý; giữ nguyên chữ ký và versionCode = 1.

## 0.2.43 — Ổn định MV/MZ, con trỏ và Plugin Renpy
- Sửa lỗi nhận nhầm phiên bản Ren’Py: ưu tiên runtime thật từ thư mục `renpy/`, chỉ dùng `game/script_version.txt` khi không tìm được metadata engine. Ví dụ script 7.4.5 nhưng engine 8.2.3 sẽ chọn 8.2.3.
- Thêm mục Plugin Renpy ở Chi tiết tác phẩm, Cấu hình và Cài đặt: kiểm tra phiên bản engine/script, chọn tự động hoặc chọn một trong các runtime, lưu riêng từng game; yêu cầu plugin cùng phiên bản ứng dụng.
- RPG Maker MV/MZ: giảm nguy cơ Android báo không phản hồi khi tải game và mở Việt hóa. Đọc/chuẩn bị bản dịch ngoài luồng giao diện, dùng bản chụp từ điển theo phiên bản, không tải lại toàn bộ từ điển mỗi 1,5 giây; chỉ cập nhật phần thay đổi, giữ tiến độ.
- Xử lý WebView gặp sự cố không tự tải lại hoặc xóa dữ liệu game; giảm thao tác ghi lặp bản sao từ điển.
- Sửa nút con trỏ RPG Maker MV/MZ và XP/VX/VX Ace: con trỏ hiện khi bật và giữ vị trí sau khi nhả, di chuyển, nhấp, kéo và giữ mở menu chuột phải; vẫn dùng được khi ẩn phím ảo. Bổ sung cụm L/M/R bo góc phía dưới màn hình, gửi nút trái/giữa/phải tại vị trí con trỏ; tự ẩn khi tắt chế độ con trỏ.
- APK và companion giữ chữ ký chiuaquang và versionCode = 1; kiểm thử trên Android vật lý vẫn cần xác nhận.

## 0.2.42 — Điều khiển RPG Maker, bổ sung Ren’Py và ổn định dịch
- Thay nút ba gạch, menu danh sách trắng MV/MZ và menu ngăn kéo XP/VX/VX Ace bằng biểu tượng tay cầm tròn và cụm điều khiển nổi nhỏ ở cạnh màn hình. Bật/tắt con trỏ, ẩn/hiện phím, 4D/8D, chỉnh phím và bàn phím nhanh; nút khởi động lại riêng ở góc dưới khi mở cụm điều khiển. Các công cụ Việt hóa, Trainer, âm thanh, xoay màn hình và thoát nằm trong bảng icon công cụ; không che toàn bộ màn hình lúc chơi.
- Bố cục phím mặc định mới gồm Enter/Escape dạng chữ nhật, D-pad tách bốn hướng và Z/X/Shift Left/Space dạng tròn. Bản nâng cấp chỉ tự cập nhật bố cục mặc định nguyên vẹn của bản cũ; giữ các phím tự chỉnh và bố cục trống. Có thể chọn lại bố cục cổ điển hoặc mặc định mới trong trình chỉnh phím.
- Trình chỉnh phím có lưới và cụm nút tròn di chuyển được: tạo phím, chỉnh phím đã chọn, hoàn tác, lưu, hủy. Có thể đổi nhãn, kích thước, độ mờ, xóa. Hủy không ghi đè cấu hình cũ; hoàn tác giới hạn 40 thao tác.
- Dùng đúng biểu tượng Material Design Icons nguồn mở tương ứng với tay cầm, con trỏ, ngôi sao, bàn phím và trình chỉnh phím; bố cục menu lệch hàng gọn, không che màn hình bằng bảng trắng. Hỗ trợ nút tròn, chữ nhật, bo góc, kích thước hai chiều, rung và đường căn chỉnh.
- Bỏ nút “Trợ giúp trò chơi” trùng lặp trên MV/MZ; mở Trainer từ bảng công cụ thống nhất. Giữ nguyên bản dịch, cấu hình, save và model đang chọn.
- Tích hợp sơ đồ bàn phím ABC/123 từ Joipad MIT (JoiPlay), thêm trang phím F1–F12 và phím điều hướng, hỗ trợ cả Web và SDL; dùng một số biểu tượng mã nguồn mở, giữ ghi công và giấy phép.
- Xưởng Việt hóa và dịch trực tiếp: bảo toàn mã điều khiển và xuống dòng, nhận từng ID hợp lệ từ Index-Translate, thử lại riêng câu lỗi và dịch các đoạn chữ giữa mã nếu cần. Giữ nội dung đã dịch, tiếp tục các câu khác; lỗi mạng/xác thực/quota vẫn được xử lý an toàn.
- Ren’Py Plugin: bổ sung 5 runtime ARM64 chính thức 7.5.3, 7.7.1, 8.3.3, 8.3.4, 8.5.0, tổng 13 phiên bản; chọn đúng phiên bản patch trước khi cân nhắc fallback cùng nhánh. Gói mới ở mức thử nghiệm tương thích, chưa xác nhận chơi trên điện thoại thật. 7.1.3 không có ARM64 trong bản phát hành chính thức, 7.3.5 cần lớp tương thích SDL/JNI cũ riêng.
- Giữ chữ ký chiuaquang và versionCode = 1. Cần xác nhận trải nghiệm thiết bị thực tế.

## 0.2.41 — Tùy chỉnh phím ảo RPG Maker và bản dịch vừa khung
- RPG Maker MV, MZ, XP, VX và VX Ace: mở menu điều khiển trong game → Tạo / chỉnh phím ảo. Thêm phím chữ A–Z, số 0–9, phím chức năng và phím đặc biệt; kéo vị trí theo lưới, chỉnh kích thước/độ trong suốt, xóa, đặt lại hoặc hủy thay đổi; lưu riêng từng trò chơi.
- Bàn phím nhanh mở trong game, không cần khởi động lại; giữ chức năng ẩn/hiện phím ảo. Phím MV/MZ đi vào bộ nhận sự kiện bàn phím Web, phím XP/VX/VX Ace đi vào runtime SDL; nhả phím khi thoát hoặc ẩn để tránh kẹt phím.
- Việt hóa: cải thiện xử lý bản dịch dài trong ô chữ RPG Maker, giảm cỡ chữ khi cần, bảo toàn mã điều khiển và vị trí canh chữ; không cắt bớt nội dung dịch chỉ vì khung nhỏ.
- Nhập JSON/CSV/TSV lớn xử lý theo luồng (tệp nguồn tối đa 128 MiB, từ điển nội bộ tối đa 32 MiB), tách chế độ nhập lại cùng game và dùng cho game khác; giữ bản dịch đã sửa, lọc câu phù hợp khi nhập khác game và không ghi đè dữ liệu game gốc.
- Duy trì chữ ký chiuaquang và versionCode = 1. Kiểm tra trên điện thoại thật vẫn cần xác nhận theo từng game.

## 0.2.40 — Hoàn thiện lời thoại Ren’Py và giao diện trợ giúp
- Xưởng Việt hóa Ren’Py ưu tiên localization tiếng Anh, đọc câu thoại theo câu/lệnh hoàn chỉnh thay vì chỉ theo dòng vật lý. Bổ sung các câu nhiều dòng bị bỏ sót; giữ ID translate, mã điều khiển, câu đã dịch và các chỉnh sửa hiện có.
- Sau khi cập nhật, nút Trích xuất tìm bổ sung câu thiếu bằng bộ đọc mới. Dùng bản dịch và tiến độ đã lưu; không dịch lại các câu đã có. Catalog được cập nhật theo schema Ren’Py, không yêu cầu quét lại các lần mở sau nếu dữ liệu hợp lệ.
- Ghi nhận các câu thực tế nhìn thấy khi chơi (kể cả thoại do game tạo động), lưu cục bộ theo game/ngôn ngữ để bổ sung vào Xưởng Việt hóa. Với lời thoại chỉ có .rpyc, vẫn đưa câu đã gặp khi chơi vào Xưởng, không lấy nhầm ngôn ngữ nguồn hoặc sửa file biên dịch. Không gửi dữ liệu ghi nhận tới dịch vụ mạng nếu chỉ dùng bản dịch sẵn.
- Tăng khả năng nhận dạng bản dịch đã lưu trong Ren’Py, kể cả khi văn bản hiển thị được ghép hoặc ngắt dòng, khi xem lịch sử lời thoại. Ưu tiên chính xác và bảo toàn biến/tag; chỉ cập nhật chữ khi có bản dịch hợp lệ, không chạy lại sự kiện hoặc sửa save.
- Trợ giúp Ren’Py dùng bố cục tương đồng RPG Maker: các nhóm chức năng, Trainer, dịch trực tiếp/model và cặp ngôn ngữ; giữ lựa chọn từng game.
- Cài đặt → Thông tin cập nhật: thẻ phiên bản đang dùng, danh sách phiên bản gọn, mở từng phiên bản để xem đầy đủ ghi chú; vẫn đọc lịch sử từ Ver.md ngoại tuyến và có liên kết GitHub Releases.
- Giữ chữ ký chiuaquang và versionCode = 1 cho cả hai APK. Cập nhật plugin Ren’Py cùng phiên bản để dùng cải tiến hiển thị và thu thập thoại. Cần thử lại trên điện thoại với game thực tế.

## 0.2.39 — Data Việt hóa RGSS, đồng bộ Models và lịch sử cập nhật
- RPG Maker XP / VX / VX Ace: xuất dữ liệu Ruby Marshal thật (.rxdata / .rvdata / .rvdata2) trong Translations/patch-<nguồn>-<đích>/Data của từng game. Không tạo JSON công khai mới; từ điển chạy nội bộ. JSON cũ chỉ dọn sau khi xuất Data thành công và xác nhận tất cả mục còn trong bộ nhớ riêng; nếu có sửa khác, giữ để tránh mất dữ liệu. Dùng lại từ điển đã lưu; tự cập nhật ở nền khi dịch thêm trong xưởng, khi rời game RGSS hoặc xuất bằng nút “Xuất Data đã Việt hóa”.
- Hỗ trợ đồng thời Data rời và tài nguyên chuẩn bên trong Game.rgssad / Game.rgss2a / Game.rgss3a. Kiểm tra cấu trúc Marshal, giới hạn dung lượng, mã điều khiển, tham chiếu dùng chung và ngữ cảnh trước khi ghi nguyên tử. Không sửa Data, Scripts, save hay archive gốc; không chép đè lên Data đang chạy để tránh văng game. Các chữ do script tự dựng hoặc TES/WFcrypt vẫn dùng từ điển khi chơi, không giả vờ xuất được kho TES tùy biến.
- RGSS: ưu tiên chữ do script vẽ trong bảng nhiệm vụ, điểm đến, thông tin, trạng thái. Dùng lại bản dịch đã lưu và cập nhật ngay vùng chữ đang hiện nếu bitmap/cảnh vẫn an toàn; không gọi lại refresh hoặc chạy lại sự kiện. Giới hạn hàng đợi và giảm tra cứu lặp để hạn chế lag. Đo chiều rộng/chiều cao khung thoại hiển thị thực tế (không chỉ bitmap), chừa padding và phần cuộn; khung nhiều dòng tự xuống dòng, ô một dòng giữ kích thước, không vẽ đè nội dung khác. Dùng nhãn Việt chuẩn Save → Lưu game và Cancel → Hủy trong menu Anh–Việt khi thiếu bản dịch hoặc gặp lỗi dịch máy đã biết; chế độ bản dịch không chèn thêm tiếng Anh. Custom bitmap không xác định an toàn dùng bản dịch ở lần vẽ tiếp theo.
- Icon Yuri XP/VX/VX Ace mặc định gần góc trên phải, tránh FPS và nút tay cầm. Kéo thả để di chuyển, nhớ vị trí theo game, chạm để mở menu.
- MV/MZ dùng cùng hộp Trợ giúp RPG Maker với XP/VX/VX Ace: bật Việt hóa, Trainer, tự dịch, chọn model, hiển thị bản dịch, xuống dòng và cỡ chữ.
- Nhớ model cụ thể cho từng game giữa Xưởng Việt hóa, Trợ giúp và khi chơi; cài đặt Models là mặc định của game chưa chọn. Không tự đổi model khi bắt đầu tiến trình hoặc mở game; giữ cặp ngôn ngữ và chế độ dịch đã lưu.
- Khi thiếu dữ liệu ML Kit hoặc model GGUF ngoại tuyến, hiển thị yêu cầu tải/kiểm tra trước khi bắt đầu dịch. Có thể tiếp tục dùng từ điển đã lưu; không gửi văn bản sang model khác. Google ML Kit của plugin Ren’Py dùng kho model riêng của plugin.
- Mục Cài đặt → Thông tin cập nhật hiển thị phiên bản đang cài, toàn bộ lịch sử và nội dung cập nhật từ Ver.md, đọc ngoại tuyến; nút GitHub Releases để kiểm tra bản phát hành mới.
- Giữ chữ ký chiuaquang và versionCode = 1. Cần cập nhật cả plugin Ren’Py khi dùng cải tiến kiểm tra model trên engine này. Kiểm tra trên Android thực tế vẫn cần thiết.

## 0.2.38 — Sửa bản dịch đã lưu không hiện (MV/MZ, RGSS, Ren’Py)
- Sửa tình trạng bản dịch đã được lưu trong JSON nhưng hộp thoại đang mở vẫn hiện tiếng Anh. Khi từ điển cập nhật, vẽ lại trang thoại thuần văn bản đang dừng chờ xác nhận trong chính cửa sổ game; không chèn lớp chữ nổi, không chạy lại sự kiện.
- Khi xưởng Việt hóa đang giữ câu hoặc cầu nối đang bận, tự thử lại có giới hạn thay vì đánh dấu lỗi và bỏ qua câu 30 giây. Câu đã có bản dịch dùng ngay, không gọi model lần nữa.
- Nút xác nhận thông thường không bỏ qua việc dịch đang chờ; nút B để chủ động bỏ qua. Giữ giới hạn chờ và không tự kéo dài khi dịch vụ báo lỗi.
- Nút Kiểm tra trạng thái hiển thị số câu lưu, nạp vào game, câu hiện tại có bản dịch, câu đã đưa vào hộp thoại, hàng chờ và chế độ dịch; dễ chụp ảnh báo lỗi hơn.
- Không khởi động lại trang đang có lựa chọn, nhập số, chọn vật phẩm hoặc mã thoát có hiệu ứng. Dùng bản dịch lưu sẵn ở lần xuất hiện tiếp theo nếu không thể vẽ lại an toàn.
- XP/VX/VX Ace ưu tiên cả bản dịch lưu theo đoạn, kiểm tra bản dịch lưu mới trong lúc đợi câu và cập nhật trang thoại đang dừng nếu an toàn. Giữ ngắt dòng, lựa chọn, mã điều khiển và không chạy lại sự kiện.
- Ren’Py đồng bộ đúng cặp ngôn ngữ giữa ứng dụng và plugin, cập nhật từ điển và chế độ hiển thị, sửa cắt/ẩn bản dịch dài hơn câu gốc do giới hạn ký tự khi dựng chữ. Giữ vị trí đọc của engine và không thay đổi biến hoặc dữ liệu game.
- Cần cập nhật cả APK plugin Ren’Py nếu sử dụng engine này. Plugin tự làm mới runtime đã cài khi cần; dữ liệu game và bản dịch cũ giữ nguyên.
- Kiểm thử mô phỏng MV/MZ bằng năm dòng mở đầu Yukine do người dùng báo lỗi; kiểm tra phiên bản cũ thất bại và bản sửa hiển thị trong hộp thoại gốc. Cần xác nhận trên điện thoại thật.

## 0.2.37 — Nạp bản dịch RPG Maker và Ren’Py, lưu cạnh game
- Dùng đúng từ điển và cặp ngôn ngữ của phiên chơi MV/MZ và XP/VX/VX Ace. Khôi phục bản sao công khai tương thích khi bộ nhớ riêng chưa có từ điển; không yêu cầu dịch lại, không thay đổi cặp ngôn ngữ hoặc tự gọi model.
- MV/MZ đọc bản dịch đã lưu ngay cả khi tác vụ tự động đã dừng/xong; cập nhật chữ từ nguồn gốc khi có bản dịch mới, giữ nguyên mã điều khiển và lựa chọn tắt Việt hóa của người dùng.
- Ren’Py khôi phục từ điển/tl/vietnamese và gửi đúng URI cặp ngôn ngữ tới plugin; nếu chỉ có bản dịch lưu sẵn, ưu tiên chế độ từ điển không gọi model.
- Nhập gói bản dịch chia sẻ hoặc JSON/CSV hợp lệ sẽ giữ bản đã hiệu đính, kiểm tra mã và bật bản dịch khi chơi.
- RGSS XP/VX/VX Ace xuống dòng theo chiều rộng bitmap/font và phần chừa ảnh nhân vật; giữ nguyên mã điều khiển, dữ liệu gốc và từ điển. VX Ace dùng phân trang gốc khi hỗ trợ; script tùy biến không xác định được giới hạn giữ cách hiển thị gốc để tránh văng game.
- RPG Maker lưu từ điển và patch trong thư mục Translations của chính game; Ren’Py lưu trong game/tl/vietnamese. Không tạo thêm bản sao công khai ngoài game. Chuyển thư mục xuất cũ đã nhận diện nếu cùng bộ nhớ và không trùng đích, nếu không thể chuyển an toàn thì giữ nguyên nguồn để bảo toàn dữ liệu.
- Không đổi định dạng file dịch.
- Thư mục game nhập mới và bản dịch dùng tên gốc, không nối ID. Nếu trùng tên thì thêm (2), (3) để giữ riêng từng game. Tự chuyển thư mục bản dịch kiểu cũ có hậu tố đúng ID sang tên sạch nếu nhận diện an toàn; giữ file JSON, patch và bản hiệu đính. Thư mục game cũ không xác định được quyền sở hữu không bị đổi tên tự động.
- mkxp-z dùng Download/Yuri VNSVault làm vị trí chia sẻ mặc định. RTP mới ưu tiên Download/Yuri VNSVault/RTP; nếu có quyền ghi, bộ RTP đã nhập cũ được sao chép qua vùng staging và xác nhận rồi mới sử dụng, không ghi đè bộ RTP công khai có sẵn. Vẫn nhận RTP và game ở vùng lưu trữ cũ khi cần.
- Giữ save trong thư mục game RGSS, xuất bản sao qua trình chọn tệp; thư viện native và IPC trợ giúp vẫn nằm trong vùng riêng của Android để chạy an toàn.

## 0.2.36 — Ưu tiên dịch trước, giữ logo mở đầu RGSS
- Xưởng Việt hóa chuyển đổi catalog có sẵn từ bản cũ (v1–v5), kiểm tra lại mã và ngữ cảnh, dùng lại các câu đã dịch phù hợp cặp ngôn ngữ. Mục kỹ thuật cũ không xuất hiện trong danh sách; không xóa file gốc hay ghi đè bản hiệu đính. Chỉ trích xuất khi cache không thể dùng hoặc người dùng yêu cầu.
- Đọc trước đối thoại, lựa chọn của sự kiện đang chạy và sự kiện gần nhân vật trên bản đồ đã nạp. Tận dụng catalog TES từng trích xuất để dự đoán câu kế tiếp trong cùng scenario, không quét lại game trong lúc chơi.
- Dùng nhanh bản dịch trong hộp thoại gốc; VX Ace chờ kết quả trong fiber, XP/VX trì hoãn mở cửa sổ thoại chuẩn nếu chưa có bản dịch. Vòng lặp game vẫn chạy. Không ép hiển thị tiếng Anh sau 1,6 giây; có giới hạn chờ và thoát an toàn nếu provider ngừng hoạt động, không ghi đè mã game.
- Áp dụng chung mọi model hỗ trợ RGSS; tăng nhịp xử lý IPC, ưu tiên câu đang đọc, đẩy kết quả sớm và giảm tần suất sao chép từ điển đầy đủ. Từ điển chính vẫn lưu mỗi lượt, không dịch lại câu đã có.
- Tùy chọn tự xác nhận logo không bỏ qua màn mở đầu nữa: logo xuất hiện trước menu, chỉ tự xác nhận sau thời gian và khung hình tối thiểu; mặc định tắt, giữ thao tác xác nhận của game.
- Kiểm thử mô phỏng JVM/Ruby; cần kiểm tra tốc độ và hình ảnh trên điện thoại thật.

## 0.2.35 — Dịch trước hội thoại RGSS (XP/VX/VX Ace)
- Đọc trước nội dung thoại và lựa chọn từ danh sách sự kiện gần vị trí hiện tại; chỉ đọc lệnh văn bản được phép, không chạy script hay sửa dữ liệu game.
- Ưu tiên lời thoại đang chờ, trả bản dịch nhỏ về renderer ngay khi có, tiếp tục dịch trước khi người chơi đọc; giảm thời gian chờ giữa các lượt.
- Dùng hộp thoại gốc, không phủ lớp bản dịch Android lớn; nếu bản dịch quá muộn và không thể vẽ lại an toàn, giữ nguyên hộp thoại rồi dùng bản đã lưu lần sau.
- Thêm Bing Free thử nghiệm (Bing Translator Web, không API key), có Dịch thử; dừng khi máy chủ từ chối hoặc giới hạn. Máy build nhận HTTP 401, người dùng xác nhận plugin MT Manager hoạt động trên điện thoại; cần thử trực tiếp trong Yuri. Bản plugin Ren’Py cũ chưa có Bing trực tiếp; Xưởng Việt hóa vẫn có thể dùng.
- Xưởng Việt hóa mọi engine: dùng ngay catalog thoại đã lưu và từ điển theo cặp ngôn ngữ; không quét game hoặc tái xuất JSON chỉ vì mở lại Xưởng. Chỉ đọc lại game khi chủ động Trích xuất hoặc catalog thiếu/hỏng. Mở Xưởng, lọc/trang, sao chép tiến độ và sửa từ điển nặng chạy trên worker; giữ checkpoint đã dịch.
- 134 kiểm tra Ruby trên dữ liệu mô phỏng đã qua; cần kiểm tra độ trễ trên thiết bị thật.

## 0.2.34 — Sửa lỗi văng trận và chỉ số Bitmap trong VX Ace
- Theo traceback thực tế: lớp popup LNX/SVXP trả về trước khi khởi tạo Sprite native; khi vào trận, dispose gây MKXPError. Khôi phục nhánh khởi tạo popup ẩn đã có sẵn của plugin, giữ nguyên popup chiến đấu và không che lỗi khác.
- Menu chỉ số dùng mẫu biểu thức có tác dụng vẽ; mkxp-z trả Bitmap sau draw_text, khiến template in thêm #<Bitmap:0x…>. Bỏ đúng giá trị trả về Bitmap trong template; số, chuỗi và lỗi thật vẫn giữ nguyên.
- Chỉ khớp chữ ký script nhận biết ở RGSS3, sửa bản đã giải nén trong RAM; không ghi đè file script, lưu game hay bản dịch.
- Giữ giới hạn FPS tùy chọn và nhật ký từ 0.2.33.

## 0.2.33 — Sửa nhật ký RGSS trên Android, theo dõi chuyển cảnh chiến đấu
- Sửa xác thực thư mục dữ liệu hợp lệ khi Android dùng liên kết hệ thống /data/user/0 và /data/data; vẫn chặn liên kết con thoát khỏi thư mục ứng dụng.
- Đọc lại checkpoint cũ theo marker game, hiển thị lịch sử thoát Android nếu chưa có PID đối chiếu; thêm sao chép và chia sẻ ngay trong thư viện. Khi chia sẻ, thử bổ sung log native của PID RGSS đã thoát nếu Android còn lưu.
- Sửa đo FPS: dùng tốc độ render native thay vì lượt Graphics.update, thêm tùy chọn cố định 60 FPS theo từng game để giảm quá tải (mặc định vẫn theo nhịp gốc).
- Theo dõi các bước command_301, BattleManager.setup và Scene_Battle bằng trace Ruby có mục tiêu, ghi SystemExit và exception khi chiến đấu, không sửa script game/không bỏ qua lỗi. Không khẳng định đã sửa lỗi văng trận.

## 0.2.32 — Khởi chạy RGSS nhanh, tìm ảnh khi cần
- Khôi phục chế độ không quét toàn bộ tài nguyên đối với WFcrypt/chạy tương thích/tùy chọn mở nhanh để tránh đen màn hình sau 0.2.31.
- Chỉ khi Bitmap.new báo thiếu file, thử tìm ảnh rời đúng chữ hoa/thường theo từng thư mục; ưu tiên đường dẫn gốc, không đổi tên hoặc ghi vào game, không thay ảnh nếu mơ hồ, không che lỗi giải mã.
- Khi mở lại game, đợi tiến trình Ruby/SDL cũ đóng hẳn tối đa 4 giây hoặc báo lỗi rõ ràng; không giết tiến trình đang lưu game.
- Giữ nhật ký phiên chơi 0.2.31 và lưu thêm checkpoint khởi động để chẩn đoán màn hình đen. Chưa xác minh trận thực tế trên thiết bị.

## 0.2.31 — Tương thích tên tài nguyên Windows khi chiến đấu
- Khôi phục bộ tra cứu tên file không phân biệt hoa/thường trên RGSS ở lần mở thông thường. Không tự tắt vì game sử dụng WFcrypt.
- Kiểm tra tên tài nguyên hệ thống bằng tên thật trong thư mục; nếu phát hiện khác chữ hoa/thường, bật bộ tra cứu ngay cả khi đã chọn bỏ quét nhanh.
- Sửa trường hợp script gọi Iconset/Window nhưng file có tên IconSet.png/window.png trên Android. Không đổi tên tài nguyên, không sửa game hoặc save. Game nhiều file có thể mở chậm hơn.
- Nhật ký phiên RGSS tự lưu lúc khởi chạy, engine kết thúc, Activity đóng và người dùng yêu cầu thoát. Đọc nguyên nhân Android theo PID/phiên game chính xác nếu hệ điều hành có thông tin; giữ phiên trước và xuất trực tiếp từ thư viện dù không có lỗi script.
- Kiểm tra thực tế trên điện thoại vẫn cần thiết.

## 0.2.30 — Khắc phục thoát game không hiện lỗi
- Hiển thị cửa sổ lỗi Windows MessageBox một nút OK của RGSS thay vì lặng lẽ trả về mặc định.
- Ghi lỗi Ruby gốc trước hàm báo lỗi của game, lưu riêng theo game; không sửa script game hay bỏ qua lỗi thực.
- Chi tiết game → Cấu hình → Nhật ký lỗi lần trước: xem hoặc chia sẻ, không cần mở lại trò chơi.
- Nhật ký phân biệt EXIT_SELF, PACKAGE_UPDATED và các nguyên nhân crash. Lỗi thực tế trong trận chiến cần nhật ký mới để xác định.

## 0.2.29 — Ổn định khi chiến đấu RGSS
- Cầu nối dịch Bitmap xử lý an toàn dữ liệu chữ mã hóa không hỗ trợ và lỗi chọn font tùy chọn; giữ nguyên dữ liệu gốc khi cần.
- Không gọi lại thao tác vẽ, không che lỗi thực của game, không thay đổi hệ thống chiến đấu hoặc save.
- Xuất nhật ký từ menu Yuri bao gồm nguyên nhân thoát tiến trình RGSS trước đó trên Android 11+, nếu hệ điều hành lưu thông tin. Không tự gửi nhật ký đi.
- Lỗi mã hóa đã tái hiện và qua kiểm thử; vẫn cần kiểm tra trận thực tế trên thiết bị.

## 0.2.28 — Giảm độ trễ thoại VX Ace
- Thay thanh “Đang dịch…” lớn giữa màn hình bằng chấm vàng nhỏ cạnh icon Yuri, không che ô thoại hay nút điều khiển.
- Ưu tiên câu thoại đang đọc, áp kết quả dịch trực tiếp trước khi đồng bộ toàn bộ từ điển. Giảm thời gian chờ giữa các dòng ML Kit.
- Google Free: xử lý chuyển hướng HTTPS hợp lệ trong cùng API, phân biệt lỗi kết nối/xác minh/giới hạn, không gửi văn bản đến máy chủ chuyển hướng khác.
- Giữ nguyên chế độ dịch, bản dịch đã lưu, cấu hình MV/MZ và Ren’Py.

## 0.2.27 — Dịch thoại RGSS đúng thời điểm
- Bắt toàn bộ lời thoại RPG Maker VX Ace tại đường dẫn process_all_text/all_text trước khi tách từng ký tự. Dùng câu đã dịch ngay khi hiển thị; ưu tiên câu đang đọc cho cả 11 model.
- Chờ có giới hạn, không khóa game; nếu kết quả đến sau khi câu đã vẽ, hiển thị bản dịch thay vùng văn bản hiện tại mà không chạy lại sự kiện.
- Thêm lựa chọn dịch trực tiếp và model ngay trong Xưởng Việt hóa; chế độ tự động toàn bộ game vẫn độc lập.
- Tăng nhận biết trạng thái Google ML Kit, giảm kiểm tra model lặp lại và giữ kết quả từng câu đã dịch.
- Trainer: quét giá trị nhiều bước (chính xác, khoảng, tăng/giảm, chênh lệch, thay đổi/không đổi), tự làm mới và chặn lệnh của phiên cũ.
- Đối chiếu Tsumigeya TranslationTokens: bổ sung bảo vệ mã màu, dấu ngoặc kép template, định dạng Ruby và mã điều khiển; vẫn kiểm tra đúng thứ tự mã game.

## 0.2.26 — Khắc phục cầu nối RGSS và lọc văn bản
- Sửa lỗi nạp trợ giúp RGSS trên Android khi Ruby không có thư viện JSON/SecureRandom chuẩn. Khôi phục cầu nối dịch, Trainer và FPS, hiển thị trạng thái khởi tạo thật.
- Bổ sung thu thập và làm mới văn bản menu/hội thoại được vẽ trong game; vẫn giữ nguyên script và dữ liệu gốc.
- Bộ lọc Xưởng Việt hóa: loại mã bản đồ, tên kỹ thuật nội bộ, lệnh script và định danh; giữ nguyên biến, mã điều khiển và định dạng trong lời thoại. Tạo lại cache trích xuất và không dùng các mục cũ không hợp lệ; không tự xóa file từ điển người dùng.
- Đồ họa & hiệu năng: tùy chọn tự qua hai xác nhận C ở logo sau khi hoàn tất khởi tạo, chỉ với đúng dữ liệu game được kiểm tra; mặc định tắt. Không sửa tệp game.
- Tham khảo bộ trích xuất RGSS của Tsumigeya (GPL-3.0), triển khai tương thích mkxp-z Android.

## 0.2.25 — Nâng cấp RPG Maker XP / VX / VX Ace
- Menu icon Yuri tròn, giao diện nhóm điều khiển/trợ giúp, mở Việt hóa và Trainer ngay khi chơi; chỉnh âm lượng và gửi F12 khởi động lại nếu game hỗ trợ.
- Việt hóa trực tiếp chọn 11 model/dịch vụ; tự động dịch nội dung đã trích xuất, theo dõi tiến độ, tạm dừng/dừng, sửa câu mới và chia sẻ qua Xưởng Việt hóa. Không sửa mã game; câu đã vẽ được áp dụng lại khi vẽ tiếp.
- Trainer Cheat mod theo nhóm chức năng, đọc giá trị thật của phiên chơi, chỉnh tài nguyên, nhân vật, trang bị, biến/switch và tùy chọn bản đồ/trận chiến khi engine hỗ trợ. Không thực thi code từ người dùng.
- Hình ảnh: chọn sắc nét hoặc mượt, giữ tỷ lệ gốc; tùy chọn bỏ bước cache tài nguyên và frame skip. Thay đổi áp dụng khi mở lại. Không bật integer scaling chưa xác minh.
- Sao lưu/khôi phục ZIP cho save RGSS nhận diện được, kiểm tra đường dẫn, giữ bản dự phòng trước khi ghi đè; không sửa save khi game chạy.
- Tiếp tục nguyên bản sửa WFcrypt/TES của 0.2.24; mã nguồn và dữ liệu game riêng không được nhúng vào APK.

## 0.2.24 — Tương thích WFcrypt/TES, tiếng Anh và nút dịch thử
- Bổ sung lớp Android ARM64 thay thế hai hàm Rijndael-CBC trong WFcrypt (không chạy DLL Windows), sử dụng khóa do game truyền lúc chạy; không nhúng dữ liệu/khóa game. Đọc TES và save theo định dạng cũ. Đối chiếu dữ liệu TES thực do người dùng cung cấp: giải mã đúng CRC và mã hóa lại trùng khớp từng byte.
- Xưởng Việt hóa nhận dữ liệu TES/WF có kịch bản tiếng Anh (_en) ở Arc/main.rvdata2 hoặc Data/main.rvdata2 khi định dạng hỗ trợ. Đọc kiểm tra CRC, trích lời thoại/lựa chọn tiếng Anh, không thực thi script game, không ghi đè dữ liệu TES mã hóa.
- Game RGSS có WFcrypt tự bỏ bước cache toàn bộ đường dẫn khi khởi động. Sửa vòng lặp alias Graphics.update do bản ghi nhật ký v0.2.23; không thay đổi phương thức Graphics gốc.
- Nút **Dịch thử** trực tiếp cho từng model/dịch vụ, gồm ML Kit, Google Free, Index 2B/9B/35B, Zhiyi/Lingva và AI/LLM, Google Cloud, DeepL, DeepLX. API tùy chỉnh sử dụng cấu hình đã lưu và nhắc lưu nếu vừa chỉnh.
- Quản lý dung lượng: xóa từng model GGUF đã tải (Zhiyi/Lingva) và từng gói ngôn ngữ ML Kit, giữ nguyên game và bản dịch.
- Chỉ cập nhật APK chính, versionCode = 1, chữ ký cũ; plugin Ren’Py 0.2.22 vẫn tương thích. Kiểm tra trên Android thật vẫn cần xác nhận.

## 0.2.23 — Dịch thử model và khởi động mkxp-z (XP/VX/VX Ace)
- **Dịch thử / Kiểm tra model** trong Cài đặt → Models: chọn dịch vụ và cặp ngôn ngữ, nhập câu mẫu, xem bản dịch từ dịch vụ thật, tổng thời gian (gồm nạp model/kết nối) và lỗi, hủy khi cần. Không đổi từ điển/game; API trả phí có thể phát sinh phí. Zhiyi và Lingva có nút Dịch thử trực tiếp, vẫn giữ kiểm tra SHA-256.
- Sửa thứ tự tạo bề mặt hiển thị: vào toàn màn hình và bố trí vùng camera trước khi SDL tạo bộ đệm; đợi lần đổi kích thước đầu ổn định để hạn chế lỗi Android từ chối bộ đệm khi đổi kích thước.
- Sửa đăng ký receiver USB/Bluetooth SDL trên Android 13+; USB permission chỉ nhận nội bộ ứng dụng.
- Nhật ký sau bản thử xác nhận lỗi khung hình/receiver không còn. Mở rộng tương thích Win32API theo cách Tsumigeya/Kawariki, giữ MiniFFI, hỗ trợ buffer rect, INI, timer và trạng thái video Windows; không chạy DLL Windows. Thêm nhật ký giai đoạn Ruby và lựa chọn Chạy tương thích RGSS (không cache toàn bộ, tạm tắt trợ giúp). Cần thử lại game thực tế; RTP và tệp game không thay đổi.
- Chỉ cập nhật APK chính. Plugin Ren’Py 0.2.22 vẫn tương thích; versionCode 1, chữ ký cũ.

## 0.2.22 — Model AI offline, sửa Google Free và RTP
- Thêm **Zhiyi Translator 0.5B Q4_K_M (322 MB)** và **Lingva Buslik 0.8B Q4_0 (548 MB)** cho dịch trực tiếp, Xưởng Việt hóa và Tự động dịch hết game. Model chạy CPU ARM64 qua llama.cpp trên Android 9+, không cần API key, chỉ một model nạp vào RAM mỗi lúc. ML Kit và các dịch vụ cũ vẫn được giữ.
- Tải GGUF từ nguồn đã ghim phiên bản, hiển thị tiến độ MB/% thực và hỗ trợ hủy; xác minh SHA-256 trước khi sử dụng. Chấp nhận file GGUF đúng tên đã đặt sẵn tại `Download/Yuri VNSVault/Offline Models`, dùng lại không cần tải model. Không nhúng trọng số vào APK.
- Kiểm tra biến, tag, mã game; nếu model làm hỏng placeholder, dịch từng đoạn văn bản và giữ nguyên các mã. Dịch tiếng lóng vẫn cần hiệu đính; không hứa mọi câu đều chính xác.
- Google Free: dùng cùng cơ chế cho Xưởng, live RPG, Ren’Py và tự động dịch; giảm song song, chia chuỗi dài đúng Unicode, xác minh phản hồi JSON, báo lỗi mạng/giới hạn truy cập và dừng đúng cách. Đây là API không chính thức nên có thể bị từ chối theo mạng/máy chủ.
- Engine → Tải RTP chính thức: chọn XP/VX/VX Ace, mở nguồn nhà phát hành có giấy phép. Nhập RTP hỗ trợ thư mục/ZIP tài nguyên lồng nhiều lớp và đọc bộ cài Inno Setup tương thích bằng bộ giải nén ARM64, không chạy Setup.exe. Kiểm tra đường dẫn, dung lượng và giữ RTP cũ nếu lỗi. Bộ cài format khác cần giải nén trên máy tính; không nhúng tài nguyên RTP thương mại.
- Cập nhật APK chính và Ren’Py Plugin cùng versionName 0.2.22; versionCode luôn 1, chữ ký giữ nguyên. Cần kiểm tra thực tế trên Android ARM64 cho runtime GGUF và RTP.

## 0.2.21 — Sửa tải model ML Kit và nhập RTP
- Model ML Kit: kiểm tra model thật, hiển thị số model sẵn sàng/tổng, thời gian chờ, trạng thái kiểm tra/tải/xác nhận/lỗi; hỗ trợ ngừng chờ và thử lại. Google SDK không cung cấp phần trăm byte, nên không hiển thị % giả.
- Tải nhanh Anh → Việt, chọn nhiều model, tải tất cả ngôn ngữ trong app hoặc toàn bộ danh sách SDK ML Kit. Xác nhận dung lượng tải ước tính, lựa chọn Wi-Fi hoặc cho phép dữ liệu di động. Model đã có được bỏ qua; cần tải lần đầu qua SDK chính thức.
- Không giữ khóa dịch trong thời gian tải model; kiểm tra trạng thái và timeout, thông báo lỗi Google ML Kit. Google Free và Index-Translate không tải trọng số về điện thoại.
- RTP XP/VX/VX Ace: nhập thư mục đã giải nén hoặc ZIP, nhận diện Graphics/Audio và kiểm tra cấu trúc; hiển thị số tệp, MB và phần trăm thực khi biết tổng dung lượng, có nút Hủy và dừng nếu nguồn không phản hồi. Giữ RTP cũ nếu lỗi và dùng đúng thư mục RTP của mkxp-z.
- Chỉ cập nhật APK chính; plugin Ren’Py 0.2.20 vẫn tương thích, versionCode 1 và chữ ký cũ.

## 0.2.20 — Dịch tự động toàn game và chia sẻ bản Việt hóa
- Xưởng Việt hóa có chế độ Tự động dịch hết game, tiếp tục khi chuyển sang chơi game; trạng thái, số câu/tổng, phần trăm và lỗi hiển thị trong xưởng và thông báo Android.
- Lưu tiến độ theo game và cặp ngôn ngữ; tự thử lại lỗi tạm thời có giới hạn. Nếu mất kết nối kéo dài, hết hạn mức, hệ thống dừng tiến trình hoặc không trích xuất được mọi tệp, thông báo chưa hoàn tất và cho tiếp tục từ phần còn thiếu. Không đánh dấu câu lỗi là đã dịch.
- Giữ nguyên dịch trực tiếp khi chơi và bản dịch chỉnh sửa thủ công.
- Xuất / chia sẻ gói .yuri-translation.zip cho RPG Maker MV/MZ và Ren’Py. Người nhận có bản game tương thích có thể nhập và áp dụng các câu đã dịch không cần API key hoặc dịch lại; giữ bản dịch đã có, kiểm tra cặp ngôn ngữ và dữ liệu nguồn. Gói không chứa game, save hay API key. Vẫn giữ xuất .rpy / data JSON riêng.
- Menu Ren’Py nhỏ gọn hơn; Cheat Mod chỉ hiển thị giá trị số/boolean có thể nhận diện (tiền, vật phẩm, thiện cảm, chỉ số, tiến độ), không hiện code hoặc đối tượng hệ thống. Sao lưu save trước khi chỉnh; khả năng nhận diện tùy game.
- Cập nhật APK chính và plugin Ren’Py; giữ versionCode 1 và cùng chữ ký.

## 0.2.19 — Quét game và ẩn ảnh game
- Quét thư mục Games của ứng dụng bao gồm thư mục nhập hiện tại Download/Yuri VNSVault; chế độ quét chung tìm thêm thư mục Games trên bộ nhớ trong/thẻ SD.
- Tránh kết quả trùng do đường dẫn Games/games, thư mục chồng lặp; loại trừ thư mục Translations và bản giải nén chưa hoàn tất. Giữ nguyên từng bản game ở vị trí khác nhau, không xóa hay sao chép tự động.
- Tự tạo .nomedia và .nosearch sau khi có quyền bộ nhớ, trước khi nhập game. .nomedia giúp tránh ảnh game xuất hiện trong MediaStore; .nosearch phụ thuộc ứng dụng quản lý tệp.
- Chỉ cập nhật APK chính; plugin Ren’Py 0.2.18 vẫn tương thích. Giữ versionCode 1.

## 0.2.18 — Menu Ren’Py và Cheat Mod
- Icon nổi hình tròn, viền mảnh; menu Ren’Py mới nền tối, bo góc, có biểu tượng, trạng thái dịch và Trainer, giữ các chức năng cũ.
- Khai báo icon ảnh Yuri trực tiếp cho ứng dụng, plugin và launcher thay cho icon XML cũ; giao diện hệ thống có thể vẫn chịu ảnh hưởng của theme Android.
- Cheat Mod nhóm tiền, vật phẩm, thiện cảm, chỉ số và tiến độ dựa trên biến thực tế nhận diện được. Hỗ trợ tìm kiếm, sửa, khóa/bỏ khóa, có mục biến nâng cao. Không phải mọi cách lưu vật phẩm của từng game đều có thể nhận diện tự động.
- Chỉnh bản dịch trực tiếp ngay khi chơi Ren’Py và RPG Maker MV/MZ: chọn câu gần đây, sửa bản dịch, kiểm tra mã/biến và lưu vào đúng từ điển ngôn ngữ; bản dịch cũ được giữ lại.
- Giữ versionCode 1 và chữ ký.

## 0.2.17 — Nhập game, Models và quy tắc dịch
- Thư mục nhập/giải nén lấy đúng tên tệp bỏ phần mở rộng, chỉ thêm (2), (3)… khi trùng; không ghi đè game cũ.
- Nhập RAR (RAR/RAR5) và trích xuất nội dung APK tương thích RPG Maker MV/MZ hoặc Ren’Py; không cài APK gốc, không chạy mã Android của APK, không hỗ trợ mọi APK hoặc RAR mã hóa.
- Cài đặt Models có nút tải danh sách model qua API OpenAI-compatible, chọn hoặc nhập tên thủ công.
- Prompt dịch chung (AGENT.md): nhập quy tắc UTF-8 hoặc chỉnh trực tiếp, giữ mã game và định dạng; áp dụng cho AI/LLM và Index-Translate trong Xưởng và khi chơi. ML Kit và dịch máy truyền thống không hỗ trợ prompt.
- Tìm metadata tự động từ Steam, VNDB và chỉ mục DLsite; nhập ID hoặc URL, chọn đúng kết quả, xem trước và giữ ảnh cũ nếu tải ảnh thất bại. itch.io cần URL trang game.
- Trainer Ren’Py native: tìm biến, sửa kiểu dữ liệu, khóa/bỏ khóa giá trị và bật/tắt trong game; hỗ trợ biến scalar và một tầng cấu trúc. Tên biến tùy game, chưa bảo đảm tương thích mọi game.
- Gộp nút Dịch và menu 3 gạch trong Ren’Py thành icon Yuri VNSVault, giữ tùy chọn Việt hóa, Trainer và thoát game.
- Cập nhật tài liệu và giữ versionCode 1.

## 0.2.16 — Hướng dẫn sử dụng và hỗ trợ
- Cài đặt có Hướng dẫn sử dụng gồm 12 chủ đề ngoại tuyến, từ cài APK, nhập game, engine, xưởng Việt hóa đến dịch trực tiếp, thiết lập Models/API key, xuất bản dịch và sao lưu.
- Liên hệ tôi có Gmail, YouTube và GitHub; Báo lỗi hướng dẫn tạo issue, có mẫu báo lỗi sao chép được và mở GitHub Issues.
- Giữ versionCode 1, chữ ký và các chức năng hiện có.

## 0.2.15 — Giải thích nguồn bản dịch Ren’Py
- Xưởng Việt hóa và file RPY xuất ra có chú thích tiếng Việt giải thích # English là nguồn dịch, old là khóa gốc bắt buộc của Ren’Py, new là bản dịch để hiệu đính.
- README có ví dụ minh họa. Giữ nguyên cơ chế dịch Anh → Việt, dữ liệu game, versionCode 1 và chữ ký.

## 0.2.14 — Ren’Py lấy đúng nguồn tiếng Anh
- Xưởng và xuất RPY dùng câu thoại/giá trị new trong tl/english, không lấy chú thích tiếng gốc hay khóa old để dịch. Chú thích thoại xuất ra là tiếng Anh; khóa old của Ren’Py vẫn giữ nguyên để engine nhận đúng.
- Không dùng cache ngôn ngữ gốc để gán nhầm vào ID tiếng Anh. RPY do bản cũ tạo được lưu bản sao .yuri-legacy.bak trước khi tái tạo; JSON cũ giữ để tránh mất dữ liệu.
- Plugin tự chọn localization English/en khi bật dịch Anh → Việt nếu game cung cấp; không gửi câu từ ngôn ngữ hiện tại trong lúc chuyển.
- Kiểm tra bộ mẫu WiredDreams có 1.408 câu nguồn từ tl/english; cache cũ 1.991 mục chỉ khớp chính xác 156 câu. Dữ liệu chưa khớp cần dịch lại. Chưa kiểm thử trên điện thoại thật.
- Giữ versionCode 1 và chữ ký.

## 0.2.13 — Tự xuất file Việt hóa theo tiến độ
- Plugin Ren’Py tự yêu cầu ứng dụng chính xuất RPY khi cache thay đổi, có nút Xuất file .rpy ngay và trạng thái xuất. Xưởng cũng tự chuyển đổi JSON đã lưu.
- Sử dụng tên và ID thoại trong tl/english, nhận lại các câu cache khớp với lời thoại gốc trong comment và chuẩn hóa khoảng trắng. Các câu không khớp ID được lưu riêng ở yuri_runtime_strings.rpy (string translation, không phải dialogue ID).
- MV/MZ tự tạo các file JSON thật trong thư mục patch theo cặp ngôn ngữ. Cập nhật các file bị ảnh hưởng khi thêm bản dịch; giữ các file khác và cấu trúc data/ hoặc www/data/. Bao gồm Animations, Tilesets, mọi Map có trong game.
- Từ điển JSON vẫn lưu dự phòng để dịch trực tiếp và hiệu đính, không phải định dạng patch duy nhất. Không ghi đè game gốc.
- Kiểm thử 128 mục JVM. Với bộ mẫu người dùng cung cấp, xuất 37 file RPY (524 ID hội thoại, 1.317 câu cache fallback); RPG Maker xuất và đọc được 56 file JSON, cập nhật Map001 khi có bản dịch mới. Chưa chạy game thật trên Android.
- Giữ versionCode 1 và chữ ký.

## 0.2.12 — Tệp dịch đúng định dạng Ren’Py và RPG Maker MV/MZ
- Xưởng Ren’Py ưu tiên các block translate english / en trong game/tl/english, chỉ lấy hội thoại và giá trị new (không cộng cả old hoặc ngôn ngữ khác). Hiện đường dẫn nguồn ở tiến độ.
- Xuất .rpy trong game/tl/vietnamese theo tên và thư mục nguồn, giữ ID translate, lời thoại, người nói, mã game, khóa old/new. Không ghi đè script gốc và tránh trùng ID với bản dịch Việt có sẵn; JSON vẫn là bản dự phòng và cache dịch trực tiếp.
- Tự xuất khi áp dụng bản dịch hoặc đồng bộ dịch trực tiếp Ren’Py sau khi thoát game; có nút xuất lại .rpy, nạp các bản .rpy đã chỉnh, cùng tùy chọn patch ZIP. Nếu game không có tl/english, xuất string translations từ nguồn .rpy; hội thoại dùng hook.
- MV/MZ: nút xuất từng file database JSON giữ nguyên cấu trúc data/ hoặc www/data/ trong thư mục patch riêng ở Download/Yuri VNSVault/Translations. Không thay đổi game gốc.
- Các bản chỉ có .rpyc chưa được giải biên dịch tự động. Kiểm thử 124 mục JVM; chưa kiểm thử game cụ thể trên Android.
- Giữ versionCode 1, chữ ký chiuaquang.

## 0.2.11 — Models, giao diện Cài đặt và dịch đa engine
- Ren’Py chọn trực tiếp Index-Translate 2B, 9B, 35B-A3B, Google Free, ML Kit, AI/LLM, Google Cloud, DeepL hoặc DeepLX giống RPG Maker; đổi trước khi mở hoặc qua nút Dịch trong game.
- Bản dịch Ren’Py tự sao lưu tại game/tl/vietnamese/yuri-en-vi.json (hoặc tên file theo cặp ngôn ngữ); chỉ ghi JSON riêng, không thay script/bản dịch gốc. Nếu không ghi được, dùng Download.
- RPG Maker MV/MZ sao lưu từ điển theo game trong Download/Yuri VNSVault/Translations; xuất patch ZIP vẫn có JSON database đã dịch.
- Nút lưu JSON và nạp lại JSON đã chỉnh hiện ngay phần Áp dụng; chỉ thay câu hợp lệ và giữ bản sửa nếu có lỗi. Cảnh báo khi dịch vụ chuyển hướng/giới hạn, giữ kết quả cũ và cho thử lại.
- Cài đặt mới theo nhóm, thiết kế tham khảo Tyranor-Next; màn hình Models riêng, chọn mặc định cho từng engine, quản lý model ML Kit đã tải trong app chính.
- Key API lưu mã hóa Android Keystore, nhiều key theo từng dịch vụ: tự chuyển khi API báo hết quota, không chuyển để vượt rate limit; model/endpoint có thể tùy chỉnh.
- Ren’Py mặc định English và lọc các script localization không phải tiếng Anh; có thể trích xuất bản English trong game/tl/english nếu có.
- Kiểm thử JVM 106 mục, build release thành công. Chưa kiểm thử game thật hay API trả phí trên điện thoại.
- Cả APK chính và plugin versionCode 1, versionName 0.2.11.

## 0.2.10 — Đồng bộ icon Yuri VNSVault
- Thay tất cả ảnh nhận diện, icon launcher, màn giới thiệu và icon plugin Ren’Py bằng ảnh chủ dự án cung cấp.
- Làm mới README, banner, bảng engine và ghi nguồn đầy đủ các runtime Ren’Py (RenPlay, MINE-SE, Ren’Py chính thức).
- Giữ nguyên chức năng và versionCode 1, versionName 0.2.10.

## 0.2.9 — Việt hóa Ren’Py trực tiếp và thư viện chung
- Plugin native có nút **Dịch** trong màn chơi: chọn ngôn ngữ gốc/đích, bật/tắt ML Kit, xem trạng thái và thử lại. Model tải lần đầu; dịch tại máy, giữ văn bản gốc khi chờ và cập nhật khi có kết quả. Từ điển đã bật được ưu tiên, cache dịch được lưu theo game/cặp ngôn ngữ và hợp nhất khi trở lại Yuri.
- Hook native đóng gói trong engine, không ghi đè script game; 7.4/7.8/8.0 vẫn là thử nghiệm. Giữ ký tự điều khiển, biến, tag, xuống dòng; không cam kết đầy đủ mọi custom UI.
- Ren’Py mặc định ngôn ngữ nguồn English, đích Tiếng Việt; vẫn đổi thủ công được.
- Mọi engine khi nhập hoặc giải nén ZIP/7z dùng `/storage/emulated/0/Download/Yuri VNSVault`; liên kết nhanh giữ đường dẫn gốc. Mở app giới thiệu chức năng và yêu cầu quyền bộ nhớ khi chưa cấp.
- Tự nhận ảnh bìa game cục bộ, Ren’Py GUI/menu và RPA2/3 tương thích; không ghi đè ảnh đã chọn thủ công. Sửa nhận diện ảnh cho thư viện cũ.
- Icon mới dùng tranh **Gray cyan hair anime girl** của HoshinoAomi03 (2021, CC BY-SA 4.0), cắt khung cho launcher, không tạo ảnh AI.
- Cả app chính và plugin: versionCode 1, versionName 0.2.9, cùng chữ ký của dự án. Kiểm thử fixture và build; chưa xác minh dịch thật trên điện thoại.

## 0.2.8 — Yuri Ren’Py Plugin native ARM64
- Bỏ luồng WebAssembly cho game Ren’Py PC: lỗi thiếu `main.py` không còn đi qua bộ đóng gói game.zip cũ. Game Ren’Py Web được phát hành riêng vẫn chạy WebView.
- Plugin riêng cùng chữ ký với Yuri VNSVault, chứa tám engine native: 7.4.11, 7.8.4, 8.0.3, 8.1.3, 8.2.3, 8.3.7, 8.4.1, 8.5.3; tự nhận cùng nhánh major/minor từ script_version.txt hoặc chọn thủ công. Không tải engine qua mạng; chỉ giải nén engine cục bộ lần đầu. 7.4/7.8/8.0 là tích hợp thử nghiệm. Ren’Py 6.x và 8.6 cần runtime khác, chưa đóng gói; không tuyên bố tất cả game tương thích.
- Đọc trực tiếp thư mục được liên kết; game nằm trong bộ nhớ riêng cần liên kết lại hoặc sao chép một lần sang Games. Lưu game và từ điển được xử lý riêng; cầu từ điển ngoại tuyến thử nghiệm cho các engine 8.1–8.5 có hook tương thích, không tự dịch trực tuyến.
- Kiểm thử gói tài nguyên, ARM64, main.py, chọn phiên bản, không theo symlink khi dọn runtime. Không có thiết bị thật để xác minh native launch; tốc độ còn tùy game và máy.
- Package app chính `yuri.vnsvault.vn`, plugin `yuri.vnsvault.renpy`; versionCode cả hai là 1.

## 0.2.7 — sửa liên kết nhanh và quét thư mục game
- Theo yêu cầu chủ dự án: cố định Android versionCode = 1 cho mọi bản phát hành; chỉ tăng versionName. Bản đóng gói lại này giữ cùng key với 0.2.6/0.2.7 trước đó. Android có thể từ chối cài đè bản versionCode lớn hơn 1: sao lưu game, save và từ điển trước khi gỡ bản cũ.
- Màn hình **Quét thư mục game** cho chọn thư mục chứa nhiều game, quét lại thư mục đã chọn, quét thư mục Games trên bộ nhớ trong/thẻ SD hoặc Games riêng của app. Nhận diện MV/MZ, XP/VX/VX Ace, 2000/2003, Ren’Py (kể cả Web), TyranoScript, NScripter và HTML5 từ tệp đặc trưng, cả thư mục lồng nhau; không phụ thuộc đuôi .exe.
- Hỗ trợ tên tệp/thư mục khác chữ hoa/thường, giữ đúng tệp khởi chạy thực tế và loại bỏ đường dẫn trùng lặp. Quét chỉ đọc, không sao chép hoặc sửa game gốc.
- WebView tải GET/HEAD qua máy chủ loopback trực tiếp (không dùng HTTP proxy), kiểm tra trước tệp khởi chạy, giữ phiên và hỗ trợ byte-range; lỗi đường dẫn/tệp trả mã HTTP và hiện nút thử lại thay vì đóng kết nối không phản hồi.
- Kiểm thử 63 fixture JVM (gồm quét 9 engine, liên kết trực tiếp, tài nguyên khác hoa/thường, proxy hỏng, HTTP 403/404 và giữ nguyên game gốc), ba fixture JavaScript. Chưa kiểm thử trên điện thoại thật; hãy cập nhật và thử lại game đã gặp lỗi.
- Giữ package và chữ ký release của 0.2.6. Các bản code 1 sau này có thể cài đè khi cùng chữ ký; không hạ cấp trực tiếp từ code lớn hơn 1.

## 0.2.6 — giao diện Android và tài liệu Features
- Thiết kế trắng/đen, thẻ ảnh 4:3, chế độ lưới/danh sách, thanh điều hướng thích ứng và bộ lọc thư viện; bố cục tham chiếu ảnh Features gốc của Tsumigeya.
- Màn hình nhập hàng loạt với tên chỉnh được, trạng thái engine và lựa chọn từng game. Engine có bộ lọc theo trạng thái và khả năng hỗ trợ.
- Chi tiết game có tab Tổng quan/Lưu game/Cấu hình; ảnh xem trước từ tệp cục bộ hoặc nguồn Steam/VNDB phù hợp. Xưởng Việt hóa có lựa chọn nhà cung cấp riêng và ba bước: chuẩn bị, dịch/hiệu đính, áp dụng.
- Giữ nguyên cơ chế dịch realtime MV/MZ và các runtime đã tích hợp. Chưa có kiểm thử game thật trên máy Android ARM64; chưa đạt toàn bộ engine/tính năng macOS của Tsumigeya.
- APK release được ký bằng khóa riêng của chủ dự án (không đưa khóa lên GitHub). Nếu bản cũ khác chữ ký, hãy sao lưu game, save và từ điển trước khi gỡ rồi cài lại.

## 0.2.5 — dịch trực tiếp trong RPG Maker MV/MZ
- Trong game bấm **☰ → Dịch trực tiếp (Realtime)** rồi chọn Index-Translate 9B/2B/35B-A3B, Google ML Kit (offline) hoặc Google Free thử nghiệm. Chọn ngôn ngữ trong xưởng dịch trước.
- Chỉ khi người chơi bật, hook MV/MZ thu thập hội thoại/lựa chọn/chữ cuộn xuất hiện, giữ mã game, dịch theo lô nhỏ và đưa bản dịch vào cửa sổ game; không yêu cầu trích xuất/dịch hết game trước. Render hook cập nhật chữ menu từ cache và làm mới cửa sổ hợp lệ.
- Game chờ tối đa 8 giây ở tầng lệnh interpreter, có thể bấm để bỏ qua, tránh treo game. Dịch vụ trực tuyến chỉ nhận text cần dịch; bản dịch được ghi vào từ điển của cặp ngôn ngữ đã chọn. Nếu dịch vụ bị chặn, chế độ tự dừng.
- Google Free vẫn là endpoint không chính thức có thể trả HTTP 302/429; ML Kit cần các model tải lần đầu qua Wi-Fi. Index-Translate 9B là lựa chọn thử trước.
- Cơ chế chờ interpreter, cache và render hook tham khảo [TrRPG v2.2.0](https://github.com/chiuaquang/TrRPG), MIT © Dex Bill, commit dad4f3099c684d85193ebebb50703946907243a4. Nguồn gốc trong third_party/trrpg-reference; plugin gốc chỉ lưu để đối chiếu, không tự gọi dịch vụ mạng.
- Realtime hiện chỉ triển khai cho RPG Maker MV/MZ; các engine khác dùng quy trình từ điển. Kiểm thử JS giả lập xác minh chờ hội thoại/lựa chọn, hiện kết quả, cache và dừng; chưa kiểm thử game thật trên Android.

## 0.2.4 — Google ML Kit tự nhận diện và Google Cloud
- ML Kit Language Identification 17.0.6 tích hợp sẵn trong APK: nếu ngôn ngữ gốc là Tự nhận diện, lấy mẫu văn bản để xác định ngôn ngữ chính, hiển thị kết quả và tải model tương ứng. Nếu không nhận diện được, báo chọn nguồn thủ công. Model dịch tải qua Wi-Fi, sau đó dịch offline.
- Google Cloud Translation Basic v2 là lựa chọn riêng, dùng API chính thức với API key do người dùng nhập và chấp nhận hạn mức/chi phí. Không lưu key. Google Free không chính thức vẫn có thể bị Google chặn HTTP 302; không tìm cách vượt xác minh.
- Khả năng nhận diện ngôn ngữ và tải model cần kiểm thử trên Android thực tế.



## 0.2.3 — Index-Translate và sửa hàng chờ
- Dịch vụ Index-Translate công khai của Bilibili: 2B, 9B (mặc định), 35B-A3B, endpoint chính thức và prompt JSON theo SDK mẫu [call_api.py](https://github.com/bilibili/Index-Translate/blob/main/inference/llm/call_api.py). Không cần API key, cần Internet; 35B có thể timeout. Dùng batch nhỏ và tối đa 3 luồng.
- Test API trực tiếp bằng câu giả lập: cả ba model đáp ứng Anh → Việt; kết quả lô 2B/9B giữ mã và xuống dòng; 35B-A3B lô thử gặp HTTP 504 một lần. Không gửi dữ liệu trò chơi thật trong thử nghiệm.
- Google Translate thử nghiệm: hiển thị nguyên nhân HTTP, tự dừng khi bị giới hạn/chuyển hướng hoặc lỗi liên tiếp; không chuyển hướng tới trang xác minh. Hỗ trợ ML Kit offline hoặc Index-Translate thay thế.
- Các dịch vụ đơn dòng chỉ dịch phần ngôn ngữ tự nhiên, không gửi mã định dạng và xuống dòng cho bộ dịch. Hàng chờ kiểm thử một mục trước khi chạy; lưu tiến độ định kỳ và khi dừng.
- Trích xuất có thể hủy; lần mở sau đọc cache catalog và nhập thêm câu còn thiếu. Cấu hình mở được trong lúc đọc; bắt đầu dịch được xếp hàng sau trích xuất. Dừng ngắt tác vụ dịch và yêu cầu mạng đang chạy; tải model ML Kit do Google quản lý có thể tiếp tục ở nền.
- Hiển thị phần trăm dòng đã dịch; giai đoạn tải/kiểm tra model ML Kit dùng thanh tiến độ không xác định và thời gian chờ, vì SDK không cung cấp phần trăm byte tải xuống.



## 0.2.2 — chọn ngôn ngữ dịch
- Trong **Việt hóa → Dịch và hiệu đính**, chọn **Ngôn ngữ gốc** (tự nhận diện hoặc chọn thủ công) và **Ngôn ngữ đích** (mặc định tiếng Việt). 21 ngôn ngữ đích, lựa chọn được lưu riêng cho từng game.
- AI, Google Translate, DeepL, DeepLX và Google ML Kit nhận mã/ngôn ngữ tương ứng. Khả năng hỗ trợ từng cặp tùy dịch vụ; ML Kit cần nguồn cụ thể, không hỗ trợ xuất Trung phồn thể. Không kiểm thử dịch thực tế bằng tài khoản/API bên ngoài.
- Từ điển lưu riêng theo cặp gốc/đích; tự nhận diện → Việt dùng tệp cũ, không xóa bản dịch đã tạo. Chọn cặp xong rồi trích xuất, dịch và bật bản dịch khi chơi.
- APK ký cùng khóa phát triển, package yuri.vnsvault.vn, versionCode 4.
- Nút **Dịch ngay** và **Áp dụng bản dịch** luôn ở đầu màn hình. Sau khi hàng chờ dịch tạo bản dịch, app tự bật bản dịch khi chơi. Nếu chưa có bản dịch, app giải thích rõ cần dịch/nhập từ điển trước.
- Menu trong game WebView có mục **Dịch / Việt hóa**: mở xưởng dịch, bật/tắt bản dịch, kiểm tra trạng thái. MV/MZ và Tyrano cập nhật từ điển cho câu tiếp theo khi quay lại từ xưởng dịch cùng cặp ngôn ngữ; đổi cặp hoặc dịch cơ sở dữ liệu đã nạp cần lưu và mở lại game. Ren'Py và engine native cần mở lại game.
- Thu thập câu chưa dịch theo lô tối đa 100 dòng/yêu cầu, gửi các lô tiếp theo thay vì chỉ 100 câu đầu tiên.



## 0.2.1 — hotfix nhập game chậm

- **Liên kết thư mục game (nhanh):** chọn một thư mục game đã giải nén trong bộ nhớ trong hoặc thẻ SD. Kiểm tra tệp nhận diện engine ở thư mục gốc trước, không sao chép dữ liệu game. Android 11+ có thể yêu cầu quyền quản lý tất cả tệp để các runtime native đọc được đường dẫn trực tiếp; quyền chỉ được mở khi người dùng chọn. App chỉ quét thư mục đã chọn. Nếu không muốn cấp quyền, vẫn dùng sao chép có tiến độ.
- **Sao chép thư mục / ZIP / 7z:** tiến độ theo số tệp, dung lượng và tên tệp, cập nhật tối đa vài lần/giây; nút Hủy dừng đọc/ghi và dọn bản sao chưa hoàn thành. Không xóa tệp từ nguồn. ZIP/7z vẫn phải giải nén. ASAR đóng gói có thể cần chế độ sao chép.
- Liên kết được lưu trong danh sách thư viện. Native runtime có thể ghi save trong thư mục đã liên kết khi chạy game; MV/MZ vẫn dùng cầu save riêng và chỉ nhập save cũ lần đầu khi khởi chạy.
- Test fixture 5.000 tệp tài nguyên RPG nhận diện engine trực tiếp bằng marker, không sao chép game; đây là test desktop, không phải benchmark trên A17 5G. 35 kiểm thử dữ liệu passed. Không tuyên bố mọi game/RTP/plugin đã được thử trên Android.
- Package giữ `yuri.vnsvault.vn`; versionCode 3; APK ký bằng cùng khóa development của v0.2.0 để cập nhật chồng lên bản cũ.

### Việt hóa bản 0.2.1
- Giao diện dịch, Trainer, trợ giúp, thông báo và lỗi của các script hỗ trợ đã được chuyển sang tiếng Việt.
- Các chuỗi giao diện Android của mkxp-z được Việt hóa; giữ nguyên tên engine, mã lệnh, biểu thức nhận diện trò chơi và biến định dạng.
- Không tự sửa lời thoại gốc của game; dùng công cụ Việt hóa và chọn ngôn ngữ đích tiếng Việt để dịch nội dung game.

### Khắc phục âm thanh
- WebView nối lại AudioContext khi người chơi chạm màn hình hoặc quay lại game; menu trong game có mục Khôi phục âm thanh.
- Với RPG Maker MV/MZ, nếu tên tệp viết hoa/thường khác nhau hoặc game chỉ có OGG thay cho M4A (hoặc ngược lại), máy chủ cục bộ thử tệp tương ứng, kể cả tên đuôi âm thanh mã hóa của MV. Không chuyển đổi hoặc chỉnh sửa nhạc game.
- Nút âm lượng điều khiển âm lượng đa phương tiện trong trình chơi WebView. Kiểm tra thực tế trên điện thoại vẫn cần thiết.



## 0.2.0 — phiên bản Android đa engine

- Thư viện game Android và giao diện quản lý theo thiết kế tham khảo Tsumigeya.
- Tích hợp các runtime chơi game, xưởng Việt hóa, Trainer và quản lý save.
