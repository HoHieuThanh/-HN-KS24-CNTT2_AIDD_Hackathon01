# Quy ước dự án `lenshub-rental` (Project Conventions for AI Agents)

Tài liệu này quy định các nguyên tắc bắt buộc khi làm việc trên repository `lenshub-rental` (Backend Java 17 + Spring Boot 3 + MySQL 8, Frontend React + Vite). Mọi thay đổi mã nguồn đều phải kiểm chứng được dựa trên các quy ước dưới đây.

## 1. Cấu trúc và phạm vi tệp
- **Backend**: `lenshub-rental/backend/src/main/java/com/lenshub/`
  - `controller/`: REST controllers, chỉ xử lý HTTP binding và trả response chuẩn, không đặt logic nghiệp vụ phức tạp.
  - `service/`: Chứa toàn bộ business logic, validation ngày/trạng thái/tiền và transaction (`@Transactional`).
  - `repository/`: Spring Data JPA repositories.
  - `model/`: JPA entities và enums ánh xạ trực tiếp với MySQL (`devices`, `rentals`, bảng mới).
  - `dto/`: Request/Response DTOs.
  - `exception/`: `ApiException` và `GlobalExceptionHandler`.
- **Frontend**: `lenshub-rental/frontend/src/`
  - `api/rentalsApi.js`: Toàn bộ các hàm `fetch` gọi `/api/...` qua Vite proxy; mọi lỗi HTTP đều đọc `data.error` và ném `Error`.
  - `App.jsx`: Giao diện React sử dụng state rõ ràng; mọi thao tác thành công/thất bại hiển thị thông báo qua `banner` và làm mới danh sách từ server để đồng bộ dữ liệu bền vững.
- **Tệp không được sửa**:
  - `sample-agent.diff` (tệp đề bài cho Mục 4.4).
  - `lenshub-rental/.env` giá trị `LENSHUB_TODAY=2026-12-21` không được thay đổi.
  - `lenshub-rental/database/init.sql` (giữ nguyên tương thích khi giảng viên chạy lại với `init.sql` gốc hoặc bộ dữ liệu khác có cùng cấu trúc bảng `devices` và `rentals`).

## 2. Quy ước đặt tên và ngôn ngữ mã
- Toàn bộ tên tệp, class, enum, method, biến, bảng CSDL và cột mới phải dùng **tiếng Anh có nghĩa**, theo chuẩn:
  - Java: `PascalCase` cho class/enum, `camelCase` cho method/biến, `UPPER_SNAKE_CASE` cho hằng số.
  - MySQL: `snake_case` cho tên bảng và tên cột (ví dụ `rental_extensions`, `old_end_date`, `created_at`).
  - API JSON: `camelCase` cho tên trường trong request/response.
- Không để comment dư thừa, không để code chết, không viết logic trùng lặp giữa các method (tách helper dùng chung như `findRental`, `parseStrictDate`, `parseNonNegativeInt`).

## 3. Quy ước nghiệp vụ & dữ liệu kiểm chứng được
- **Ngày hệ thống (`TODAY`)**:
  - Luôn lấy thông qua `rentalService.getToday()` (đọc từ `${lenshub.today:2026-12-21}` / `LENSHUB_TODAY`).
  - **Cấm** dùng `LocalDate.now()` hoặc viết cứng ngày `"2026-12-21"` trong logic nghiệp vụ.
- **Dữ liệu tổng quát**:
  - **Cấm** hardcode `id`, tên thiết bị, đơn giá, tiền cọc hay số tiền mẫu từ `init.sql`; mọi phép tính phải đọc từ dữ liệu thực tế trong CSDL.
- **Kiểm tra ngày chặt chẽ**:
  - Mọi tham số ngày (`date`, `newEndDate`, `from`, `to`, `startDate`, `endDate`) phải khớp `^\d{4}-\d{2}-\d{2}$` và parse hợp lệ qua `LocalDate.parse`; sai định dạng hoặc ngày không tồn tại (ví dụ `2026-13-01`, `2026-02-30`) bắt buộc trả HTTP `400`.
- **Tiền tệ**:
  - Toàn bộ số tiền tính bằng số nguyên VND (`int` hoặc `long` cho tổng doanh thu báo cáo), làm tròn đến đồng bằng `Math.round` khi nhân tỷ lệ phần trăm (`0.8`, `0.5`).
- **Chuẩn phản hồi lỗi API**:
  - Mọi lỗi nghiệp vụ hoặc dữ liệu đầu vào phải ném `ApiException(HttpStatus, message)` để trả JSON `{ "error": "<thông báo rõ ràng>" }` với đúng mã HTTP:
    - `400 Bad Request`: sai định dạng, thiếu tham số bắt buộc, giá trị âm/không hợp lệ, `from > to`, `newEndDate <= endDate`, gia hạn quá 7 ngày.
    - `404 Not Found`: không tìm thấy `deviceId` hoặc `rentalId`.
    - `409 Conflict`: vi phạm trạng thái đơn, nhận máy ngoài kỳ thuê, gia hạn đơn quá hạn, gia hạn quá 2 lần, trùng lịch giữ thiết bị.
  - Không để lỗi parse JSON hoặc lỗi tham số trả về `500 Internal Server Error`.

## 4. Quy ước Git, an toàn kho mã và kiểm chứng
- **Không commit bí mật và thư mục sinh tự động**: `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`.
- **Commit theo tiến độ**: giữ commit đầu là starter-kit nguyên bản; mỗi mốc hoàn thành đều kiểm tra chạy thật trước khi commit.
- **Tiêu chí kiểm chứng mỗi bước**:
  1. Backend biên dịch và khởi động được với `init.sql` gốc (`.\gradlew.bat bootRun`), gọi API kiểm tra cả ca thành công và ca lỗi bằng `curl.exe`.
  2. Frontend build thành công không lỗi (`npm run build` trong `frontend/`).
  3. Kiểm tra thao tác trực tiếp trên trình duyệt, tải lại trang (F5) dữ liệu vẫn còn trong MySQL và Console không có lỗi đỏ.
