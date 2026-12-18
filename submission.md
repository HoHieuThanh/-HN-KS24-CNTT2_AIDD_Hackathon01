# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 02
- **Họ và tên: Hồ Hiểu Thanh**
- **Lớp: CNTT2**
- **Link repository GitHub: https://github.com/HoHieuThanh/-HN-KS24-CNTT2_AIDD_Hackathon01**
- **Hệ điều hành: Windows** (Windows / macOS)
- **Phiên bản Java, Node.js:** Java 17 (`Microsoft JDK 17.0.20.1+1-LTS`), Node.js `v24.18.0` (npm `11.16.0`)

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này). Ghi rõ tệp và mục chứa quyết định của bạn về trường hợp trả máy sớm (mục 4.3):

```text
- Quy ước dự án cho agent: AGENTS.md
- Tài liệu đặc tả (bao gồm trường hợp biên và phạm vi không làm): docs/SPEC.md
- Kế hoạch triển khai theo từng bước và cách kiểm: docs/PLAN.md
- Quyết định về trường hợp trả máy sớm (mục 4.3): docs/SPEC.md — Mục 2.3.B (Quy tắc tự quyết định: Khách trả máy trước ngày kết thúc).
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Lọc theo ngày, theo loại, nhận máy)

Ghi đầu vào và kết quả chạy thật: ca thành công và ca lỗi (VD: lọc ngày `2026-12-22`, ngày sai, loại sai, nhận máy chưa tới ngày, nhận máy đơn không tồn tại).

```shell
# Nạp lại dữ liệu mẫu trước khi chạy Backend
Get-Content database/init.sql | mysql -u root -p
.\gradlew.bat bootRun

# Các lệnh kiểm chứng API (PowerShell)
curl.exe -s -w "`nHTTP:%{http_code}`n" "http://localhost:8080/api/rentals?date=2026-12-22"
curl.exe -s -w "`nHTTP:%{http_code}`n" "http://localhost:8080/api/rentals?date=2026-13-01"
curl.exe -s -w "`nHTTP:%{http_code}`n" "http://localhost:8080/api/rentals?status=PICKED_UP&category=LENS&date=2026-12-22"
curl.exe -s -w "`nHTTP:%{http_code}`n" "http://localhost:8080/api/rentals?category=TRIPOD"
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/1/pickup"
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/2/pickup"
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/3/pickup"
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/999/pickup"
```

```text
1) Lọc ngày 2026-12-22 -> HTTP:200
Trả về 4 đơn: #1 (2026-12-21 -> 2026-12-23), #3 (2026-12-19 -> 2026-12-22), #6 (2026-12-20 -> 2026-12-22), #7 (2026-12-18 -> 2026-12-23). Bao gồm đủ đơn #3 và #6 kết thúc đúng ngày 2026-12-22.

2) Lọc ngày sai 2026-13-01 -> HTTP:400
{"error":"date is not a valid calendar date"}

3) Lọc kết hợp status=PICKED_UP&category=LENS&date=2026-12-22 -> HTTP:200
Trả về 2 đơn: #6 (Sony FE 85mm, LENS, PICKED_UP) và #7 (Sigma 35mm Art, LENS, PICKED_UP).

4) Lọc loại sai category=TRIPOD -> HTTP:400
{"error":"Invalid category filter"}

5) Nhận máy thành công đơn #1 (RESERVED, 2026-12-21 -> 2026-12-23, TODAY=2026-12-21) -> HTTP:200
{"rental":{"id":1,"device":{"id":1,"name":"Canon EOS R6",...},"status":"PICKED_UP",...}}

6) Nhận máy đơn #2 chưa tới kỳ thuê (RESERVED, 2026-12-24 -> 2026-12-26) -> HTTP:409
{"error":"Pick-up is only allowed during the rental period"}

7) Nhận máy đơn #3 sai trạng thái (đã PICKED_UP) -> HTTP:409
{"error":"Only RESERVED rentals can be picked up"}

