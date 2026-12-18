# Kế hoạch triển khai `lenshub-rental` (Implementation Plan)

Kế hoạch chia làm từng bước nhỏ theo thứ tự thực hiện của đề bài; mỗi bước đều có tệp tác động và cách kiểm chứng chạy thật trước khi commit.

---

## Bước 1: Chuẩn bị quy ước, đặc tả và kế hoạch (Mục 4.5)
- **Tệp tạo/cập nhật**:
  - `AGENTS.md` (quy ước dự án cho agent)
  - `docs/SPEC.md` (đặc tả chi tiết, trường hợp biên, phạm vi không làm, quyết định trả sớm)
  - `docs/PLAN.md` (kế hoạch từng bước)
  - `submission.md` (điền Mục 1)
- **Cách kiểm chứng**: Rà soát chéo 3 tài liệu với toàn bộ yêu cầu Mục 3 & 4 của đề bài; xác nhận không thiếu trường hợp biên hay quy tắc trả sớm.

---

## Bước 2: Hoàn thiện Mục 4.1 – Sửa lỗi lọc ngày, lọc loại thiết bị và Nhận máy
- **Backend**:
  - `RentalService.java`:
    - Sửa `listRentals(statusFilter, categoryFilter, dateFilter)`: parse `dateFilter` bằng `parseStrictDate`, sửa điều kiện lọc ngày thành `!r.getStartDate().isAfter(targetDate) && !r.getEndDate().isBefore(targetDate)`, thêm lọc `DeviceCategory` (`CAMERA`/`LENS`, sai → `400`).
    - Thêm `pickUpRental(Long rentalId)`: kiểm tra `404`, trạng thái `RESERVED` (`409`), trong kỳ thuê `startDate <= TODAY <= endDate` (`409`), chuyển sang `PICKED_UP`.
  - `RentalController.java`: thêm `@RequestParam(required = false) String category` ở `GET /api/rentals`; thêm `@PostMapping("/{id}/pickup")`.
- **Frontend**:
  - `frontend/src/api/rentalsApi.js`: truyền `category` trong `fetchRentals`; thêm `pickUpRental(id)`.
  - `frontend/src/App.jsx`: thêm ô `<select>` lọc theo loại (`CAMERA`, `LENS`) và nút **Nhận máy** cho đơn `RESERVED`.
