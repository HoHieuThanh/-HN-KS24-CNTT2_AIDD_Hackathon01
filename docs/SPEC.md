# Đặc tả kỹ thuật `lenshub-rental` (Specification)

Tài liệu đặc tả chi tiết các yêu cầu nghiệp vụ (Mục 4.1, 4.2, 4.3), các trường hợp biên, phạm vi không làm và quy tắc tự quyết cho trường hợp trả máy sớm.

---

## 1. Quy ước nền & Mô hình dữ liệu

- **Ngày hệ thống**: `TODAY` đọc từ cấu hình `lenshub.today` (`LENSHUB_TODAY=2026-12-21`).
- **Kỳ thuê**: bao gồm cả `startDate` và `endDate`. Số ngày thuê = `(endDate - startDate) + 1`.
- **Trạng thái giữ thiết bị**: chỉ `RESERVED` và `PICKED_UP` giữ thiết bị. Các đơn `CANCELLED` và `RETURNED` không giữ thiết bị.
- **Trùng lịch**: hai khoảng `[startA, endA]` và `[startB, endB]` trùng nhau khi `startA <= endB && startB <= endA` (chung ít nhất 1 ngày).
- **Bảng CSDL mới tự thiết kế (`rental_extensions`)**:
  - Tự động tạo bởi Hibernate (`spring.jpa.hibernate.ddl-auto=update`) mà không cần sửa `database/init.sql`.
  - Các cột:
    - `id` (`BIGINT AUTO_INCREMENT PRIMARY KEY`)
    - `rental_id` (`BIGINT NOT NULL`, FK hoặc tham chiếu tới `rentals.id`)
    - `old_end_date` (`DATE NOT NULL`)
    - `new_end_date` (`DATE NOT NULL`)
    - `added_days` (`INT NOT NULL`)
    - `fee` (`INT NOT NULL`)
    - `created_at` (`DATE NOT NULL`, ghi nhận `TODAY`)

---

## 2. Đặc tả chi tiết từng chức năng

### 2.1. Mục 4.1 – Sửa lỗi lọc theo ngày, lọc theo loại và Nhận máy

#### A. `GET /api/rentals`
- **Query params** (đều tùy chọn): `status`, `category`, `date`.
- **Quy tắc xử lý**:
  - `status`: nếu có (khác rỗng), phải thuộc `RentalStatus` (`RESERVED`, `PICKED_UP`, `RETURNED`, `CANCELLED`). Sai → `400`.
  - `category`: nếu có (khác rỗng), phải thuộc `DeviceCategory` (`CAMERA`, `LENS`). Sai → `400`.
  - `date`: nếu có (khác rỗng), kiểm tra đúng `YYYY-MM-DD` và là ngày lịch hợp lệ (`parseStrictDate`). Sai → `400` (sửa lỗi trả `500` cũ).
  - Lọc theo ngày `D`: trả mọi đơn có `startDate <= D && endDate >= D` (sửa lỗi cũ bỏ sót `endDate == D`).
  - Kết hợp đồng thời cả 3 bộ lọc bằng phép AND, sắp xếp kết quả tăng dần theo `id`.
- **Response `200`**: `{ "rentals": [ ... ] }`.
- **Giao diện React**: thêm `<select>` lọc theo loại thiết bị (`Tất cả loại`, `CAMERA`, `LENS`), kết hợp cùng bộ lọc trạng thái và ngày hiện có.

#### B. `POST /api/rentals/{id}/pickup` (Nhận máy)
- **Đầu vào**: `id` trên path.
- **Quy tắc kiểm tra**:
  1. Không tìm thấy đơn `id` → `404` (`Rental not found`).
  2. Trạng thái đơn khác `RESERVED` (`PICKED_UP`, `RETURNED`, `CANCELLED`) → `409`.
  3. Ngoài kỳ thuê (`TODAY < startDate` hoặc `TODAY > endDate`) → `409`.
- **Hành động**: đổi `status` từ `RESERVED` → `PICKED_UP`, lưu DB.
- **Response `200`**: `{ "rental": { ... } }`.
- **Giao diện React**: hiển thị nút **Nhận máy** cho đơn `RESERVED` (hoặc hiển thị thao tác và báo lỗi từ API nếu ngoài kỳ thuê).

---

### 2.2. Mục 4.2 – Gia hạn đơn thuê có tính phí và lưu lịch sử

