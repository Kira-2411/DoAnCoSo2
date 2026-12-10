# API – Akashi Cinema

Phiên bản 1.0 – 17/10/2026. Đặc tả REST API của backend. Quy tắc nghiệp vụ nằm ở `BUSINESS_RULES.md` (mã `BR-...` được trích dẫn bên dưới), dữ liệu nằm ở `V1__init_schema.sql`.
Khi backend chạy, Swagger UI là nguồn tham chiếu chi tiết nhất cho từng trường dữ liệu.

---

## 0. Quy ước chung

| Mục | Quy ước |
|---|---|
| Tiền tố | Mọi endpoint bắt đầu bằng `/api` |
| Định dạng | JSON, UTF-8. Tên trường dùng `camelCase` |
| Xác thực | Header `Authorization: Bearer <accessToken>` |
| Thời gian | ISO-8601 theo giờ Việt Nam, không kèm múi giờ, ví dụ `2026-10-20T19:30:00` |
| Tiền | Số nguyên, đơn vị VNĐ, ví dụ `72000` |
| Phân trang | Tham số `page` (bắt đầu từ 0) và `size` (mặc định 20). Trả về `{ content, page, size, totalElements, totalPages }` |
| Thành công | Trả thẳng dữ liệu (không bọc thêm lớp). Tạo mới trả `201`, xóa/ẩn thành công trả `204` |
| Phân quyền | Cột “Quyền”: `Public` (không cần token), `Auth` (bất kỳ người đã đăng nhập), hoặc liệt kê vai trò `CUSTOMER`, `STAFF`, `ADMIN` |

### Định dạng lỗi

```json
{
  "status": 409,
  "code": "SEAT_UNAVAILABLE",
  "message": "Một số ghế đã có người giữ hoặc đã bán",
  "timestamp": "2026-10-20T19:30:00",
  "details": { "conflictSeatIds": [12, 13] }
}
```

`code` là mã máy đọc được để frontend xử lý; `details` chỉ có khi cần.

| HTTP | Khi nào | Ví dụ `code` |
|---|---|---|
| 400 | Dữ liệu gửi lên sai định dạng hoặc vi phạm điều kiện | `VALIDATION_ERROR`, `INVALID_OTP`, `OTP_EXPIRED` |
| 401 | Chưa đăng nhập, token sai hoặc hết hạn, sai email/mật khẩu | `UNAUTHORIZED`, `BAD_CREDENTIALS` |
| 403 | Đã đăng nhập nhưng không đủ quyền; tài khoản bị khóa hoặc chưa xác thực email | `FORBIDDEN`, `ACCOUNT_LOCKED`, `EMAIL_NOT_VERIFIED` |
| 404 | Không tìm thấy, hoặc đơn của người khác (BR-ROLE-02) | `NOT_FOUND` |
| 409 | Xung đột nghiệp vụ | `SEAT_UNAVAILABLE`, `HOLD_EXPIRED`, `SHOWTIME_OVERLAP`, `SHOWTIME_CLOSED`, `HAS_PAID_BOOKINGS`, `EMAIL_EXISTS` |
| 429 | Gửi OTP hoặc đăng nhập quá giới hạn (BR-AUTH-07, BR-AUTH-12) | `TOO_MANY_REQUESTS` |

---

## 1. Xác thực (`/api/auth`)

| Phương thức | Endpoint | Quyền | Mô tả |
|---|---|---|---|
| POST | `/auth/register` | Public | Đăng ký CUSTOMER, gửi OTP xác thực email (BR-AUTH-01 đến 04) |
| POST | `/auth/verify-email` | Public | Nhập OTP để xác thực email (BR-AUTH-05 đến 08) |
| POST | `/auth/resend-otp` | Public | Gửi lại OTP, body có `purpose` (BR-AUTH-07) |
| POST | `/auth/login` | Public | Đăng nhập, nhận JWT (BR-AUTH-09 đến 12) |
| POST | `/auth/forgot-password` | Public | Yêu cầu OTP đặt lại mật khẩu (BR-AUTH-14) |
| POST | `/auth/reset-password` | Public | Đặt mật khẩu mới bằng OTP (BR-AUTH-15) |
| GET | `/auth/me` | Auth | Thông tin tài khoản hiện tại, dùng để khôi phục phiên khi tải lại trang |