- **Cách kiểm chứng**:
  - Nạp lại `init.sql`, chạy Backend (`.\gradlew.bat bootRun`) và Frontend (`npm run dev`).
  - Dùng `curl.exe` và giao diện web kiểm tra: lọc ngày `2026-12-22` (thấy đơn #3, #6), lọc ngày sai `2026-13-01` (`400`), lọc loại `CAMERA`/`LENS` kết hợp status + date, loại sai (`400`), nhận máy thành công đơn #1 (`RESERVED`, trong kỳ), nhận máy đơn ngoài kỳ (#2 → `409`), nhận đơn sai trạng thái (#3 → `409`), nhận đơn không tồn tại (#999 → `404`).
  - Chạy `npm run build` trong `frontend/` không lỗi; ghi kết quả thật vào Mục 2 của `submission.md` rồi commit tiến độ 1.

---

## Bước 3: Hoàn thiện Mục 4.2 – Gia hạn đơn thuê và lưu lịch sử MySQL
- **Backend & MySQL**:
  - Tạo entity `model/RentalExtension.java` (`@Table(name = "rental_extensions")`) và `repository/RentalExtensionRepository.java`.
  - Tạo DTO `dto/ExtendRentalRequest.java`.
  - `RentalService.java`: thêm `getRentalDetail(Long id)` và `@Transactional extendRental(Long id, String rawNewEndDate)` với đầy đủ kiểm tra `404`/`409`/`400`, công thức phí bậc thang (1–3 ngày 100%, từ ngày 4 là 80%), kiểm tra trùng lịch phần ngày thêm `[oldEndDate+1, newEndDate]`, cập nhật `rentals` và lưu `rental_extensions`.
  - `RentalController.java`: thêm `GET /api/rentals/{id}` và `POST /api/rentals/{id}/extend`.
- **Frontend**:
  - `rentalsApi.js`: thêm `fetchRentalDetail(id)` và `extendRental(id, newEndDate)`.
  - `App.jsx`: thêm nút **Gia hạn** (nhập `newEndDate`) và nút **Lịch sử** xem danh sách lịch sử gia hạn từng đơn từ MySQL.
- **Cách kiểm chứng**:
  - Nạp lại `init.sql`, khởi động lại Backend để Hibernate tạo bảng `rental_extensions`.
  - Kiểm tra bằng `curl.exe` và giao diện: gia hạn 1–3 ngày (100%), gia hạn 4–7 ngày (80% từ ngày 4), gia hạn trùng đơn khác (kể cả chạm ngày bắt đầu đơn khác #7 → `2026-12-24` bị #8 chặn `409`), đơn `CANCELLED` (#12) không chặn gia hạn của #6, gia hạn lần 3 (#9 → `409`), gia hạn đơn quá hạn (#10 → `409`), `newEndDate` sai/nhỏ hơn bằng ngày cũ/quá 7 ngày (`400`), tải lại trang vẫn xem được lịch sử gia hạn.
  - Chạy `npm run build`, ghi kết quả thật vào Mục 3 của `submission.md` rồi commit tiến độ 2.

---

## Bước 4: Hoàn thiện Mục 4.3 – Trả máy, quyết toán tiền cọc, quy tắc trả sớm và Báo cáo
- **Backend**:
  - Tạo DTO `dto/ReturnRentalRequest.java` (nhận `damageFee` dạng `JsonNode` hoặc kiểm tra chặt kiểu số nguyên `>= 0`).
  - `RentalService.java`:
    - Thêm `returnRental(Long id, ReturnRentalRequest request)`: kiểm tra `404`/`409`/`400`, tính phí trễ (ngày 1–2 là 50%, từ ngày 3 là 100%, trần bằng `deposit`), áp dụng quy tắc trả sớm (không hoàn rentalFee, `lateFee = 0`), tính `refundAmount` và `extraCharge`, lưu `RETURNED` và `returnedDate = TODAY`.
    - Thêm `getReturnReport(String rawFrom, String rawTo)`: kiểm tra `400` khi thiếu/sai ngày/`from > to`, tính `returnedCount`, `lateCount`, `lateRate`, `revenue`.
  - `RentalController.java`: thêm `POST /api/rentals/{id}/return` và `GET /api/reports/returns` (hoặc `ReportController.java`).
- **Frontend**:
  - `rentalsApi.js`: thêm `returnRental(id, damageFee)` và `fetchReturnReport(from, to)`.
  - `App.jsx`: thêm nút **Trả máy** (nhập `damageFee`, mặc định 0) cho đơn `PICKED_UP`, hiển thị thông tin quyết toán (`lateFee`, `damageFee`, `refundAmount`, `extraCharge`, `returnedDate`) và khu vực **Báo cáo trả máy** theo `from`–`to`.
- **Cách kiểm chứng**:
  - Kiểm tra trên dữ liệu thực tế: trả trễ 1–2 ngày (#10), trả trễ từ 3 ngày chạm trần cọc (#11), có `damageFee` vượt/không vượt cọc, `damageFee` âm hoặc sai kiểu (`400`), trả đơn chưa nhận máy (`409`), sau `RETURNED` thử nhận máy/gia hạn (`409`), trả sớm (#7 — kiểm tra đúng đặc tả), xem báo cáo khoảng ngày và báo cáo thiếu/sai ngày (`400`).
  - Chạy lại trọn vẹn chức năng có sẵn (`POST /api/rentals`, lọc trạng thái) + kiểm tra Console trình duyệt không lỗi đỏ + `npm run build`.
  - Ghi kết quả thật vào Mục 4 của `submission.md` rồi commit tiến độ 3.

---

## Bước 5: Phản biện mã agent (`sample-agent.diff`) và hoàn tất bàn giao (Mục 4.4 & 4.5)
- **Tệp cập nhật**: `submission.md` (Mục 5 và Mục 6, thông tin phiên bản Java/Node.js).
- **Cách kiểm chứng**:
  - Đối chiếu 3 lỗi trong `sample-agent.diff` với quy tắc nghiệp vụ, kiểm tra ví dụ số liệu trên `init.sql`.
  - Chạy `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` để dán kết quả vào Mục 6 `submission.md`, đảm bảo không lộ `.env` hay thư mục build trước khi commit cuối và đẩy lên GitHub.
