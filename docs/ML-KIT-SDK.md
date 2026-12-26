# Google ML Kit SDK cho Yuri VNSVault
Yuri dùng SDK Google ML Kit dành cho Android qua Google Maven. Phiên bản cố định trong Gradle ở v0.2.21:

| Thành phần | Maven | File chính thức |
| --- | --- | --- |
| Dịch ngoại tuyến | `com.google.mlkit:translate:17.0.3` | [AAR](https://dl.google.com/dl/android/maven2/com/google/mlkit/translate/17.0.3/translate-17.0.3.aar) · [POM](https://dl.google.com/dl/android/maven2/com/google/mlkit/translate/17.0.3/translate-17.0.3.pom) |
| Nhận diện ngôn ngữ | `com.google.mlkit:language-id:17.0.6` | [AAR](https://dl.google.com/dl/android/maven2/com/google/mlkit/language-id/17.0.6/language-id-17.0.6.aar) · [POM](https://dl.google.com/dl/android/maven2/com/google/mlkit/language-id/17.0.6/language-id-17.0.6.pom) |

Dùng script để tải bản chính thức và kiểm tra SHA-256. Không cần API key.

```bash
python3 tools/download-mlkit-sdk.py
```

Trên Termux, có thể lưu bộ SDK (không phải model) vào bộ nhớ chung:

```bash
termux-setup-storage
python tools/download-mlkit-sdk.py --output "/storage/emulated/0/Download/Yuri VNSVault/Google ML Kit SDK"
```

Script tải hai gói AAR cùng POM, tổng khoảng 30 MB. Đây là các dependency trực tiếp, không phải toàn bộ dependency bắc cầu cần để build Android; Gradle tự giải quyết các dependency đó từ Google Maven/Maven Central. Sau một lần build hoàn tất, Gradle có thể dùng cache đã tải cho lần build ngoại tuyến.

## SDK khác với model ngôn ngữ

File AAR chứa mã thực thi của SDK chứ không phải gói model tiếng Việt hay tất cả ngôn ngữ. Người dùng Yuri mở **Cài đặt → Models → Google ML Kit**, chọn ngôn ngữ và tải lần đầu; SDK chính thức quản lý vị trí model và xác nhận model sẵn sàng. Không sao chép các file model nội bộ sang thư mục khác hoặc nhập lại thủ công: API chính thức không hỗ trợ cách đó.

- [Hướng dẫn Google ML Kit Android](https://developers.google.com/ml-kit/language/translation/android?hl=vi)
- [Cách phân phối model chính thức: Translate dùng tải động](https://developers.google.com/ml-kit/tips/installation-paths)
- [API quản lý model và kiểm tra trạng thái](https://developers.google.com/android/reference/com/google/mlkit/common/model/RemoteModelManager)

SDK và model của Google chịu [Điều khoản ML Kit](https://developers.google.com/ml-kit/terms) và [Điều khoản Google APIs](https://developers.google.com/terms), không thuộc giấy phép GPL-3.0 của mã nguồn Yuri. Maven POM trỏ tới Điều khoản ML Kit; repo này không mirror lại gói SDK độc quyền hoặc model Google mà chỉ lưu link tải chính thức và script kiểm tra tính toàn vẹn. Thư mục `build/` không được commit.