`POST /auth/login`

```json
// Request
{ "email": "customer@example.com", "password": "Passw0rd!" }

// 200
{
  "accessToken": "eyJ...",
  "tokenType": "Bearer",
  "expiresIn": 3600,
  "user": { "userId": 3, "username": "An", "email": "customer@example.com", "role": "CUSTOMER" }
}

// 401  { "status": 401, "code": "BAD_CREDENTIALS", "message": "Email hoặc mật khẩu không đúng", ... }
```

`POST /auth/register` body: `{ "username", "email", "password", "phone" (tùy chọn) }` → `201`.
`POST /auth/verify-email` body: `{ "email", "code" }`.
`POST /auth/resend-otp` body: `{ "email", "purpose": "REGISTER" | "RESET_PASSWORD" }`.
`POST /auth/reset-password` body: `{ "email", "code", "newPassword" }`.

---

## 2. Người dùng (`/api/users`)

| Phương thức | Endpoint | Quyền | Mô tả |
|---|---|---|---|
| PUT | `/users/me` | Auth | Sửa tên, số điện thoại của mình (BR-USER-01) |
| PUT | `/users/me/password` | Auth | Đổi mật khẩu, cần mật khẩu cũ: `{ "oldPassword", "newPassword" }` |
| GET | `/users/me/bookings` | Auth | Lịch sử đặt vé của mình (mọi vai trò đã đăng nhập), lọc `status`, có phân trang |
| GET | `/users` | ADMIN | Danh sách người dùng, lọc `role`, `keyword`, phân trang |
| GET | `/users/{id}` | ADMIN | Chi tiết người dùng |
| POST | `/users` | ADMIN | Tạo tài khoản STAFF hoặc ADMIN (BR-ROLE-03) |
| PATCH | `/users/{id}/role` | ADMIN | Đổi vai trò (BR-ROLE-04) |
| PATCH | `/users/{id}/status` | ADMIN | Khóa hoặc mở khóa: `{ "isActive": false }` (BR-USER-02, BR-ROLE-04) |

Không có endpoint xóa người dùng (BR-USER-02). Phản hồi không bao giờ chứa mật khẩu (BR-USER-03).

---

## 3. Phim (`/api/movies`)

| Phương thức | Endpoint | Quyền | Mô tả |
|---|---|---|---|
| GET | `/movies` | Public | Danh sách phim đang hiển thị (`isActive = true`), lọc `status`, `keyword`, `sort` (`newest` để xem phim mới nhất lên đầu, mặc định `movieId ASC`), phân trang. ADMIN thêm `includeInactive=true` để xem cả phim đã ẩn (người khác gửi bị bỏ qua) |
| GET | `/movies/{id}` | Public | Chi tiết một phim. Chỉ trả phim `isActive = true`; nếu đã ẩn, khách thường nhận `404 NOT_FOUND`. ADMIN có quyền xem cả phim đã ẩn |
| POST | `/movies` | ADMIN | Thêm phim mới (BR-MOV-01). Phim mới luôn `isActive = true`. Trả `201` kèm `MovieResponse` |
| PUT | `/movies/{id}` | ADMIN | Sửa thông tin phim, gồm `movieStatus` và tùy chọn `isActive` để hiện lại phim đã ẩn hoặc ẩn phim. Không cho ẩn nếu còn suất chiếu chưa kết thúc (`409`). Trả `200` kèm `MovieResponse` |
| DELETE | `/movies/{id}` | ADMIN | **Ẩn** (xóa mềm) phim: đặt `isActive = false`, không xóa dòng trong DB (BR-MOV-03). Không cho ẩn nếu còn suất chiếu chưa kết thúc (`409`). Gọi lại trên phim đã ẩn vẫn trả `204` |