#### A. `POST /api/rentals/{id}/extend`
- **Request Body**: `{ "newEndDate": "YYYY-MM-DD" }`.
- **Thứ tự và quy tắc kiểm tra**:
  1. Không tìm thấy đơn `id` → `404`.
  2. Trạng thái đơn là `RETURNED` hoặc `CANCELLED` (không thuộc `RESERVED`, `PICKED_UP`) → `409`.
  3. `newEndDate` thiếu, rỗng, sai định dạng `YYYY-MM-DD` hoặc không phải ngày hợp lệ → `400`.
  4. `newEndDate <= currentEndDate` (không sau ngày kết thúc hiện tại) → `400`.
  5. `addedDays = ChronoUnit.DAYS.between(currentEndDate, newEndDate) > 7` → `400`.
  6. Đơn quá hạn (`currentEndDate < TODAY`) → `409`.
  7. Đã gia hạn tối đa (`extensionCount >= 2`) → `409`. *(Lưu ý: `>= 2`, không phải `> 2`.)*
  8. **Trùng lịch phần ngày thêm**: kiểm tra khoảng ngày thêm `[currentEndDate + 1, newEndDate]` có trùng với bất kỳ đơn nào khác (`other.id != rental.id`) cùng `device.id` và có trạng thái trong `[RESERVED, PICKED_UP]` theo `periodsOverlap(currentEndDate.plusDays(1), newEndDate, other.startDate, other.endDate)` hay không. Nếu trùng (kể cả khi `other.startDate == newEndDate`) → `409`. Đơn `CANCELLED` và `RETURNED` không chặn.
- **Công thức tính phí (riêng cho từng lần gia hạn)**:
  - `fullPriceDays = Math.min(addedDays, 3)` (ngày thêm thứ 1–3: **100%** giá ngày).
  - `discountedDays = Math.max(0, addedDays - 3)` (từ ngày thêm thứ 4 trở đi: **80%** giá ngày).
  - `fee = fullPriceDays * dailyRate + (int) Math.round(discountedDays * dailyRate * 0.8)`.
- **Cập nhật & Lưu trữ (`@Transactional`)**:
  - Cập nhật trên `Rental`: `endDate = newEndDate`, `extensionCount = extensionCount + 1`, `extensionFee = extensionFee + fee`.
  - Thêm 1 bản ghi vào `rental_extensions`: `rentalId`, `oldEndDate`, `newEndDate`, `addedDays`, `fee`, `createdAt = TODAY`.
- **Response `200`**:
  ```json
  {
    "rental": { ... },
    "fee": 1380000,
    "history": [ ... ]
  }
  ```

#### B. `GET /api/rentals/{id}` (Xem chi tiết & lịch sử gia hạn)
- Không tìm thấy `id` → `404`.
- **Response `200`**: `{ "rental": { ... }, "history": [ ... ] }` (sắp xếp `history` tăng dần theo `id`).
- **Giao diện React**:
  - Nút **Gia hạn** trên từng đơn `RESERVED` / `PICKED_UP` cho phép nhập `newEndDate` và gọi API gia hạn.
  - Nút **Lịch sử** (hoặc panel/modal chi tiết) gọi `GET /api/rentals/{id}` để xem lịch sử các lần gia hạn đã lưu trong MySQL (tải lại trang vẫn còn).

---

### 2.3. Mục 4.3 – Trả máy, quyết toán tiền cọc và Báo cáo

#### A. `POST /api/rentals/{id}/return`
- **Request Body**: `{ "damageFee": <số nguyên >= 0> }` (body có thể rỗng hoặc bỏ qua `damageFee` → mặc định `0`).
- **Quy tắc kiểm tra**:
  1. Không tìm thấy đơn `id` → `404`.
  2. Trạng thái đơn khác `PICKED_UP` (`RESERVED`, `RETURNED`, `CANCELLED`) → `409`.
  3. `damageFee`: nếu có truyền thì phải là số nguyên `>= 0`. Nếu là `null` tường minh không hợp lệ, số âm, số thực (`10.5`), chuỗi không phải số, boolean hoặc vượt phạm vi `int` → `400`. Nếu không truyền key `damageFee` hoặc body rỗng → `damageFee = 0`.