8) Nhận máy đơn #999 không tồn tại -> HTTP:404
{"error":"Rental not found"}
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Gia hạn và lịch sử)

Ghi các ca: thêm 1–3 ngày, thêm từ 4 ngày, trùng đơn khác của cùng thiết bị, gia hạn lần 3, ngày mới sai, đơn quá hạn, xem lịch sử.

```shell
# Nạp lại dữ liệu mẫu, khởi động Backend (Hibernate tự tạo bảng rental_extensions)
Get-Content database/init.sql | mysql -u root -p
.\gradlew.bat bootRun

# Các lệnh kiểm chứng API (PowerShell)
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/1/extend" -H "Content-Type: application/json" -d '{\"newEndDate\":\"2026-12-25\"}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/1/extend" -H "Content-Type: application/json" -d '{\"newEndDate\":\"2026-12-30\"}'
curl.exe -s -w "`nHTTP:%{http_code}`n" "http://localhost:8080/api/rentals/1"
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/9/extend" -H "Content-Type: application/json" -d '{\"newEndDate\":\"2026-12-30\"}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/7/extend" -H "Content-Type: application/json" -d '{\"newEndDate\":\"2026-12-24\"}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/6/extend" -H "Content-Type: application/json" -d '{\"newEndDate\":\"2026-12-24\"}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/10/extend" -H "Content-Type: application/json" -d '{\"newEndDate\":\"2026-12-22\"}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/3/extend" -H "Content-Type: application/json" -d '{\"newEndDate\":\"2026-13-01\"}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/3/extend" -H "Content-Type: application/json" -d '{\"newEndDate\":\"2026-12-22\"}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/3/extend" -H "Content-Type: application/json" -d '{\"newEndDate\":\"2026-12-30\"}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/13/extend" -H "Content-Type: application/json" -d '{\"newEndDate\":\"2026-12-25\"}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/999/extend" -H "Content-Type: application/json" -d '{\"newEndDate\":\"2026-12-25\"}'
```

```text
1) Thêm 1–3 ngày: đơn #1 (Canon EOS R6, giá 300.000/ngày, endDate=2026-12-23) gia hạn lên 2026-12-25 (+2 ngày) -> HTTP:200
fee=600000, extensionCount=1, extensionFee=600000, history có 1 bản ghi.

2) Thêm từ 4 ngày: tiếp tục gia hạn đơn #1 từ 2026-12-25 lên 2026-12-30 (+5 ngày) -> HTTP:200
fee=1380000 (3*300.000 + 2*240.000), extensionCount=2, extensionFee=1980000, history có 2 bản ghi.

3) Xem lịch sử đơn #1 (GET /api/rentals/1) -> HTTP:200
Trả về rental #1 cùng 2 bản ghi trong rental_extensions: (2026-12-23 -> 2026-12-25, +2 ngày, 600000) và (2026-12-25 -> 2026-12-30, +5 ngày, 1380000), createdAt="2026-12-21".

4) Gia hạn lần 3 (đơn #9 đã extensionCount=2, và đơn #1 sau 2 lần) -> HTTP:409
{"error":"Maximum extension limit (2) reached"}

5) Trùng đơn khác bắt đầu đúng ngày trả mới: đơn #7 (Sigma 35mm Art, endDate=2026-12-23) gia hạn lên 2026-12-24 (đơn #8 bắt đầu 2026-12-24) -> HTTP:409
{"error":"Device is already rented in the extended period"}

6) Đơn đã huỷ không chặn gia hạn: đơn #6 (Sony FE 85mm, endDate=2026-12-22) gia hạn lên 2026-12-24 (trùng đơn #12 CANCELLED) -> HTTP:200
fee=240000, extensionCount=1, extensionFee=240000.

7) Đơn quá hạn: đơn #10 (endDate=2026-12-19 < TODAY=2026-12-21) -> HTTP:409
{"error":"Overdue rental cannot be extended"}

8) Ngày mới sai (2026-13-01), không sau ngày cũ (2026-12-22), thêm > 7 ngày (2026-12-30) trên đơn #3 -> đều trả HTTP:400
- 2026-13-01: {"error":"newEndDate is not a valid calendar date"}
- 2026-12-22: {"error":"newEndDate must be after the current endDate"}
- 2026-12-30: {"error":"One extension adds at most 7 days"}

9) Đơn #13 (RETURNED) -> HTTP:409 {"error":"Only RESERVED or PICKED_UP rentals can be extended"}
10) Đơn #999 (không tồn tại) -> HTTP:404 {"error":"Rental not found"}
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Trả máy và báo cáo)

Ghi các ca: trả trễ 1–2 ngày, trả trễ từ 3 ngày, phí trễ chạm trần cọc, có phí hư hỏng, phí hư hỏng sai, trả đơn chưa nhận máy, trả sớm (theo quyết định của bạn), báo cáo một khoảng ngày, báo cáo sai tham số.

```shell
# Nạp lại dữ liệu mẫu, khởi động Backend
Get-Content database/init.sql | mysql -u root -p
.\gradlew.bat bootRun

