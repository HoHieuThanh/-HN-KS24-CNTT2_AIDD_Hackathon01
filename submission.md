# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 02
- **Họ và tên: Hồ Hiểu Thanh**
- **Lớp: CNTT2**
- **Link repository GitHub: https://github.com/HoHieuThanh/-HN-KS24-CNTT2_AIDD_Hackathon01**
- **Hệ điều hành: Windows** (Windows / macOS)
- **Phiên bản Java, Node.js:**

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
(Lệnh hoặc thao tác đã chạy)
```

```text
(Kết quả)
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | | | |
| 2 | | | |
| 3 | | | |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
(Dán kết quả tại đây)
```
