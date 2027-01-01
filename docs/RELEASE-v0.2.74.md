# Mã nguồn và kiểm tra bản v0.2.74 (ARM64)

Từng plugin Godot được build riêng trên commit tương ứng để hỗ trợ đúng runtime. Các file APK bên dưới đã được ký cùng chứng chỉ Yuri. Mã nguồn app chính và Ren'Py là commit đã build; tag v0.2.74 hợp nhất nhánh tính năng với tài liệu phát hành.

| APK | Source commit | CI build | SHA-256 |
| --- | --- | --- | --- |
| Yuri-VNSVault-v0.2.74-arm64.apk | [bd9db4e321](https://github.com/chiuaquang/Yuri-VNSVault/tree/bd9db4e321d9882f4b5fd67b792bd824b259447e) | [53168666310](https://github.com/chiuaquang/Yuri-VNSVault/actions/runs/53168666310) | `c804ced73ee8acc84b3591ca7491eec33a12dbd4c8f379f4f4abbb8e593aca23` |
| Yuri-RenPy-Plugin-v0.2.74-arm64.apk | [bd9db4e321](https://github.com/chiuaquang/Yuri-VNSVault/tree/bd9db4e321d9882f4b5fd67b792bd824b259447e) | [53168666310](https://github.com/chiuaquang/Yuri-VNSVault/actions/runs/53168666310) | `cf485420862511b53ae444460ac864d80ac3e136eea3844564139a3a500e375e` |
| Yuri-Godot-3.6.3-Plugin-v0.2.74-arm64.apk | [4811fb50dd](https://github.com/chiuaquang/Yuri-VNSVault/tree/4811fb50dd2000569509cefe29d3f03db15db1d4) | [53150898440](https://github.com/chiuaquang/Yuri-VNSVault/actions/runs/53150898440) | `5fa675f95bdaa3611bffc94590939ac9ea8e9d2e32f673b543b205d44b0ca4c8` |
| Yuri-Godot-4.6.3-Plugin-v0.2.74-arm64.apk | [2e1a22d874](https://github.com/chiuaquang/Yuri-VNSVault/tree/2e1a22d8747fadea15418e53bbbfd7ad1616faa4) | [53160181123](https://github.com/chiuaquang/Yuri-VNSVault/actions/runs/53160181123) | `9664bd8395ae18b97fee442434f7410ed435fc126be4f1741497c30c7269829c` |
| Yuri-Godot-4.7.2-Plugin-v0.2.74-arm64.apk | [4c03c3732d](https://github.com/chiuaquang/Yuri-VNSVault/tree/4c03c3732d03e3d16f3832895f6b56e1fb2f6d47) | [53151073822](https://github.com/chiuaquang/Yuri-VNSVault/actions/runs/53151073822) | `8f33244fddab4243277649d7ecc11544cc8fe076fa9bb78cc3b0ceab5ffe1d55` |

Godot 3.6.3, 4.6.3 và 4.7.2 là Beta, chỉ chơi game; không hỗ trợ Việt hóa của Yuri. 4.7.2 có quyền mạng để dùng các tính năng tải nội dung do game cung cấp. Giữ đúng plugin đang sử dụng để bảo toàn save. Không gỡ plugin cũ nếu chưa sao lưu.

## Giấy phép

Các runtime Godot giữ giấy phép MIT và bản quyền upstream. Plugin 4.7.2 tích hợp Spine 4.3 chính thức từ [source a58210a5](https://github.com/EsotericSoftware/spine-runtimes/tree/a58210a5f2e4230ddf3a4286b3161d23ba773af0); APK chứa giấy phép và thông báo bản quyền Spine riêng, không cấp lại dưới GPL-3.0 hay MIT. Việc tích hợp hoặc chỉnh sửa tiếp runtime phải tuân thủ [Spine Editor License, mục 2](https://esotericsoftware.com/spine-editor-license) và [Spine Runtimes License](https://esotericsoftware.com/spine-runtimes-license). Đây là runtime chơi game, không phải trình chỉnh sửa Spine. Không chứa game, nội dung game hoặc khóa kích hoạt Spine.

Xem giấy phép các thành phần khác trong APK và [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md).
