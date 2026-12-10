# CẨM NANG KIẾN THỨC NGHIỆP VỤ & KỸ THUẬT – AKASHI CINEMA

> **Mục đích:** Tài liệu ôn thi vấn đáp và bảo vệ Đồ án Cơ sở 2.  
> **Nguyên tắc:** Toàn bộ nội dung bám sát **100% mã nguồn thực tế** đang chạy trong repo (không đưa tính năng chỉ có trên giấy mà chưa cài đặt, đồng thời chỉ rõ phần chưa làm để trả lời trung thực trước hội đồng).

---

## MỤC LỤC

1. [Tổng quan nghiệp vụ & Phân quyền (RBAC)](#1-tổng-quan-nghiệp-vụ--phân-quyền-rbac)
2. [Kiến trúc hệ thống & Công nghệ thực tế](#2-kiến-trúc-hệ-thống--công-nghệ-thực-tế)
3. [Thiết kế Cơ sở dữ liệu (16 bảng & Ràng buộc)](#3-thiết-kế-cơ-sở-dữ-liệu-16-bảng--ràng-buộc)
4. [5 Luồng nghiệp vụ & kỹ thuật cốt lõi](#4-5-luồng-nghiệp-vụ--kỹ-thuật-cốt-lõi)
   - [4.1. Xác thực, OTP & Quên mật khẩu](#41-xác-thực-otp--quên-mật-khẩu)
   - [4.2. Phim, Suất chiếu & Tính giá](#42-phim-suất-chiếu--tính-giá)
   - [4.3. Giữ ghế & Luồng đặt vé 6 bước](#43-giữ-ghế--luồng-đặt-vé-6-bước)
   - [4.4. Thanh toán SePay & Xác nhận thủ công](#44-thanh-toán-sepay--xác-nhận-thủ-công)
   - [4.5. Thống kê doanh thu cho Admin](#45-thống-kê-doanh-thu-cho-admin)
5. [Các bài toán kỹ thuật khó (Điểm cộng hội đồng)](#5-các-bài-toán-kỹ-thuật-khó-điểm-cộng-hội-đồng)
6. [Minh bạch phạm vi: Phần đã làm vs. Chưa triển khai](#6-minh-bạch-phạm-vi-phần-đã-làm-vs-chưa-triển-khai)
7. [Bộ 25 câu hỏi vấn đáp trọng tâm & Gợi ý trả lời](#7-bộ-25-câu-hỏi-vấn-đáp-trọng-tâm--gợi-ý-trả-lời)

---

## 1. TỔNG QUAN NGHIỆP VỤ & PHÂN QUYỀN (RBAC)

**Akashi Cinema** là hệ thống đặt vé xem phim trực tuyến kiến trúc tách biệt **Backend (REST API)** và **Frontend (SPA)**, dùng chung cơ sở dữ liệu **MySQL 8.0**.

### 1.1. Ma trận phân quyền (RBAC)

| Nhóm người dùng | Vai trò trong DB | Chức năng chính |
|---|---|---|
| **Khách vãng lai** | Chưa đăng nhập | Xem phim, chi tiết phim, lịch chiếu, sơ đồ ghế, đồ ăn, tin tức, khuyến mãi đang hoạt động; đăng ký (OTP), đăng nhập, quên mật khẩu. |
| **Khách hàng** | `CUSTOMER` | Giữ ghế, áp mã khuyến mãi, đặt vé 6 bước online, thanh toán QR SePay, hủy đơn `PENDING` của mình, xem lịch sử vé & hồ sơ cá nhân. |
| **Nhân viên quầy** | `STAFF` | Các quyền xem/đặt vé và đặc biệt là **xác nhận thanh toán thủ công** (`POST /api/payments/confirm-manual`) khi khách trả tiền mặt hoặc cần đối soát tại quầy. |
| **Quản trị viên** | `ADMIN` | Quản lý toàn bộ danh mục (Phim, Suất chiếu, Phòng, Đồ ăn, Khuyến mãi, Tin tức, Người dùng/phân quyền/khóa tài khoản), tải ảnh lên Cloudinary, xác nhận thanh toán thủ công và xem **Thống kê doanh thu**. |

### 1.2. Nguyên tắc bảo vệ phân quyền

- **Bảo vệ 2 lớp ở Backend (`BR-ROLE-01`):**
  1. Tầng HTTP Filter: `SecurityConfig` cấu hình `SecurityFilterChain` (stateless JWT) chặn đường dẫn theo phương thức HTTP và vai trò.
  2. Tầng Method: `@EnableMethodSecurity` + `@PreAuthorize("hasRole('ADMIN')")` hoặc `hasAnyRole('ADMIN', 'STAFF')` ngay trên Controller.
  3. Giao diện (`ProtectedRoute.jsx` và ẩn nút) chỉ để cải thiện trải nghiệm, **không bao giờ coi là lớp bảo mật**.
- **Chống nâng quyền trái phép (`BR-ROLE-03`):** API đăng ký công khai luôn ép vai trò là `CUSTOMER`, không nhận `role` từ client.
- **Bảo vệ tài khoản Admin (`BR-ROLE-04`):** Admin không được tự khóa hoặc tự hạ quyền mình, và không được khóa/hạ quyền Admin cuối cùng đang hoạt động.
- **Chống IDOR (`BR-ROLE-02`):** Khi truy cập đơn hàng (`GET /api/bookings/{id}`) hoặc tạo thanh toán (`POST /api/payments/bank-transfer`) của người khác, Backend trả về **`404 NOT_FOUND`** thay vì `403 FORBIDDEN` để không làm lộ sự tồn tại của mã đơn hàng khác.

---

## 2. KIẾN TRÚC HỆ THỐNG & CÔNG NGHỆ THỰC TẾ

### 2.1. Tech Stack

| Tầng | Công nghệ thực tế | Vai trò & Lý do chọn |
|---|---|---|
| **Backend** | Java (`pom.xml` target 17, dev/CI chạy **JDK 21**), **Spring Boot 3.2.5** (Web, Data JPA, Security, Validation, Mail), Lombok | Hệ sinh thái mạnh về giao dịch (`@Transactional`), bảo mật (Spring Security) và kiểm tra dữ liệu (`@Valid`). |
| **Xác thực** | **JWT** (`jjwt 0.12.5`, stateless, hết hạn 60 phút), **BCrypt** | Không lưu session trên RAM server, dễ mở rộng; mật khẩu và mã OTP đều được băm một chiều. |
| **Cơ sở dữ liệu** | **MySQL 8.0** (Docker Compose dev cổng `3307`), **Flyway** (`V1`, `V2`), Hibernate `ddl-auto: validate` | Flyway quản lý phiên bản schema đồng bộ giữa các thành viên; `ddl-auto: validate` bắt buộc Entity khớp tuyệt đối với bảng thật, cấm Hibernate tự sửa DB. |
| **Frontend** | **React 18**, **Vite**, **Tailwind CSS 4**, **React Router 7**, **Axios**, **Recharts**, **Lucide React** | Tải nhanh (SPA), chia sẻ trạng thái qua Context API (`AuthContext`, `BookingContext`, `ThemeContext`), vẽ biểu đồ cột thống kê bằng Recharts. |
| **Thanh toán** | **SePay** (VietQR `qr.sepay.vn` + Webhook tự động) & Xác nhận thủ công | Quét QR tự điền số tiền và nội dung chuyển khoản (`booking_code`); biến động số dư bắn Webhook kích hoạt vé tự động. |
| **Lưu trữ ảnh** | **Cloudinary** (Signed Direct Upload) | Trình duyệt tải ảnh thẳng lên Cloudinary bằng chữ ký SHA-1 do Backend cấp, không tốn băng thông/ổ đĩa server và không lộ `API_SECRET`. |
| **Email** | **Spring Mail (Gmail SMTP)** + **Google Apps Script HTTPS Webhook** | Chạy local dùng SMTP; khi triển khai lên cloud bị chặn cổng SMTP (25/587), `EmailService` tự ưu tiên gửi qua HTTPS webhook (`MAIL_SCRIPT_URL`) nếu được cấu hình. |
| **Triển khai & CI** | `backend/Dockerfile` (multi-stage build), Cloudflare Pages (`_redirects`), GitHub Actions (`ci.yml`) | CI tự động build Frontend và chạy toàn bộ **169 test Backend** (`mvn test`) trên MySQL 8.0 thật mỗi khi push/PR. |

### 2.2. Kiến trúc phân tầng Backend (Layered Architecture)

Backend tổ chức theo **tầng kỹ thuật** (không chia package theo tính năng):
- `controller/` (**Controller mỏng**): Chỉ nhận request, kiểm tra `@Valid`, gọi Service và trả về DTO.
- `service/`: Chứa **100% logic nghiệp vụ** và quản lý transaction (`@Transactional`). Quy tắc: *Service gọi Service của tính năng khác, không gọi thẳng Repository của tính năng khác*.
- `repository/`: Spring Data JPA cho CRUD/truy vấn Entity, và `ReportRepository` dùng `JdbcTemplate` (SQL gốc) cho truy vấn gom nhóm thống kê chỉ đọc.
- `entity/`: Ánh xạ 16 bảng MySQL, cột ENUM dùng `@Enumerated(EnumType.STRING)`.
- `dto/request` & `dto/response`: Tách biệt hợp đồng API khỏi Entity, tuyệt đối không trả Entity ra ngoài (không bao giờ lộ `password_hash`).
- `exception/`: `AppException` + `GlobalExceptionHandler` chuẩn hóa mọi lỗi về cấu trúc thống nhất `{ status, code, message, timestamp, details }`.
- `security/` & `config/`: `JwtTokenProvider`, `JwtAuthenticationFilter`, `SecurityConfig`, `TimeConfig` (múi giờ `Asia/Ho_Chi_Minh`), `AsyncConfig` (`@EnableAsync`, `@EnableScheduling`).
- `scheduler/`: `MovieStatusScheduler` cập nhật trạng thái phim tự động lúc khởi động và `00:00` mỗi ngày.

---

## 3. THIẾT KẾ CƠ SỞ DỮ LIỆU (16 BẢNG & RÀNG BUỘC)

Schema được khởi tạo bởi `V1__init_schema.sql` và nạp dữ liệu mẫu bởi `V2__seed_dev_data.sql` (cùng bảng `flyway_schema_history` của Flyway).

### 3.1. 7 nhóm bảng nghiệp vụ

| Nhóm | Các bảng | Vai trò |
|---|---|---|
| 1. Rạp & Ghế (4) | `theaters`, `rooms`, `seat_types`, `seats` | Cấu trúc rạp, phòng chiếu, loại ghế (`STANDARD`, `VIP`, `COUPLE` kèm `base_price` và `people_count`) và sơ đồ ghế theo hàng/cột. |
| 2. Người dùng & OTP (2) | `users`, `email_otps` | Tài khoản (email duy nhất, `password_hash`, `role`, `is_active`, `email_verified`) và mã OTP xác thực/đặt lại mật khẩu (`code_hash`, `attempts`, `used`, `expires_at`). |
| 3. Phim & Suất chiếu (2) | `movies`, `showtimes` | Thông tin phim (`NOW_SHOWING`, `COMING_SOON`, `ENDED`, `age_limit`) và lịch chiếu (`start_time`, `end_time`, `price_multiplier`). |
| 4. Đồ ăn & Khuyến mãi (2) | `foods`, `promotions` | Bắp/nước/combo (`price`, `category`, `is_available`) và mã giảm giá (`PERCENT`/`FIXED`, `min_order_value`, `expiry_date`). |
| 5. Giữ ghế & Đặt vé (4) | `seat_holds`, `bookings`, `booking_seats`, `booking_foods` | Ghế giữ tạm 5 phút, đơn đặt vé (`booking_code`, `total_price`, `discount_amount`, `booking_status`), ghế đã chốt bán và đồ ăn trong đơn. |
| 6. Thanh toán (1) | `payments` | Lịch sử giao dịch (`BANK_TRANSFER`/`CASH`, `amount`, `transaction_id`, `payment_status`, `paid_at`, `raw_payload`). |
| 7. Nội dung (1) | `news` | Tin tức và bài viết khuyến mãi. |

### 3.2. Các nguyên tắc thiết kế CSDL nổi bật (Cần nhấn mạnh khi bảo vệ)

1. **Khóa duy nhất chống bán trùng ghế ở mức CSDL:**
   - `seat_holds` có `CONSTRAINT uk_seat_holds_show_seat UNIQUE (show_id, seat_id)`.
   - `booking_seats` lặp lại cột `show_id` để tạo `CONSTRAINT uk_booking_seats_show_seat UNIQUE (show_id, seat_id)`.
   - Dù 100 request cùng bấm đặt 1 ghế trong cùng 1 mili-giây, MySQL bảo đảm **chỉ duy nhất 1 giao dịch thành công**.
2. **Khóa duy nhất chống xử lý trùng Webhook thanh toán:**
   - `payments` có `CONSTRAINT uk_payments_transaction UNIQUE (transaction_id)` đảm bảo tính **Idempotent** khi SePay gửi lặp lại cùng một giao dịch.
3. **Chốt giá cứng (Price Snapshot):**
   - `seat_holds.price`, `booking_seats.price`, `booking_foods.unit_price` lưu lại giá tại thời điểm khách đặt. Sau này Admin có tăng giá vé hay đổi giá bắp nước thì lịch sử đơn hàng và báo cáo doanh thu quá khứ **không bị sai lệch**.
4. **Xóa mềm (Soft Delete):**
   - Không xóa cứng dữ liệu lịch sử (`users`, `movies`, `showtimes`, `foods`...). Dùng cờ `is_active = 0` hoặc `is_available = 0` để giữ toàn vẹn khóa ngoại và số liệu thống kê.
5. **Tiền tệ & Thời gian chuẩn:**
   - Tiền lưu số nguyên **VNĐ (`BIGINT` / Java `Long`)**, tính trung gian dùng `BigDecimal` — **tuyệt đối không dùng `double`/`float`** để tránh sai số dấu phẩy động.
   - Thời gian dùng `DATETIME` / `LocalDateTime`, múi giờ `Asia/Ho_Chi_Minh` lấy từ JVM (không tin giờ client).

---

## 4. 5 LUỒNG NGHIỆP VỤ & KỸ THUẬT CỐT LÕI

### 4.1. Xác thực, OTP & Quên mật khẩu

- **Đăng ký (`RegistrationService` + `OtpService`):**
  - Kiểm tra mật khẩu theo `PasswordPolicy`, băm bằng BCrypt.
  - Sinh mã OTP 6 số bằng `SecureRandom`, **băm BCrypt** lưu vào `email_otps.code_hash` (không lưu mã thô, không in ra log).
  - Chống spam gửi OTP: giới hạn tối đa **5 mã/giờ** (`max-per-hour: 5`), giãn cách tối thiểu **30 giây** giữa 2 lần gửi (`resend-seconds: 30`), gửi mã mới thì vô hiệu hóa các mã cũ chưa dùng.
  - Hạn sử dụng OTP: **5 phút** (`expiry-minutes: 5`), tối đa **5 lần nhập sai** (`max-attempts: 5`).
- **Đăng nhập (`AuthService`):**
  - Luôn so khớp mật khẩu trước (nếu email không tồn tại vẫn chạy `passwordEncoder.matches(raw, DUMMY_BCRYPT_HASH)` để chống Timing Attack).
  - Sai email hoặc sai mật khẩu đều trả cùng mã `401 BAD_CREDENTIALS` (chống User Enumeration).
  - Chỉ khi mật khẩu đúng mới kiểm tra `is_active` (`403 ACCOUNT_LOCKED`) và `email_verified` (`403 EMAIL_NOT_VERIFIED`).
  - Thành công: trả JWT access token (hết hạn 60 phút) chứa `userId` và `role`. Frontend lưu token ở `localStorage` và gắn qua interceptor của `axiosClient.js`.

### 4.2. Phim, Suất chiếu & Tính giá

- **Tự động cập nhật trạng thái phim (`MovieStatusScheduler`):**
  - Chạy khi ứng dụng khởi động (`ApplicationReadyEvent`) và định kỳ **00:00 mỗi ngày** (`@Scheduled(cron = "0 0 0 * * *", zone = "Asia/Ho_Chi_Minh")`) để chuyển trạng thái giữa `COMING_SOON` / `NOW_SHOWING` / `ENDED`.
- **Suất chiếu (`ShowtimeService`):**
  - Khi tạo/sửa suất chiếu, Backend tự tính `end_time = start_time + movie.duration + 15 phút` (`CLEANING_MINUTES = 15`, thời gian dọn phòng) và kiểm tra chống trùng lịch trong cùng phòng.
  - Không cho sửa hoặc hủy (`DELETE` đặt `is_active = false`) suất chiếu nếu đã có đơn `PAID` (`409 HAS_PAID_BOOKINGS`).
  - Tính ghế trống thực tế: `availableSeats = max(0, totalSeats - bookedSeats - activeHeldSeats)`.
- **Tính giá 100% ở Backend (`PricingService`, `BR-PRC-04`):**
  - Giá 1 ghế: `BigDecimal(base_price) * price_multiplier`, làm tròn `HALF_UP` đến đồng (`Long`).
  - Giảm giá khuyến mãi (`BR-PROMO-02`):
    - `PERCENT`: `(subtotal * discount_value) / 100` (chia nguyên, làm tròn xuống).
    - `FIXED`: `min(discount_value, subtotal)`.
  - Tổng thanh toán: `total_price = max(0, subtotal - discount_amount)`. Client không bao giờ gửi số tiền lên server.

### 4.3. Giữ ghế & Luồng đặt vé 6 bước

Luồng đặt vé trên Frontend gồm 6 bước được quản lý tập trung qua `BookingContext`:
1. **Chọn phim** (`/booking`) → 2. **Chọn suất chiếu** (`/booking/showtime`) → 3. **Chọn đồ ăn** (`/booking/food`) → 4. **Chọn ghế** (`/booking/seat`) → 5. **Xác nhận & Mã giảm giá** (`/booking/accept`) → 6. **Thanh toán QR** (`/booking/pay`).
- *Tiện ích UX:* Khi bấm một suất chiếu trên trang **Lịch chiếu** (`/showtimes`), hệ thống tự tải thông tin phim, điền sẵn phim + ngày + suất vào `BookingContext` và nhảy thẳng sang **Bước 2** để người dùng xác nhận (nếu chưa đăng nhập, `ProtectedRoute` chuyển sang `/login`).

```mermaid
sequenceDiagram
    autonumber
    actor A as "Khách A"
    actor B as "Khách B"
    participant API as "Backend (SeatHoldService)"
    participant DB as "MySQL (seat_holds & booking_seats)"

    A->>API: POST /api/seat-holds (showId, seatIds=[A1, A2])
    API->>DB: Xóa hold hết hạn của [A1, A2] + flush()
    API->>DB: Kiểm tra sold (booking_seats) và hold còn hạn
    API->>DB: INSERT seat_holds (holderToken, expiresAt = now + 5 phút)
    DB-->>API: Commit thành công
    API-->>A: 201 Created (holderToken, expiresAt, seats)

    Note over B: Khách B bấm cùng ghế A1 trong lúc A đang giữ hoặc đồng thời
    B->>API: POST /api/seat-holds (showId, seatIds=[A1])
    API->>DB: Kiểm tra thấy hold còn hạn hoặc vi phạm UNIQUE uk_seat_holds_show_seat
    DB-->>API: Conflict / DataIntegrityViolationException
    API-->>B: 409 SEAT_UNAVAILABLE (conflictSeatIds=[A1])
```

- **Quy tắc giữ ghế (`SeatHoldService`):**
  - Tối đa **10 ghế/đơn** (`MAX_SEATS_PER_BOOKING = 10`), thời hạn giữ **5 phút** (`SEAT_HOLD_MINUTES = 5`).
  - **All-or-Nothing (`BR-HOLD-03`):** Chọn 3 ghế mà 1 ghế bị trùng → từ chối toàn bộ và trả `409 SEAT_UNAVAILABLE` kèm danh sách `conflictSeatIds`.
  - **Tự dọn hold hết hạn đúng lúc (`BR-HOLD-05`):** Trước khi kiểm tra và chèn, `deleteExpiredHoldsForSeats(...)` + `flush()` xóa ngay hold quá hạn của các ghế đó, nên ghế hết hạn luôn đặt lại được ngay lập tức mà không phụ thuộc tác vụ nền.
- **Tạo đơn (`BookingService`):**
  - `POST /api/bookings/preview` tính trước giá (ghế + đồ ăn + mã giảm giá) mà không tạo đơn.
  - `POST /api/bookings` kiểm tra toàn bộ ghế thuộc `holderToken` còn hạn, tạo đơn `PENDING` với mã `booking_code` (tiền tố `AKS...`), gán `booking_id` vào các dòng `seat_holds` và chốt `booking.expires_at` bằng hạn giữ ghế sớm nhất (**không gia hạn thêm thời gian**).
- **Chống "ôm ghế" khi thoát giữa chừng (`BookingAbortWatcher.jsx`):**
  - Theo dõi sự thay đổi route trên Frontend; nếu người dùng rời khỏi luồng đặt vé (`/booking/food`, `/seat`, `/accept`, `/pay`) khi chưa thanh toán xong, component tự gọi `cancelBooking` (nếu đã tạo đơn `PENDING`) hoặc `releaseSeatHolds` (nếu mới giữ ghế) để trả ghế ngay lập tức.

### 4.4. Thanh toán SePay & Xác nhận thủ công

```mermaid
sequenceDiagram
    autonumber
    actor U as "Khách hàng (Frontend)"
    participant API as "Backend (PaymentService)"
    participant DB as "MySQL"
    participant SP as "SePay"
    participant Mail as "EmailService (Async)"

    U->>API: POST /api/payments/bank-transfer (bookingId)
    API->>DB: Tạo Payment PENDING
    API-->>U: 200 OK (qrUrl qr.sepay.vn, transferContent=bookingCode, expiresAt)

    U->>U: Mở app ngân hàng quét QR & chuyển khoản
    loop Polling mỗi 3-5 giây
        U->>API: GET /api/bookings/{id}
    end

    SP->>API: POST /api/payments/sepay/webhook (Authorization: Apikey ...)
    API->>API: Xác thực SEPAY_WEBHOOK_API_KEY, lọc transferType=in
    API->>DB: Kiểm tra tồn tại transactionId (SEPAY-id) -> Idempotent
    API->>DB: Bóc bookingCode & SELECT ... FOR UPDATE trên bookings
    alt Đúng số tiền, đơn PENDING, còn hạn, còn seat_holds
        API->>DB: Update booking=PAID, ghi booking_seats, xóa seat_holds, lưu Payment SUCCESS + raw_payload
        DB-->>API: Commit thành công
        API-->>Mail: TransactionSynchronization.afterCommit() -> gửi mail vé Async
    else Sai số tiền hoặc quá hạn hoặc mất hold
        API->>DB: Lưu Payment FAILED + raw_payload (không đổi trạng thái đơn)
    end
    API-->>SP: 200 OK (success: true)

    U->>API: GET /api/bookings/{id} -> status = PAID
    U->>U: Chuyển sang trang Vé của tôi
```

- **Xác nhận thủ công (`POST /api/payments/confirm-manual`):** Chỉ `STAFF` hoặc `ADMIN` gọi được, dùng cho bán vé tiền mặt tại quầy hoặc đối soát khi webhook chậm; kiểm tra đơn `PENDING`, còn hạn, còn `seat_holds`, rồi chuyển sang `PAID` và gửi email vé (nếu có email khách).

### 4.5. Thống kê doanh thu cho Admin

- **3 Endpoint (`ReportController`, chỉ `ADMIN`):**
  1. `GET /api/reports/revenue?groupBy=month&year=`: Trả đủ 12 tháng + đối tượng `totals` cả năm. Tách rõ `ticketRevenue`, `popcornRevenue`, `drinkRevenue`, `comboRevenue`, `otherFoodRevenue`, `discountTotal`, `totalRevenue`, `ticketCount`, `bookingCount`.
  2. `GET /api/reports/weekday-distribution?from=&to=`: Phân bố số vé và tỷ lệ `%` từ Thứ 2 đến Chủ nhật theo `WEEKDAY(showtimes.start_time)`.
  3. `GET /api/reports/top-movies?from=&to=&limit=`: Xếp hạng phim hot theo số vé bán ra giảm dần (vì hệ thống chưa có chức năng yêu thích/đánh giá).
- **Quy tắc nghiệp vụ thống kê (`BR-RPT-01`, `02`, `03`):**
  - Chỉ tính đơn `PAID` (bỏ qua `PENDING`, `EXPIRED`, `CANCELLED`).
  - Doanh thu tháng tính theo thời điểm thanh toán `SUCCESS` đầu tiên (`MIN(paid_at)` của `payments`), tránh nhân đôi nếu có dữ liệu thanh toán lặp.
  - Tách 3 truy vấn riêng (tổng đơn, tổng ghế, tổng đồ ăn) trong `ReportRepository` thay vì `JOIN` cả `booking_seats` lẫn `booking_foods` cùng lúc → **tránh lỗi tích Đề-các (Cartesian Product)** làm nhân bản số tiền.
  - Frontend (`AdminReports.jsx`) hiển thị bằng biểu đồ cột xếp chồng (stacked bar chart) và biểu đồ cột thứ trong tuần bằng **Recharts**.

---

## 5. CÁC BÀI TOÁN KỸ THUẬT KHÓ (ĐIỂM CỘNG HỘI ĐỒNG)

1. **Race Condition khi 2 người cùng giữ 1 ghế:**
   - Giải quyết 2 tầng: kiểm tra logic trong `@Transactional` + ràng buộc cứng `UNIQUE (show_id, seat_id)` ở MySQL. Gọi `seatHoldRepository.flush()` bên trong `try-catch (DataIntegrityViolationException)` để bắt ngay lỗi trùng khóa và trả `409 SEAT_UNAVAILABLE` thay vì để nổ `500 Internal Server Error`.
2. **Race Condition & Idempotency ở Webhook SePay:**
   - Nếu SePay gửi cùng 1 webhook 2 lần song song: kiểm tra `existsByTransactionId` kết hợp ràng buộc `UNIQUE(transaction_id)` ở DB.
   - Khóa bi quan dòng đơn hàng bằng `findByBookingCodeForUpdate` (`SELECT ... FOR UPDATE`) để webhook và nhân viên bấm xác nhận thủ công (hoặc khách bấm hủy) không thể ghi đè trạng thái của nhau.
3. **Bẫy `@Transactional` rollback khi đếm số lần nhập sai OTP (`OtpService`):**
   - Mặc định Spring rollback transaction khi ném `RuntimeException` (`AppException`). Nếu nhập sai OTP mà tăng `attempts` rồi ném `AppException`, giá trị `attempts` sẽ bị rollback về 0 → kẻ tấn công thử vô hạn lần!
   - **Giải pháp:** Khai báo `@Transactional(noRollbackFor = AppException.class)` ở `verifyOtp` (và chuỗi gọi nó) + dùng khóa bi quan khi đọc bản ghi OTP, đảm bảo `attempts` và cờ `used` luôn được lưu xuống DB dù ném lỗi `400 INVALID_OTP`.
4. **Chống Timing Attack & User Enumeration (`AuthService`):**
   - Khi email không tồn tại, vẫn chạy `passwordEncoder.matches(rawPassword, DUMMY_BCRYPT_HASH)` để thời gian phản hồi tương đương email có thật (~100ms), kết hợp thông báo lỗi chung `"Email hoặc mật khẩu không đúng"`.
5. **Gửi Email không làm hỏng giao dịch thanh toán (`afterCommit` + `@Async`):**
   - `PaymentService` đăng ký `TransactionSynchronization.afterCommit()` để **chỉ gọi `emailService.sendBookingTicketEmail(...)` sau khi DB đã commit thành công**, và hàm gửi mail chạy bất đồng bộ (`@Async`). Nếu SMTP chậm hoặc lỗi, đơn vé của khách vẫn thành công bình thường.
6. **Upload ảnh trực tiếp lên Cloudinary an toàn (`CloudinaryService`):**
   - Backend chỉ sinh chữ ký SHA-1 từ các tham số (`allowed_formats=jpg,png,webp`, `folder`, `timestamp`) + `apiSecret` rồi trả `signature`, `apiKey`, `uploadUrl` cho Admin. `apiSecret` không bao giờ rời khỏi server.
7. **Giải pháp gửi Email trên môi trường Cloud bị chặn cổng SMTP (`EmailService`):**
   - Nhiều nền tảng cloud chặn outbound port 25/587. `EmailService` hỗ trợ 2 kênh: nếu có `MAIL_SCRIPT_URL` thì gửi POST JSON (kèm `MAIL_SCRIPT_SECRET`) qua HTTPS tới Google Apps Script; nếu không có thì dùng Gmail SMTP như bình thường.

---

## 6. MINH BẠCH PHẠM VI: PHẦN ĐÃ LÀM VS. CHƯA TRIỂN KHAI

Khi hội đồng hỏi về một tính năng có trong tài liệu thiết kế nhưng chưa làm, hãy **trả lời thẳng thắn và giải thích giải pháp thay thế đang chạy**:

| Tính năng | Trạng thái thực tế | Giải thích khi hội đồng hỏi |
|---|---|---|
| **Cập nhật ghế realtime (SSE)** | Chưa triển khai endpoint `/seat-events` | Hiện Frontend tải lại sơ đồ ghế từ `GET /api/showtimes/{id}/seats`, và mọi quyết định giữ/bán ghế đều được đảm bảo an toàn tuyệt đối bằng khóa `UNIQUE` trong MySQL. SSE là bước mở rộng để giảm độ trễ hiển thị UI. |
| **Tác vụ nền dọn hold / đơn quá hạn / OTP** | Mới có `MovieStatusScheduler` (00:00 mỗi ngày) | Nghiệp vụ vẫn **100% đúng** (`BR-JOB-01`): `SeatHoldService` tự xóa hold quá hạn của ghế trước khi giữ, và `PaymentService`/`BookingService` luôn so sánh `expires_at` với giờ server. Cron job chỉ cần bổ sung sau để dọn rác DB định kỳ. |
| **Hủy đơn đã thanh toán (`PAID`) & Hoàn tiền** | Chưa triển khai (`cancel` đơn `PAID` trả `409`) | Phiên bản 1.0 tập trung luồng đặt/thanh toán; hoàn tiền thực hiện thủ công ngoài hệ thống. |
| **Danh sách giao dịch cần đối soát (`needs-review`)** | Chưa có UI/endpoint riêng | Mọi giao dịch sai tiền hoặc trễ hạn đã được lưu đầy đủ vào bảng `payments` với trạng thái `FAILED` và nguyên văn `raw_payload` để Admin đối soát trực tiếp. |
| **Thống kê theo ngày (`groupBy=day`) & `/reports/summary`** | Hiện hỗ trợ `groupBy=month` (12 tháng + `totals`) | Tổng quan năm đã có sẵn trong trường `totals` của `/reports/revenue`; có thể mở rộng `groupBy=day` dễ dàng trên cùng cấu trúc `ReportRepository`. |

---

## 7. BỘ 25 CÂU HỎI VẤN ĐÁP TRỌNG TÂM & GỢI Ý TRẢ LỜI

### Nhóm 1: Nghiệp vụ & Cơ sở dữ liệu

**Câu 1: Tại sao bảng `booking_seats` lại phải lưu lặp lại cột `show_id` trong khi đã có `booking_id` nối tới `bookings.show_id`?**
> Vì MySQL không hỗ trợ tạo ràng buộc `UNIQUE` xuyên qua 2 bảng. Lưu thêm `show_id` vào `booking_seats` cho phép đặt `UNIQUE (show_id, seat_id)` ở mức CSDL — đây là chốt chặn cuối cùng bảo đảm 1 ghế trong 1 suất chiếu không bao giờ bị bán cho 2 người.

**Câu 2: Tại sao giá ghế và giá đồ ăn không lấy trực tiếp từ bảng `seat_types` và `foods` khi xem lại đơn hàng?**
> Vì giá gốc có thể thay đổi theo thời gian (ví dụ lễ Tết tăng giá bắp hoặc vé). Việc lưu bản chụp giá (`booking_seats.price`, `booking_foods.unit_price`) giúp lịch sử đơn hàng và báo cáo doanh thu các tháng trước luôn chính xác.

**Câu 3: Tại sao không xóa cứng (DELETE) phim, suất chiếu hay tài khoản người dùng?**
> Vì chúng có khóa ngoại gắn với đơn đặt vé lịch sử (`ON DELETE RESTRICT`). Xóa cứng sẽ gây lỗi toàn vẹn tham chiếu hoặc làm mất dữ liệu thống kê doanh thu. Hệ thống dùng xóa mềm (`is_active = 0`) để ẩn khỏi giao diện nhưng vẫn giữ lịch sử.

**Câu 4: Tại sao dùng `BIGINT`/`Long` cho tiền tệ mà không dùng `DOUBLE`?**
> `DOUBLE` dùng biểu diễn nhị phân nên hay sinh sai số làm tròn (ví dụ `0.1 + 0.2 = 0.30000000000000004`). Tiền VNĐ là số nguyên nên lưu `Long` (`BIGINT`), khi nhân hệ số `price_multiplier` (`DECIMAL(3,2)`) thì dùng `BigDecimal` và làm tròn `RoundingMode.HALF_UP`.

**Câu 5: Khi Admin sửa giá hoặc hủy một suất chiếu đã có người mua vé thì hệ thống xử lý thế nào?**
> `ShowtimeService` đếm số đơn `PAID` của suất chiếu đó (`countPaidBookingsByShowId`). Nếu lớn hơn 0, hệ thống chặn và trả lỗi `409 HAS_PAID_BOOKINGS` để không làm ảnh hưởng khách đã mua vé.

**Câu 6: Cách tính giờ kết thúc suất chiếu (`end_time`) và chống trùng phòng chiếu như thế nào?**
> Admin chỉ cần nhập giờ bắt đầu (`start_time`). Backend tự cộng thời lượng phim (`movie.duration`) cộng thêm **15 phút dọn phòng** (`CLEANING_MINUTES = 15`) để ra `end_time`, sau đó kiểm tra xem có suất chiếu active nào khác trong cùng `room_id` bị giao thoa khoảng thời gian `[start_time, end_time]` hay không.

### Nhóm 2: Bảo mật & Xác thực

**Câu 7: Hệ thống chống dò tìm tài khoản (User Enumeration & Timing Attack) khi đăng nhập như thế nào?**
> Khi không tìm thấy email, `AuthService` vẫn gọi `passwordEncoder.matches(rawPassword, DUMMY_BCRYPT_HASH)` để tiêu tốn thời gian tính toán BCrypt tương đương trường hợp email tồn tại, và luôn trả chung một thông báo `401 BAD_CREDENTIALS: "Email hoặc mật khẩu không đúng"`.

**Câu 8: Nếu kẻ tấn công thử đoán mã OTP 6 số liên tục thì hệ thống chặn bằng cách nào?**
> Kết hợp 3 lớp: (1) giới hạn gửi tối đa 5 mã/giờ, cách nhau tối thiểu 30 giây; (2) mỗi mã chỉ có hạn 5 phút và chỉ cho nhập sai tối đa 5 lần; (3) hàm `verifyOtp` dùng `@Transactional(noRollbackFor = AppException.class)` và khóa bi quan nên mọi lần nhập sai đều được cộng dồn vào `attempts` và lưu xuống DB, vượt 5 lần mã bị vô hiệu hóa ngay.

**Câu 9: Tại sao API kiểm tra đơn hàng của người khác lại trả `404` thay vì `403`?**
> Để chống lỗ hổng IDOR. Nếu trả `403 Forbidden`, kẻ tấn công biết được `bookingId` đó có tồn tại trong hệ thống; trả `404 Not Found` khiến kẻ tấn công không phân biệt được đơn không tồn tại với đơn của người khác.

**Câu 10: Phân quyền trên Frontend có đủ an toàn không? Backend bảo vệ thế nào?**
> Không. Người dùng có thể dùng Postman/curl gọi thẳng API. Do đó Backend bảo vệ 2 lớp: `SecurityConfig` chặn theo URL/HTTP Method và `@PreAuthorize` kiểm tra vai trò trực tiếp trên Controller trước khi chạy Service.

**Câu 11: Tại sao lại dùng Signed Upload cho Cloudinary thay vì gửi file ảnh qua Backend?**
> Gửi file ảnh qua Backend sẽ tốn RAM và băng thông server gấp đôi (Client → Backend → Cloudinary). Với Signed Upload, Backend chỉ ký SHA-1 các tham số bằng `API_SECRET` rồi trả chữ ký cho trình duyệt; trình duyệt gửi file thẳng lên Cloudinary, vừa nhẹ server vừa giữ bí mật `API_SECRET`.

### Nhóm 3: Giữ ghế, Đặt vé & Xử lý đồng thời (Concurrency)

**Câu 12: Hai khách cùng bấm đặt 1 ghế trong cùng 1 thời điểm thì chuyện gì xảy ra?**
> Cả hai đi vào `@Transactional` của `SeatHoldService`. MySQL có `UNIQUE (show_id, seat_id)` trên `seat_holds`. Khi gọi `flush()`, chỉ 1 transaction chèn thành công; transaction còn lại bị `DataIntegrityViolationException`, được `SeatHoldService` bắt lại và trả `409 SEAT_UNAVAILABLE`.

**Câu 13: Khách chọn 3 ghế nhưng 1 ghế đã có người giữ thì hệ thống có giữ 2 ghế còn lại không?**
> Không. Hệ thống áp dụng nguyên tắc **All-or-Nothing (`BR-HOLD-03`)**: kiểm tra toàn bộ danh sách ghế trước, nếu có bất kỳ ghế nào xung đột thì không giữ ghế nào cả và trả về `409 SEAT_UNAVAILABLE` kèm danh sách `conflictSeatIds`.

**Câu 14: Khách giữ ghế rồi đóng tab hoặc bấm quay ra trang chủ thì ghế có bị khóa 5 phút không?**
> Trên Frontend có `BookingAbortWatcher` theo dõi việc rời khỏi luồng đặt vé. Nếu người dùng thoát giữa chừng khi chưa thanh toán xong, nó tự gọi API hủy đơn `PENDING` hoặc nhả `seat_holds` ngay. Trường hợp mất mạng đột ngột không kịp gọi API thì sau 5 phút ghế cũng tự hết hạn; người đến sau gọi `holdSeats` sẽ tự xóa hold hết hạn đó trước khi chèn (`BR-HOLD-05`).

**Câu 15: Khách tạo đơn `PENDING` ở phút thứ 4 của phiên giữ ghế thì có được cộng thêm 5 phút thanh toán không?**
> Không (`BR-HOLD-04`). `BookingService` gán `booking.expires_at` bằng `earliestExpiresAt` của các `seat_holds` đang giữ, tránh việc người dùng lợi dụng tạo đơn sát giờ để giữ ghế lâu hơn 5 phút.

### Nhóm 4: Thanh toán SePay & Email

**Câu 16: Làm sao đảm bảo Webhook `/api/payments/sepay/webhook` không bị người ngoài giả mạo để tự kích hoạt vé miễn phí?**
> Dù endpoint này mở công khai (không dùng JWT vì SePay gọi), `PaymentService` bắt buộc kiểm tra header `Authorization` phải khớp chính xác với khóa bí mật `SEPAY_WEBHOOK_API_KEY` trong biến môi trường. Sai hoặc thiếu khóa sẽ bị từ chối `401 INVALID_WEBHOOK_AUTH`.

**Câu 17: Nếu SePay gửi lặp lại cùng một Webhook 2 lần thì đơn hàng có bị xử lý 2 lần không?**
> Không (tính **Idempotent**). Mỗi giao dịch SePay được gán `transaction_id = "SEPAY-" + id` có ràng buộc `UNIQUE` trong bảng `payments`. Webhook đến lần 2 bị `existsByTransactionId` phát hiện, bỏ qua và vẫn trả `200 { "success": true }` để SePay ngừng gửi lại.

**Câu 18: Nếu khách chuyển thiếu tiền, thừa tiền hoặc chuyển sau khi đơn đã hết hạn 5 phút thì sao?**
> `PaymentService` kiểm tra `isPending && isWithinDeadline && isExactAmount`. Nếu vi phạm bất kỳ điều kiện nào, hệ thống **không** đổi trạng thái đơn và **không** tạo `booking_seats` (vì ghế đã có thể thuộc về người khác), mà chỉ lưu một bản ghi `payments` trạng thái `FAILED` kèm `raw_payload` để Admin đối soát hoàn tiền thủ công.

**Câu 19: Chuyện gì xảy ra nếu thanh toán thành công nhưng server gửi email vé bị lỗi?**
> Không ảnh hưởng đến vé của khách. `PaymentService` chỉ kích hoạt gửi mail trong `TransactionSynchronization.afterCommit()` và chạy bất đồng bộ (`@Async`), nên giao dịch DB đã commit an toàn trước đó.

**Câu 20: Làm sao giao diện thanh toán tự biết khi nào khách đã chuyển khoản xong để chuyển trang?**
> Vì Webhook gọi từ SePay về Backend (không gọi trực tiếp về trình duyệt khách), màn hình thanh toán (`BookingPay.jsx`) dùng cơ chế **Polling**: gọi định kỳ `GET /api/bookings/{id}` mỗi vài giây; ngay khi thấy `bookingStatus === 'PAID'` thì dừng đồng hồ và chuyển sang trang vé.

### Nhóm 5: Thống kê, Frontend & Vận hành

**Câu 21: Tại sao trong `ReportRepository` lại dùng SQL gốc (`JdbcTemplate`) thay vì JPA Entity, và tại sao phải tách thành 3 câu query riêng?**
> Thứ nhất, thống kê là truy vấn đọc gom nhóm phức tạp (`MONTH`, `WEEKDAY`, `CASE WHEN`) không cần ánh xạ Entity, dùng `JdbcTemplate` gọn và tối ưu hiệu năng hơn. Thứ hai, một đơn hàng có nhiều ghế (`booking_seats`) và nhiều món (`booking_foods`); nếu `JOIN` cả 2 bảng trong cùng 1 câu `SUM` sẽ tạo tích Đề-các làm nhân bản doanh thu. Tách thành 3 truy vấn độc lập đảm bảo số liệu chính xác tuyệt đối.

**Câu 22: Doanh thu trong trang Thống kê được tính theo tiêu chí nào?**
> Theo `BR-RPT-01`: chỉ tính các đơn có trạng thái `PAID`, gom vào tháng của thời điểm thanh toán `SUCCESS` đầu tiên (`MIN(paid_at)`). Tổng thực thu = `Vé + Bắp + Nước + Combo + Món khác - Giảm giá`. Top phim hot xếp theo tổng số vé (`COUNT(booking_seats)`) của các đơn `PAID`.

**Câu 23: Frontend quản lý trạng thái luồng đặt vé 6 bước bằng công nghệ gì? Chuyển từ trang Lịch chiếu sang Đặt vé hoạt động ra sao?**
> Dùng React Context API (`BookingContext`) giữ phim, ngày, suất chiếu, đồ ăn, ghế, `holderToken`, bộ đếm ngược và đơn hiện tại xuyên suốt 6 trang. Khi bấm một suất trên `ShowtimePage.jsx`, trang gọi API lấy chi tiết phim, nạp sẵn phim + ngày + suất vào `BookingContext` rồi điều hướng sang `/booking/showtime` (Bước 2) để người dùng xác nhận nhanh (nếu chưa đăng nhập, `ProtectedRoute` chuyển sang `/login`).

**Câu 24: Tại sao lại dùng Flyway và `ddl-auto: validate` thay vì `ddl-auto: update`?**
> `ddl-auto: update` của Hibernate có thể tự tạo/sửa cột khó kiểm soát, không quản lý được lịch sử thay đổi và dễ gây lệch DB giữa các thành viên. Flyway quản lý từng bản nâng cấp bằng file SQL (`V1`, `V2`...), còn `ddl-auto: validate` đóng vai trò chốt kiểm tra lúc khởi động: nếu Entity viết lệch kiểu cột so với migration thì ứng dụng báo lỗi ngay.

**Câu 25: Dự án kiểm thử chất lượng bằng cách nào?**
> Backend có **169 bài test tự động** (cả Unit Test và Integration Test `@SpringBootTest` chạy trên **MySQL 8.0 thật** để kiểm chứng transaction, khóa `UNIQUE`, phân quyền, giữ ghế, thanh toán SePay và thống kê). GitHub Actions (`.github/workflows/ci.yml`) tự động dựng MySQL 8.0, chạy `mvn clean test` và `npm run build` trên mọi nhánh đẩy lên.