# Các lệnh kiểm chứng API (PowerShell)
curl.exe -s -w "`nHTTP:%{http_code}`n" "http://localhost:8080/api/reports/returns?from=2026-12-01&to=2026-12-21"
curl.exe -s -w "`nHTTP:%{http_code}`n" "http://localhost:8080/api/reports/returns?from=2026-11-01&to=2026-11-30"
curl.exe -s -w "`nHTTP:%{http_code}`n" "http://localhost:8080/api/reports/returns?from=2026-12-01"
curl.exe -s -w "`nHTTP:%{http_code}`n" "http://localhost:8080/api/reports/returns?from=2026-13-01&to=2026-12-21"
curl.exe -s -w "`nHTTP:%{http_code}`n" "http://localhost:8080/api/reports/returns?from=2026-12-22&to=2026-12-21"
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/10/return" -H "Content-Type: application/json" -d '{}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/11/return" -H "Content-Type: application/json" -d '{\"damageFee\":0}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/3/return" -H "Content-Type: application/json" -d '{\"damageFee\":950000}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/7/return"
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/6/return" -H "Content-Type: application/json" -d '{\"damageFee\":-100}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/6/return" -H "Content-Type: application/json" -d '{\"damageFee\":\"abc\"}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/6/return" -H "Content-Type: application/json" -d '{\"damageFee\":12.5}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/1/return" -H "Content-Type: application/json" -d '{}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/999/return" -H "Content-Type: application/json" -d '{}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/10/pickup"
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST "http://localhost:8080/api/rentals/10/extend" -H "Content-Type: application/json" -d '{\"newEndDate\":\"2026-12-25\"}'
curl.exe -s -w "`nHTTP:%{http_code}`n" "http://localhost:8080/api/reports/returns?from=2026-12-01&to=2026-12-21"
```

```text
1) Báo cáo trả máy khoảng 2026-12-01..2026-12-21 (trên init.sql gốc) -> HTTP:200
{"returnedCount":5,"to":"2026-12-21","from":"2026-12-01","lateCount":3,"lateRate":60,"revenue":4280000}
(Khoảng 2026-11-01..2026-11-30 không có đơn -> returnedCount=0, lateCount=0, lateRate=0, revenue=0).

2) Báo cáo sai tham số -> đều trả HTTP:400
- Thiếu to: {"error":"to must be a valid YYYY-MM-DD date"}
- Ngày sai 2026-13-01: {"error":"from is not a valid calendar date"}
- from > to: {"error":"from must not be after to"}

3) Trả trễ 1–2 ngày: đơn #10 (endDate=2026-12-19, trả 2026-12-21 trễ 2 ngày, giá 300.000/ngày, cọc 1.000.000, damageFee=0) -> HTTP:200
lateFee=300000, damageFee=0, refundAmount=700000, extraCharge=0, status="RETURNED", returnedDate="2026-12-21".