`POST /movies` (ADMIN)
```json
// Request
{
  "title": "Hành Tinh Cát 2",
  "description": "Cuộc chiến bảo vệ hành tinh sa mạc.",
  "duration": 166,
  "genre": "Khoa học viễn tưởng, Hành động",
  "ageLimit": "T16",
  "releaseDate": "2026-03-01",
  "movieStatus": "NOW_SHOWING",
  "posterUrl": "https://res.cloudinary.com/<cloudName>/image/upload/v12345/sand.jpg"
}

// 201 Created
{
  "movieId": 6,
  "title": "Hành Tinh Cát 2",
  "genre": "Khoa học viễn tưởng, Hành động",
  "duration": 166,
  "ageLimit": "T16",
  "releaseDate": "2026-03-01",
  "movieStatus": "NOW_SHOWING",
  "posterUrl": "https://res.cloudinary.com/<cloudName>/image/upload/v12345/sand.jpg",
  "isActive": true
}
```

`PUT /movies/{id}` (ADMIN)
```json
// Request: có thêm trường tùy chọn isActive
{
  "title": "Hành Tinh Cát 2 (Bản Cắt Của Đạo Diễn)",
  "description": "Phiên bản mở rộng đặc biệt.",
  "duration": 180,
  "genre": "Khoa học viễn tưởng",
  "ageLimit": "T16",
  "releaseDate": "2026-03-01",
  "movieStatus": "NOW_SHOWING",
  "posterUrl": "https://res.cloudinary.com/<cloudName>/image/upload/v12345/sand-extended.jpg",
  "isActive": true
}

// 200 OK -> MovieResponse
```

`Lỗi nghiệp vụ & ràng buộc:`
- `409 MOVIE_HAS_UPCOMING_SHOWTIMES`: Khi DELETE hoặc PUT với `isActive = false` mà phim còn suất chiếu `isActive = true` và `endTime > now`. Message: `"Phim còn suất chiếu chưa kết thúc, cần hủy các suất đó trước"`.
- `400 VALIDATION_ERROR`: Dữ liệu không hợp lệ:
  + Thiếu `releaseDate` (bắt buộc): `"Ngày khởi chiếu là bắt buộc"`.
  + `releaseDate` trong tương lai (từ ngày mai) nhưng `movieStatus != COMING_SOON`: `"Phim có ngày khởi chiếu trong tương lai phải có trạng thái SẮP CHIẾU"`.
  + `releaseDate` quá 7 ngày trước nhưng `movieStatus != ENDED`: `"Phim đã quá thời hạn chiếu 7 ngày phải có trạng thái NGỪNG CHIẾU"`.
  + `releaseDate` đã đến (hôm nay hoặc trong 7 ngày) nhưng `movieStatus == COMING_SOON`: `"Phim đã đến ngày khởi chiếu không thể để trạng thái SẮP CHIẾU"`.
  + `posterUrl` không khớp tiền tố `https://res.cloudinary.com/<cloudName>/`: Message: `"Đường dẫn ảnh không hợp lệ"`.
- `404 NOT_FOUND`: Phim không tồn tại (hoặc phim đã ẩn khi gọi bởi người dùng không phải ADMIN).

---

## 4. Suất chiếu và sơ đồ ghế (`/api/showtimes`)

