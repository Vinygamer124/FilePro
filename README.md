# File Pro (Material 3 file manager)

Kiến trúc "stub + engine":
- `app/`    : APK cài đặt, cực nhẹ (Java thuần, ~vài trăm KB): bộ nạp (AppComponentFactory + DexClassLoader) + Shizuku provider.
- `engine/` : toàn bộ app (Compose, Media3 + FFmpeg, Coil...). Workflow build thành `engine-arm64.apk`, đưa lên GitHub Release.
- `shared/` : AIDL Shizuku service + FileProvider (nằm trong stub, engine dùng chung).
Lần mở đầu tiên stub tải engine (kiểm SHA-256) vào bộ nhớ riêng, giải nén .so, rồi nạp. Các lần sau mở thẳng.

## Dùng
1. Tạo repo **public** trên GitHub, đẩy toàn bộ thư mục lên nhánh `main`.
2. (Tuỳ chọn) Secrets `KS_B64` (keystore base64), `KS_PASS`, `KS_ALIAS` để ký cố định; không có thì ký debug.
3. Actions chạy xong -> Releases -> tải `FilePro.apk`.
4. Cấp "Quyền quản lý toàn bộ tệp". Android/data: cài Shizuku, khởi động, bấm biểu tượng khiên ở trang chủ.
