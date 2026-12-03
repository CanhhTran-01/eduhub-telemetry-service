# Hướng dẫn cài đặt và chạy

1. Cài Java 21 và [Ollama](https://ollama.com/download), mở Ollama rồi tải model muốn dùng, ví dụ: `ollama pull qwen3:8b`.
2. Clone project bằng [bộ script clone repository](https://github.com/CanhhTran-01/eduhub-telemetry-installer#readme). Script sẽ hỏi link Git và ổ đĩa đích, sau đó tự chạy bước thiết lập.
3. Trong phần cấu hình, nhập `SERVER_PORT`, `DB_PASSWORD` (có thể để trống nếu không dùng mật khẩu) và `OLLAMA_DEFAULT_MODEL` để cài model mặc định trong danh sách model bạn đã tải 
4. Chọn ổ đĩa lưu bản build. Script sẽ build file JAR, chép `.env` và script chạy vào thư mục `EduhubTelemetry` trên ổ đã chọn; ứng dụng chỉ được build, không tự chạy.

**Khi cần chạy tool:** mở PowerShell/Terminal và chạy lệnh sau. Lệnh đọc vị trí đã lưu khi thiết lập, tự chuyển vào thư mục có `run-telemetry-tool.ps1` rồi chạy file đó. 

**CHÚ Ý:** Ollama cần đang hoạt động trước khi chạy lệnh bên dưới.

```powershell
$installPath = (Get-Content "$env:LOCALAPPDATA\EduhubTelemetry\install-path.txt" -Raw).Trim(); Set-Location $installPath; & .\run-telemetry-tool.ps1
```

Sau khi khởi động, truy cập `http://localhost:<SERVER_PORT>` (ví dụ `http://localhost:8082`).