| Phương thức | Endpoint | Quyền | Mô tả |
|---|---|---|---|
| GET | `/showtimes` | Public | Tra cứu suất chiếu, lọc `movieId`, `date`, `roomId`. Chỉ trả suất trong cửa sổ `showtime-booking-window-days` (BR-SHOW-07) |
| GET | `/showtimes/{id}` | Public | Chi tiết một suất chiếu |
| GET | `/showtimes/{id}/seats` | Public | Sơ đồ ghế của suất kèm trạng thái `AVAILABLE`, `HELD`, `SOLD` và giá từng ghế (BR-HOLD-07) |
| GET | `/showtimes/{id}/seat-events` | Public | Luồng SSE (`text/event-stream`) đẩy thay đổi trạng thái ghế (BR-RT-01 đến 04). *Chưa triển khai: frontend tải lại `/seats` khi cần.* |
| POST | `/showtimes` | ADMIN | Tạo suất chiếu: `{ movieId, roomId, startTime, priceMultiplier }`. `endTime` do hệ thống tính (BR-SHOW-01 đến 04) |
| PUT | `/showtimes/{id}` | ADMIN | Sửa suất chiếu (BR-SHOW-05). `409 HAS_PAID_BOOKINGS` nếu đã có đơn thanh toán |
| DELETE | `/showtimes/{id}` | ADMIN | **Hủy** suất: đặt `isActive = false` (BR-SHOW-06). `409 HAS_PAID_BOOKINGS` nếu còn đơn đã thanh toán |

`GET /showtimes/{id}/seats` (rút gọn):

```json
{
  "showId": 15,
  "seats": [
    { "seatId": 1, "label": "A1", "rowNum": 1, "colNum": 1, "seatType": "STANDARD",
      "peopleCount": 1, "price": 60000, "status": "AVAILABLE" },
    { "seatId": 2, "label": "A2", "rowNum": 1, "colNum": 2, "seatType": "STANDARD",
      "peopleCount": 1, "price": 60000, "status": "HELD", "heldByMe": false }
  ]
}
```

Sự kiện SSE: `event: seat-update`, dữ liệu `{ "showId": 15, "seatIds": [1, 2], "status": "HELD" }` (hoặc `AVAILABLE`, `SOLD`). Khi mất kết nối rồi nối lại, client tải lại toàn bộ `/seats` (BR-RT-03).

---

## 5. Giữ ghế (`/api/seat-holds`)

| Phương thức | Endpoint | Quyền | Mô tả |
|---|---|---|---|
| POST | `/seat-holds` | CUSTOMER, STAFF | Giữ ghế, tất cả hoặc không gì cả (BR-HOLD-01 đến 05, 08) |
| POST | `/seat-holds/release` | CUSTOMER, STAFF | Nhả ghế đang giữ (BR-HOLD-06) |

`POST /seat-holds`

```json
// Request. holderToken để trống ở lần giữ đầu, gửi lại token đã nhận khi muốn giữ thêm hoặc đổi ghế
{ "showId": 15, "seatIds": [1, 2, 3], "holderToken": null }

// 201
{
  "holderToken": "q8Zk...64ký-tự",
  "expiresAt": "2026-10-20T19:40:00",
  "seats": [ { "seatId": 1, "label": "A1", "price": 60000 } ]
}

// 409 SEAT_UNAVAILABLE, details.conflictSeatIds = [2]
```

`POST /seat-holds/release` body: `{ "showId": 15, "holderToken": "...", "seatIds": [1] }` (bỏ `seatIds` để nhả hết). Chỉ chủ của `holderToken` nhả được. Thời hạn giữ ghế hiện là **5 phút** (`SeatHoldService.SEAT_HOLD_MINUTES`), tối đa **10 ghế** mỗi lần giữ.

---

## 6. Đơn đặt vé (`/api/bookings`)

| Phương thức | Endpoint | Quyền | Mô tả |
|---|---|---|---|
| POST | `/bookings/preview` | CUSTOMER, STAFF | Xem trước giá (ghế, đồ ăn, khuyến mãi) mà **không** tạo đơn (BR-PRC-04, BR-PROMO-01 đến 03) |
| POST | `/bookings` | CUSTOMER, STAFF | Tạo đơn `PENDING` từ các ghế đang giữ (BR-BOOK-01 đến 06) |
| GET | `/bookings/{id}` | Chủ đơn, STAFF, ADMIN | Chi tiết đơn. Frontend gọi định kỳ (3 đến 5 giây) trên trang thanh toán để biết khi nào đơn thành `PAID` |
| GET | `/bookings/code/{bookingCode}` | STAFF, ADMIN | Tra cứu đơn theo mã đặt vé (BR-CTR-04). *Chưa triển khai.* |
| GET | `/bookings` | STAFF, ADMIN | Danh sách đơn, lọc `status`, `channel`, `showId`, `from`, `to`, phân trang. *Chưa triển khai.* |
| POST | `/bookings/{id}/cancel` | Chủ đơn, STAFF, ADMIN | Hủy đơn `PENDING` (BR-CAN-01). Đơn `PAID` hiện trả `409 BOOKING_ALREADY_PAID`; hủy đơn đã thanh toán (BR-CAN-03) *chưa triển khai* |
| POST | `/bookings/{id}/resend-ticket` | Chủ đơn | Gửi lại email vé cho đơn `PAID` (BR-TIC-02). *Chưa triển khai; email vé được gửi tự động khi đơn thành `PAID`.* |