- **Tính phí trễ & quyết toán**:
  - `lateDays = Math.max(0, (int) ChronoUnit.DAYS.between(rental.getEndDate(), TODAY))`
  - Nếu `lateDays == 0` → `lateFee = 0`.
  - Nếu `lateDays > 0`:
    - `firstTwoDays = Math.min(lateDays, 2)` (ngày trễ 1–2: **50%** giá ngày mỗi ngày).
    - `extraLateDays = Math.max(0, lateDays - 2)` (từ ngày trễ thứ 3: **100%** giá ngày mỗi ngày).
    - `rawLateFee = (int) Math.round(firstTwoDays * dailyRate * 0.5) + extraLateDays * dailyRate`.
    - `lateFee = Math.min(rawLateFee, rental.getDeposit())` (trần không vượt quá tiền cọc).
  - `totalDue = (long) lateFee + damageFee`
  - `refundAmount = (int) Math.max(0L, rental.getDeposit() - totalDue)`
  - `extraCharge = (int) Math.max(0L, totalDue - rental.getDeposit())`
- **Cập nhật**:
  - Lưu `lateFee`, `damageFee`, `refundAmount`, `extraCharge`, đổi `status = RETURNED`, ghi `returnedDate = TODAY`.
  - Sau khi `RETURNED`, mọi thao tác nhận máy hoặc gia hạn trên đơn này đều trả `409`.
- **Response `200`**: `{ "rental": { ... } }`.

#### B. Quy tắc tự quyết định: Khách trả máy trước ngày kết thúc (`TODAY < endDate`)
- **Câu hỏi đặt ra**: Khi khách hàng đang thuê (`PICKED_UP`) và trả thiết bị sớm trước `endDate` (tức `TODAY < endDate`), cửa hàng có hoàn lại tiền thuê (hoặc phí gia hạn) cho những ngày chưa sử dụng hay không, và tính quyết toán như thế nào?
- **Quyết định**: **Không hoàn lại tiền thuê hay phí gia hạn của những ngày chưa sử dụng**. Đơn vẫn giữ nguyên `rentalFee` và `extensionFee`, tính `lateDays = 0`, `lateFee = 0`. Quyết toán tiền cọc thực hiện như bình thường dựa trên `damageFee`: `refundAmount = max(0, deposit - damageFee)`, `extraCharge = max(0, damageFee - deposit)`, cập nhật `status = RETURNED` và `returnedDate = TODAY`.
- **Lý do**:
  1. Thiết bị đã được khóa lịch phục vụ riêng cho khách trong suốt kỳ `[startDate, endDate]`, khiến cửa hàng không thể cho khách khác thuê trong các ngày đó.
  2. Cấu trúc bảng `rentals` và công thức doanh thu của hệ thống (`rentalFee + extensionFee + lateFee + damageFee`) không có khoản khấu trừ hoàn tiền thuê; giữ nguyên `rentalFee` và `extensionFee` đảm bảo `refundAmount` chỉ phản ánh phần hoàn lại từ tiền cọc `deposit`, nhất quán dữ liệu kế toán.
  3. Chuyển trạng thái sang `RETURNED` ngay giúp thiết bị sẵn sàng cho các đơn thuê mới nếu cần.
- **Ca kiểm chứng (Test case)**:
  - Trên dữ liệu mẫu `init.sql`: Đơn **#7** (`device_id = 6` Sigma 35mm Art, `startDate = 2026-12-18`, `endDate = 2026-12-23`, `rentalFee = 600000`, `deposit = 400000`, `status = PICKED_UP`).
  - Thực hiện trả máy vào ngày hệ thống `TODAY = 2026-12-21` (trả sớm 2 ngày so với `2026-12-23`) với `damageFee = 0`.
  - Kết quả mong đợi: HTTP `200`, `status = RETURNED`, `returnedDate = 2026-12-21`, `rentalFee = 600000` (không đổi), `lateFee = 0`, `damageFee = 0`, `refundAmount = 400000`, `extraCharge = 0`.

#### C. `GET /api/reports/returns?from=YYYY-MM-DD&to=YYYY-MM-DD` (Báo cáo trả máy)
- **Quy tắc kiểm tra**:
  - Thiếu `from` hoặc `to`, hoặc rỗng → `400`.
  - `from` hoặc `to` sai định dạng / không phải ngày lịch hợp lệ → `400`.
  - `from.isAfter(to)` → `400`.
