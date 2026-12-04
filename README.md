# EduHub Telemetry Service

Ứng dụng web Spring Boot cung cấp giao diện chat streaming với các model Ollama và trang **AI Usage Monitoring** dành cho quản trị viên. Khi một yêu cầu chat dùng model khác model đang hoạt động, BE đợi các lượt chat hiện tại kết thúc, gỡ model cũ khỏi bộ nhớ rồi mới bắt đầu lượt mới. Dashboard tổng hợp mức sử dụng AI theo thời gian, token, model, tính năng, nguồn và trạng thái; đồng thời hiển thị bảng xếp hạng người dùng/model và các request lỗi. Service cung cấp REST API cho chat, hồ sơ ứng dụng và truy vấn telemetry, lưu dữ liệu bằng H2, đồng thời yêu cầu API key cho các endpoint được bảo vệ.

## API thống kê AI usage

Các API dưới đây nhận bộ lọc tùy chọn `from`, `to` (ISO-8601), `userId`, `feature`, `model`, `source` và `status`.

| Endpoint | Mô tả |
|---|---|
| `GET /api/ai-usage-logs/summary` | Tổng request, token, trạng thái và thời lượng trung bình |
| `GET /api/ai-usage-logs/trends` | Usage theo thời gian; `interval=HOUR`, `DAY` (mặc định) hoặc `MONTH` |
| `GET /api/ai-usage-logs/breakdown` | Phân bổ theo model, feature và source |
| `GET /api/ai-usage-logs/top-users` | Người dùng nhiều request nhất; `limit` mặc định 10, tối đa 100 |
| `GET /api/ai-usage-logs/top-models` | Model được dùng nhiều nhất; `limit` mặc định 10, tối đa 100 |
| `GET /api/ai-usage-logs/errors` | Danh sách phân trang request lỗi/timeout; `page` mặc định 0, `size` mặc định 50 |

Yêu cầu: Java 21 và Ollama. Hướng dẫn cài đặt/chạy nhanh: [INSTRUCTIONS.md](INSTRUCTIONS.md).