Lịch sử đặt vé của người dùng đang đăng nhập: `GET /users/me/bookings` (mục 2).

Đơn của người khác trả `404` (BR-ROLE-02). Đơn tạo bởi STAFF tự động có `channel = COUNTER`, `createdBy` là nhân viên đó và `userId` để trống (BR-CTR-02); đơn tạo bởi CUSTOMER có `channel = ONLINE`.

`POST /bookings/preview` và `POST /bookings` dùng chung body:

```json
{
  "showId": 15,
  "holderToken": "q8Zk...",
  "foods": [ { "foodId": 2, "quantity": 2 } ],
  "promoCode": "GIAM10",
  "ageConfirmed": true
}
```

`ageConfirmed` bắt buộc là `true` với phim T16, T18 khi đặt online (BR-MOV-04). Backend tự tính toàn bộ số tiền, không nhận số tiền từ client (BR-PRC-04).

`POST /bookings/preview` → `200`:

```json
{
  "seatsTotal": 180000, "foodsTotal": 90000, "subtotal": 270000,
  "discountAmount": 27000, "totalPrice": 243000,
  "promoValid": true, "promoMessage": null
}
```

`POST /bookings` → `201`:

```json
{
  "bookingId": 101,
  "bookingCode": "AKS7K2M9QX",
  "status": "PENDING",
  "channel": "ONLINE",
  "expiresAt": "2026-10-20T19:40:00",
  "show": { "showId": 15, "movieTitle": "...", "roomName": "Phòng 1", "startTime": "2026-10-20T21:00:00" },
  "seats": [ { "seatId": 1, "label": "A1", "price": 60000 } ],
  "foods": [ { "foodId": 2, "name": "Combo bắp nước", "quantity": 2, "unitPrice": 45000 } ],
  "subtotal": 270000, "discountAmount": 27000, "totalPrice": 243000
}
```

Lỗi thường gặp: `409 HOLD_EXPIRED` (ghế hết hạn hoặc không thuộc người này, BR-BOOK-03), `409 SHOWTIME_CLOSED` (đã đóng bán, BR-BOOK-02), `400 VALIDATION_ERROR` (số ghế vượt `max-seats-per-booking`, mã khuyến mãi không hợp lệ).

---

## 7. Thanh toán (`/api/payments`)

Thanh toán chuyển khoản dùng **SePay** (QR và webhook). Tiền mặt tại quầy do STAFF/ADMIN xác nhận thủ công.

| Phương thức | Endpoint | Quyền | Mô tả |
|---|---|---|---|
| POST | `/payments/bank-transfer` | Chủ đơn, STAFF, ADMIN | Tạo thanh toán chuyển khoản cho đơn `PENDING` và trả mã QR SePay (BR-PAY-05) |
| POST | `/payments/sepay/webhook` | Public (xác thực bằng header `Authorization` chứa khóa `SEPAY_WEBHOOK_API_KEY`) | Nhận thông báo giao dịch từ SePay (BR-PAY-06 đến 11) |
| POST | `/payments/confirm-manual` | STAFF, ADMIN | Xác nhận đã thu tiền thủ công (tiền mặt hoặc đối soát), hoàn tất đơn thành `PAID` (BR-PAY-12, BR-PAY-13) |