- **Quy tắc tính toán**:
  - Tập đơn: mọi đơn có `status == RETURNED` và `returnedDate != null && !returnedDate.isBefore(from) && !returnedDate.isAfter(to)` (tính cả hai đầu `from` và `to`).
  - `returnedCount`: số lượng đơn trong tập trên.
  - `lateCount`: số đơn trong tập trên có `returnedDate.isAfter(endDate)`.
  - `lateRate`: nếu `returnedCount == 0` → `0`; ngược lại `Math.round(lateCount * 100.0 / returnedCount)` (tỷ lệ %, làm tròn số nguyên).
  - `revenue`: tổng `(long) rentalFee + extensionFee + lateFee + damageFee` của các đơn trong tập trên.
- **Response `200`**:
  ```json
  {
    "from": "2026-12-01",
    "to": "2026-12-21",
    "returnedCount": 5,
    "lateCount": 3,
    "lateRate": 60,
    "revenue": 6430000
  }
  ```
- **Giao diện React**: có khu vực Báo cáo trả máy với ô chọn ngày `Từ ngày (from)`, `Đến ngày (to)`, nút xem báo cáo, hiển thị số đơn đã trả, số đơn trả trễ, tỷ lệ trả trễ (%) và tổng doanh thu.

---

## 3. Tổng hợp trường hợp biên (Edge Cases)
1. **Lọc ngày `2026-12-22`**: đơn kết thúc đúng `2026-12-22` (như #3, #6) phải xuất hiện.
2. **Ngày lọc/gia hạn/báo cáo sai**: `2026-13-01`, `2026-02-29` (2026 không nhuận), `2026-12-1` (thiếu số 0), chuỗi rỗng ở báo cáo → đều trả `400`, không bao giờ trả `500`.
3. **Nhận máy ngoài kỳ thuê**: `TODAY = 2026-12-21`, đơn `startDate = 2026-12-24` (#2) → `409`; đơn `endDate = 2026-12-19` → `409`.
4. **Gia hạn chạm biên số ngày**: thêm 0 ngày (`newEndDate == oldEndDate`) hoặc âm → `400`; thêm đúng 7 ngày → hợp lệ; thêm 8 ngày → `400`.
5. **Gia hạn đúng ngày bắt đầu đơn khác**: đơn #7 (`endDate = 2026-12-23`, Sigma 35mm Art) gia hạn lên `2026-12-24` trùng ngày bắt đầu của đơn #8 (`2026-12-24` → `2026-12-25`, `RESERVED`) → phải chặn `409`.
6. **Đơn `CANCELLED` không chặn gia hạn**: đơn #6 (Sony FE 85mm, `endDate = 2026-12-22`) gia hạn lên `2026-12-24` gặp đơn #12 (`2026-12-23` → `2026-12-24`, `CANCELLED`) → vẫn được phép gia hạn.
7. **Gia hạn lần thứ 3**: đơn #9 (`extensionCount = 2`) thử gia hạn tiếp → `409`.
8. **Gia hạn đơn quá hạn**: đơn #10 (`endDate = 2026-12-19 < 2026-12-21`) thử gia hạn → `409`.
9. **Phí trễ vượt trần tiền cọc**: đơn #11 (`dailyRate = 350.000`, `deposit = 1.200.000`, `endDate = 2026-12-16`), trả ngày `2026-12-21` (trễ 5 ngày): phí trễ thô `2*175.000 + 3*350.000 = 1.400.000` > `1.200.000` → bị chặn trần `lateFee = 1.200.000`, `refundAmount = 0`, `extraCharge = 0` (nếu `damageFee = 0`).
10. **Có phí hư hỏng vượt cọc**: tổng `lateFee + damageFee > deposit` → `refundAmount = 0`, `extraCharge = lateFee + damageFee - deposit`.
11. **Báo cáo không có đơn nào trong khoảng ngày**: trả `returnedCount = 0`, `lateCount = 0`, `lateRate = 0`, `revenue = 0` (không chia cho 0).

---

## 4. Phạm vi không làm (Out of Scope)
- Không sửa logic `POST /api/rentals` (tạo đơn) ngoài việc đảm bảo không bị ảnh hưởng bởi các thay đổi mới.
- Không thêm chức năng hủy đơn (`CANCELLED`), sửa thông tin thiết bị, đăng nhập/phân quyền hay thanh toán trực tuyến.
- Không thêm tính năng hoàn tiền theo ngày khi trả máy sớm (theo quyết định tại Mục 2.3.B).
- Không sửa đổi tệp `sample-agent.diff` và không thay đổi cấu trúc các bảng có sẵn `devices`, `rentals` trong `database/init.sql`.