4) Trả trễ >= 3 ngày & chạm trần tiền cọc: đơn #11 (endDate=2026-12-16, trễ 5 ngày, giá 350.000/ngày, cọc 1.200.000; phí thô = 2*175.000 + 3*350.000 = 1.400.000 > 1.200.000) -> HTTP:200
lateFee=1200000 (chạm trần cọc), damageFee=0, refundAmount=0, extraCharge=0, status="RETURNED", returnedDate="2026-12-21".

5) Có phí hư hỏng vượt cọc: đơn #3 (cọc 800.000, damageFee=950000, lateFee=0) -> HTTP:200
lateFee=0, damageFee=950000, refundAmount=0, extraCharge=150000, status="RETURNED".

6) Trả sớm (theo quyết định trong docs/SPEC.md Mục 2.3.B): đơn #7 (endDate=2026-12-23 > TODAY=2026-12-21, không truyền damageFee) -> HTTP:200
rentalFee=600000 (giữ nguyên, không hoàn tiền ngày chưa dùng), lateFee=0, damageFee=0, refundAmount=400000, extraCharge=0, status="RETURNED", returnedDate="2026-12-21".

7) Phí hư hỏng sai (-100, "abc", 12.5) trên đơn #6 -> đều trả HTTP:400
{"error":"damageFee must be a non-negative integer"}