Body của `bank-transfer` và `confirm-manual`: `{ "bookingId": 101 }`.

`POST /payments/bank-transfer` → `200`:

```json
{
  "paymentId": 55,
  "bookingId": 101,
  "bookingCode": "AKS7K2M9QX",
  "amount": 243000,
  "bankCode": "MB",
  "accountNumber": "0123456789",
  "accountName": "AKASHI CINEMA",
  "transferContent": "AKS7K2M9QX",
  "qrUrl": "https://qr.sepay.vn/img?acc=...&bank=MB&amount=243000&des=AKS7K2M9QX",
  "paymentStatus": "PENDING",
  "expiresAt": "2026-10-20T19:40:00"
}
```

`POST /payments/confirm-manual` → `200`: `{ "success": true, "bookingStatus": "PAID" }`.

Lỗi thường gặp: `404 NOT_FOUND`, `409 BOOKING_ALREADY_PAID`, `409 BOOKING_NOT_PENDING`, `409 BOOKING_EXPIRED`, `409 SEAT_HOLD_EXPIRED` (xác nhận thủ công khi ghế giữ đã hết hạn), `503 PAYMENT_CONFIG_MISSING` (chưa cấu hình `SEPAY_ACCOUNT_NUMBER`), `401 INVALID_WEBHOOK_AUTH`, `400 INVALID_PAYLOAD`.

- Khách online dùng chuyển khoản. Tiền mặt chỉ qua `confirm-manual` (BR-PAY-13).
- Webhook luôn xử lý idempotent theo `transaction_id` (dạng `SEPAY-<id>`, BR-PAY-08), và luôn trả `200 { "success": true }` khi xử lý xong hoặc bỏ qua giao dịch không liên quan.
- Webhook không dùng JWT. Nó được mở công khai trong `SecurityConfig` nhưng chỉ xử lý khi header `Authorization` khớp khóa cấu hình.
- Frontend gọi định kỳ `GET /bookings/{id}` (3 đến 5 giây) để biết khi nào đơn thành `PAID`.
- *Chưa triển khai:* `GET /payments/needs-review` (đối soát giao dịch sai số tiền hoặc trễ hạn, BR-PAY-11) và `POST /bookings/{id}/confirm-cash`.

---

## 8. Rạp, phòng, loại ghế, ghế

| Phương thức | Endpoint | Quyền | Mô tả |
|---|---|---|---|
| GET | `/theaters` | Public | Thông tin rạp (hiện chỉ có một rạp, BR-INF-01) |
| GET | `/seat-types` | Public | Danh sách loại ghế kèm giá gốc, dùng cho chú giải giá |
| POST | `/seat-types` | ADMIN | Thêm loại ghế |
| PUT | `/seat-types/{id}` | ADMIN | Sửa loại ghế, đổi giá gốc |
| GET | `/rooms` | ADMIN | Danh sách phòng chiếu |
| GET | `/rooms/{id}` | ADMIN | Chi tiết phòng |
| POST | `/rooms` | ADMIN | Thêm phòng (BR-INF-02) |
| PUT | `/rooms/{id}` | ADMIN | Sửa tên phòng |
| PATCH | `/rooms/{id}/status` | ADMIN | Bật hoặc ngừng dùng phòng: `{ "isActive": false }` (BR-INF-07) |
| GET | `/rooms/{id}/seats` | ADMIN | Sơ đồ ghế của phòng (ma trận hàng và cột) |
| POST | `/rooms/{id}/seats/generate` | ADMIN | Tạo hoặc tạo lại sơ đồ ghế hàng loạt (BR-INF-06) |
| PATCH | `/seats/{id}` | ADMIN | Đổi loại ghế hoặc bật tắt ghế (BR-INF-07) |

`POST /rooms/{id}/seats/generate` body:

```json
{ "rows": [
  { "rowNum": 1, "cols": 15, "seatTypeId": 1 },
  { "rowNum": 4, "cols": 15, "seatTypeId": 2 },
  { "rowNum": 7, "cols": 6,  "seatTypeId": 3 }
] }
```

Các thao tác sửa ghế hoặc tạo lại sơ đồ trả `409` nếu ghế đang có đơn hoặc hold của suất chiếu chưa chiếu (BR-INF-07).

---

## 9. Đồ ăn (`/api/foods`)

| Phương thức | Endpoint | Quyền | Mô tả |
|---|---|---|---|
| GET | `/foods` | Public | Danh sách món đang bán, lọc `category`. ADMIN thêm `includeUnavailable=true` |
| POST | `/foods` | ADMIN | Thêm món |
| PUT | `/foods/{id}` | ADMIN | Sửa món, gồm cả giá |
| DELETE | `/foods/{id}` | ADMIN | **Ngừng bán**: đặt `isAvailable = false`, không xóa cứng (BR-FOOD-01) |

---

## 10. Khuyến mãi (`/api/promotions`) – SHOULD

| Phương thức | Endpoint | Quyền | Mô tả |
|---|---|---|---|
| GET | `/promotions` | ADMIN | Danh sách mã khuyến mãi |
| POST | `/promotions` | ADMIN | Thêm mã (BR-PROMO-02) |
| PUT | `/promotions/{id}` | ADMIN | Sửa mã |
| DELETE | `/promotions/{id}` | ADMIN | **Ngừng** mã: đặt `isActive = false` (BR-PROMO-05) |

Khách không gọi trực tiếp nhóm này. Khách kiểm tra mã bằng `POST /bookings/preview`.

---

## 11. Tin tức (`/api/news`) – SHOULD

| Phương thức | Endpoint | Quyền | Mô tả |
|---|---|---|---|
| GET | `/news` | Public | Danh sách tin, phân trang, mới nhất trước |
| GET | `/news/{id}` | Public | Chi tiết tin |
| POST | `/news` | ADMIN | Thêm tin |
| PUT | `/news/{id}` | ADMIN | Sửa tin |
| DELETE | `/news/{id}` | ADMIN | Xóa tin (BR-NEWS-01) |

---

## 12. Tải ảnh (`/api/uploads`)

| Phương thức | Endpoint | Quyền | Mô tả |
|---|---|---|---|
| POST | `/uploads/signature` | ADMIN | Trả tham số đã ký để trình duyệt tải ảnh thẳng lên Cloudinary (poster, ảnh món, ảnh tin). Frontend chỉ gửi lại đường dẫn nhận được vào các trường `posterUrl`, `img`, `imageUrl` |

`POST /uploads/signature` (ADMIN)
- Backend tính chữ ký SHA-1 theo chuẩn Cloudinary (sắp xếp key alphabet: `allowed_formats`, `folder`, `timestamp` nối với `apiSecret`).
- Response 200 OK:
```json
{
  "cloudName": "akashi-cinema",
  "apiKey": "1234567890",
  "uploadUrl": "https://api.cloudinary.com/v1_1/akashi-cinema/image/upload",
  "signature": "0f4ac359676b403249b1208a128c22a8f65d8413",
  "params": {
    "allowed_formats": "jpg,png,webp",
    "folder": "akashi/posters",
    "timestamp": 1700000000
  }
}
```
- Lỗi `503 CLOUDINARY_NOT_CONFIGURED`: Khi server chưa cấu hình đủ biến môi trường Cloudinary. Message: `"Chưa cấu hình lưu trữ ảnh"`.
- Bảo mật: Tuyệt đối không trả về `apiSecret`, không ghi log hay in ra console.

---

## 13. Thống kê (`/api/reports`) – SHOULD