8) Trả đơn chưa nhận máy (#1 RESERVED) -> HTTP:409 {"error":"Only PICKED_UP rentals can be returned"}
9) Trả đơn không tồn tại (#999) -> HTTP:404 {"error":"Rental not found"}
10) Sau khi RETURNED (#10), gọi pickup hoặc extend -> đều trả HTTP:409.

11) Báo cáo lại khoảng 2026-12-01..2026-12-21 sau khi trả thêm 4 đơn (#10, #11, #3, #7) -> HTTP:200
{"returnedCount":9,"to":"2026-12-21","from":"2026-12-01","lateCount":5,"lateRate":56,"revenue":11280000}
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `RentalService.java` (dòng 294 trong diff): `if (rental.getExtensionCount() > MAX_EXTENSION_COUNT)` | Dùng `>` thay vì `>=` khi `MAX_EXTENSION_COUNT = 2` khiến đơn đã gia hạn đủ 2 lần vẫn qua được bước kiểm tra. Ví dụ: đơn `#9` (`Dang Quang Vinh`, `endDate = 2026-12-29`) trong `init.sql` đã có `extension_count = 2`; khi gọi gia hạn lên `2026-12-30`, `2 > 2` cho `false` nên hệ thống **cho gia hạn lần thứ 3** (`extension_count` thành `3`) thay vì chặn với HTTP `409`. | Sửa thành `if (rental.getExtensionCount() >= MAX_EXTENSION_COUNT)` để chặn ngay khi số lần gia hạn đã đạt `2`. |
| 2 | `RentalService.java` (dòng 299 trong diff): `.anyMatch(other -> other.getStartDate().isBefore(newEndDate) && other.getEndDate().isAfter(oldEndDate))` | Kiểm tra `other.getStartDate().isBefore(newEndDate)` (`startDate < newEndDate`) bỏ sót trường hợp đơn khác bắt đầu **đúng ngày trả mới** (`startDate == newEndDate`). Ví dụ: đơn `#7` (`Hoang Duc Anh`, thiết bị `#6 Sigma 35mm Art`, `endDate = 2026-12-23`, `PICKED_UP`) gia hạn lên `newEndDate = 2026-12-24`; đơn `#8` (`Bui Thanh Mai`, cùng thiết bị `#6`, `RESERVED`) có `startDate = 2026-12-24`. Vì `2026-12-24.isBefore(2026-12-24)` là `false`, hệ thống cho phép gia hạn thay vì báo trùng lịch `409`, dẫn đến 2 đơn cùng giữ máy vào ngày `2026-12-24`. | Đổi điều kiện đầu thành `!other.getStartDate().isAfter(newEndDate)` (`startDate <= newEndDate`), hoặc tái sử dụng helper `periodsOverlap(oldEndDate.plusDays(1), newEndDate, other.getStartDate(), other.getEndDate())`. |
| 3 | `RentalService.java` (dòng 305–307 trong diff): `int fee = addedDays <= FULL_PRICE_ADDED_DAYS ? dailyRate * addedDays : (int) Math.round(dailyRate * 0.8 * addedDays);` | Khi gia hạn từ `4` ngày trở lên (`addedDays > 3`), đoạn mã áp dụng mức giá `80%` cho **toàn bộ** số ngày thêm thay vì tính `100%` cho 3 ngày đầu và `80%` từ ngày thứ 4 trở đi. Ví dụ: gia hạn đơn `#1` (thiết bị `#1 Canon EOS R6`, `dailyRate = 300.000`, `endDate = 2026-12-23`) thêm `5` ngày lên `2026-12-28`, mã tính `Math.round(300.000 * 0.8 * 5) = 1.200.000` VND, bị thiếu `180.000` VND so với mức đúng là `3 × 300.000 + 2 × 240.000 = 1.380.000` VND. | Tách 2 phần: `int fullDays = Math.min(addedDays, FULL_PRICE_ADDED_DAYS); int discountDays = Math.max(0, addedDays - FULL_PRICE_ADDED_DAYS); int fee = fullDays * dailyRate + (int) Math.round(discountDays * dailyRate * 0.8);` |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
=== git log --oneline ===
5faef92 Hoàn thành mục 4.3: trả máy, quyết toán tiền cọc và báo cáo trả máy
7258cf1 Hoàn thành mục 4.2: gia hạn đơn thuê tính phí và lưu lịch sử MySQL
16450ef Hoàn thành mục 4.1: sửa lọc ngày, thêm lọc loại thiết bị và nhận máy
57b038f docs: add project conventions, spec, and plan
ff54b4d starter-kit nguyên bản chưa chỉnh sửa

=== git diff --stat ff54b4d HEAD ===
 AGENTS.md                                          |  51 +++++
 docs/PLAN.md                                       |  70 ++++++
 docs/SPEC.md                                       | 172 ++++++++++++++
 .../com/lenshub/controller/RentalController.java   |  30 ++-
 .../com/lenshub/controller/ReportController.java   |  25 ++
 .../java/com/lenshub/dto/ExtendRentalRequest.java  |  13 ++
 .../java/com/lenshub/model/RentalExtension.java    |  86 +++++++
 .../repository/RentalExtensionRepository.java      |   9 +
 .../java/com/lenshub/service/RentalService.java    | 204 ++++++++++++++++-
 lenshub-rental/frontend/src/App.jsx                | 251 ++++++++++++++++++++-
 lenshub-rental/frontend/src/api/rentalsApi.js      |  42 +++-
 lenshub-rental/frontend/src/styles.css             |   2 +
 submission.md                                      | 144 +++++++++++-
 13 files changed, 1080 insertions(+), 19 deletions(-)

=== git status ===
On branch main
Your branch is ahead of 'origin/main' by 4 commits.
nothing to commit, working tree clean

=== npm run build (trong lenshub-rental/frontend/) ===
> lenshub-frontend@1.0.0 build
> vite build
vite v5.4.21 building for production...
✓ 32 modules transformed.
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-DiwLb-J5.css    1.08 kB │ gzip:  0.52 kB
dist/assets/index-C0efqc4G.js   152.87 kB │ gzip: 48.85 kB
✓ built in 370ms

Nhận xét phạm vi sửa:
Không có tệp nào bị sửa ngoài phạm vi. Chỉ bổ sung tài liệu quy trình (AGENTS.md, docs/SPEC.md, docs/PLAN.md), cập nhật các controller/service/model/DTO/repository liên quan ở Backend, giao diện ở Frontend và phiếu nộp bài submission.md; giữ nguyên hoàn toàn sample-agent.diff, database/init.sql, .env.example, và không đưa .env, backend/build/, backend/.gradle/ hay frontend/node_modules/ vào Git.
```