| Phương thức | Endpoint | Quyền | Mô tả |
|---|---|---|---|
| GET | `/reports/summary` | ADMIN | Tổng doanh thu, số vé, số đơn trong kỳ (`from`, `to`) (BR-RPT-01, 02). *Chưa triển khai; tổng cả năm lấy từ `totals` của `/reports/revenue`.* |
| GET | `/reports/revenue` | ADMIN | Doanh thu theo tháng của một năm: `groupBy=month` (mặc định, hiện chỉ hỗ trợ `month`), `year` (mặc định năm hiện tại). *`groupBy=day` chưa triển khai.* |
| GET | `/reports/weekday-distribution` | ADMIN | Số vé đã bán theo thứ trong tuần của ngày chiếu: `from`, `to` (`yyyy-MM-dd`, tùy chọn) |
| GET | `/reports/top-movies` | ADMIN | Phim bán chạy theo số vé: `from`, `to` (theo ngày chiếu), `limit` (1-50, mặc định 10) |

Chỉ tính đơn `PAID`. Doanh thu theo tháng tính theo thời điểm thanh toán `SUCCESS` đầu tiên của đơn (BR-RPT-01).

**GET `/reports/revenue?groupBy=month&year=2026`** → `200`
```json
{
  "year": 2026,
  "groupBy": "month",
  "items": [
    {
      "month": 3,
      "totalRevenue": 385000,
      "ticketRevenue": 200000,
      "popcornRevenue": 110000,
      "drinkRevenue": 30000,
      "comboRevenue": 65000,
      "otherFoodRevenue": 0,
      "discountTotal": 20000,
      "ticketCount": 2,
      "bookingCount": 1
    }
  ],
  "totals": { "month": null, "totalRevenue": 385000, "...": "cùng cấu trúc như một phần tử items" }
}
```
`items` luôn đủ 12 tháng. `totalRevenue = ticketRevenue + popcornRevenue + drinkRevenue + comboRevenue + otherFoodRevenue - discountTotal`. Đồ ăn được phân loại theo `foods.category` (hoặc tên): chứa "combo" → combo, "bắp" → bắp, "nước" → nước, còn lại → món khác.

**GET `/reports/weekday-distribution?from=2026-01-01&to=2026-12-31`** → `200`
```json
{
  "totalTickets": 3,
  "items": [
    { "dayOfWeek": 1, "label": "Thứ 2", "ticketCount": 2, "bookingCount": 1, "percent": 66.7 }
  ]
}
```
`items` luôn đủ 7 phần tử (`dayOfWeek` 1 = Thứ 2 … 7 = Chủ nhật).

**GET `/reports/top-movies?from=2026-01-01&to=2026-12-31&limit=10`** → `200`
```json
[
  { "movieId": 1, "title": "Hành Trình Về Phía Biển", "posterUrl": null, "ticketCount": 2, "bookingCount": 1, "ticketRevenue": 200000 }
]
```
Lỗi: `400 VALIDATION_ERROR` khi tham số sai (`groupBy` khác `month`, `limit` ngoài 1-50, `to` trước `from`, ngày sai định dạng); `401`/`403` khi không phải ADMIN.

---

## 14. Ma trận quyền tóm tắt

| Nhóm endpoint | Public | CUSTOMER | STAFF | ADMIN |
|---|:-:|:-:|:-:|:-:|
| Xem phim, suất chiếu, sơ đồ ghế, đồ ăn, tin tức, loại ghế | ✔ | ✔ | ✔ | ✔ |
| Đăng ký, đăng nhập, quên mật khẩu | ✔ | | | |
| Giữ ghế, xem trước giá, tạo đơn | | ✔ | ✔ | |
| Thanh toán chuyển khoản cho đơn của mình | | ✔ | ✔ | ✔ |
| Xác nhận tiền mặt, tra cứu mọi đơn | | | ✔ | ✔ |
| Hủy đơn `PENDING` | | chủ đơn | ✔ | ✔ |
| Hủy đơn `PAID` | | | ✔ | ✔ |
| Quản lý phim, suất chiếu, phòng, ghế, đồ ăn, khuyến mãi, tin tức | | | | ✔ |
| Quản lý người dùng, thống kê, đối soát thanh toán | | | | ✔ |

Quy tắc chung: kiểm tra quyền ở backend trên mọi endpoint (BR-ROLE-01). Vai trò hợp lệ chỉ gồm `CUSTOMER`, `STAFF`, `ADMIN`.
