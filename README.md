# Akashi Cinema

Hệ thống đặt vé xem phim trực tuyến: khách hàng chọn phim, suất chiếu, ghế, đồ ăn và thanh toán bằng chuyển khoản QR; nhân viên xác nhận thanh toán tại quầy; quản trị viên quản lý phim, lịch chiếu, đồ ăn, khuyến mãi, tin tức, người dùng và xem thống kê doanh thu. Dự án Đồ án Cơ sở 2.

Kiến trúc tách hai phần: **backend** (REST API, Spring Boot) và **frontend** (React), dùng chung một cơ sở dữ liệu MySQL.

## Công nghệ

| Phần | Công nghệ |
|---|---|
| Backend | Java 17+ (dev dùng JDK 21), Spring Boot 3.2, Spring Data JPA, Spring Security, JWT |
| Cơ sở dữ liệu | MySQL 8.0 (chạy bằng Docker), Flyway quản lý cấu trúc bảng |
| Frontend | React 18, Vite, Tailwind CSS, React Router, axios, Recharts (biểu đồ thống kê) |
| Thanh toán | Chuyển khoản QR và webhook qua **SePay**; tiền mặt do STAFF/ADMIN xác nhận |
| Lưu ảnh | Cloudinary |
| Email | Gmail SMTP, hoặc Google Apps Script webhook (dùng khi chạy trên cloud) |
| Triển khai | Backend đóng gói bằng `backend/Dockerfile`; frontend host trên Cloudflare Pages (`frontend/public/_redirects`) |
| CI | GitHub Actions (`.github/workflows/ci.yml`): build frontend và chạy `mvn test` với MySQL thật |

## Tính năng chính

- **Khách hàng:** đăng ký (OTP email), đăng nhập, quên mật khẩu, xem phim và lịch chiếu, đặt vé 6 bước (phim → suất chiếu → đồ ăn → ghế → xác nhận → thanh toán), mã khuyến mãi, xem lịch sử đặt vé, giao diện sáng/tối. Bấm một suất ở trang Lịch chiếu sẽ tự chọn phim và suất rồi chuyển sang bước chọn suất để xác nhận.
- **Nhân viên (STAFF):** xác nhận thanh toán thủ công.
- **Quản trị viên (ADMIN):** quản lý phim, suất chiếu, đồ ăn, khuyến mãi, tin tức, người dùng; trang **Thống kê** gồm doanh thu theo tháng (biểu đồ cột, tách vé / bắp / nước / combo), ngày xem phim nhiều nhất theo thứ trong tuần, và top phim hot theo số vé.

## Yêu cầu môi trường

- JDK 21 (hoặc 17)
- Node.js 18 trở lên (CI dùng Node 20)
- Docker Desktop
- IntelliJ IDEA (hoặc IDE Java khác) để chạy backend

## Chạy dự án

**1. Tạo file `.env`** ở thư mục gốc từ bản mẫu rồi điền giá trị (không commit file này):

```bash
copy .env.example .env
```

Các nhóm biến (xem giá trị mẫu trong `.env.example`):

| Nhóm | Biến |
|---|---|
| Database | `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `DB_ROOT_PASSWORD`, `DB_SSL_MODE` |
| Bảo mật | `JWT_SECRET` (ít nhất 32 ký tự), `CORS_ALLOWED_ORIGINS` |
| Email | `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`; hoặc `MAIL_SCRIPT_URL`, `MAIL_SCRIPT_SECRET` nếu gửi qua Google Apps Script |
| Cloudinary | `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` |
| SePay | `SEPAY_BANK_CODE`, `SEPAY_ACCOUNT_NUMBER`, `SEPAY_ACCOUNT_NAME`, `SEPAY_WEBHOOK_API_KEY` |

Mật khẩu DB chỉ nên dùng chữ, số và dấu gạch dưới.

**2. Bật MySQL** (Docker Desktop phải đang chạy):

```bash
docker compose up -d mysql
```

MySQL nghe ở `localhost:3307` (đổi bằng `DB_PORT` trong `.env`). Database tên `Akashi_Cinema`, phân biệt hoa thường.

**3. Chạy backend:** mở thư mục `backend` bằng IDE, chạy lớp `AkashiCinemaApplication`. Lần chạy đầu Flyway tự tạo 16 bảng và nạp dữ liệu mẫu. Backend chạy ở `http://localhost:8080`, các endpoint bắt đầu bằng `/api`.

**4. Chạy frontend:**

```bash
cd frontend
npm install --legacy-peer-deps
npm run dev
```

Frontend chạy ở `http://localhost:5173` và chuyển tiếp `/api` sang backend. Cờ `--legacy-peer-deps` cần vì `@vitejs/plugin-react` và `vite` đang xung đột phiên bản peer (CI cũng dùng cờ này). Sau khi cài thêm thư viện mới, hãy khởi động lại `npm run dev` (nếu trang trắng thì chạy `npm run dev -- --force`).

## Kiểm thử

```bash
# Backend (JDK 21). Test tích hợp chạy trên MySQL thật, nên cần bật MySQL trước.
cd backend
mvn test

# Frontend
cd frontend
npm run build
```

## Tài khoản mẫu (chỉ dùng cho dev)

Cùng mật khẩu `Akashi@2026`:

| Email | Vai trò |
|---|---|
| `admin@example.com` | ADMIN |
| `staff@example.com` | STAFF |
| `customer@example.com` | CUSTOMER |

## Dọn dữ liệu và dựng lại database

Khi muốn xóa sạch database trên máy và để Flyway tạo lại từ đầu (mất toàn bộ dữ liệu đang có trong container):

```bash
docker compose down -v
docker compose up -d mysql
```

Sau đó chạy lại backend.

## Cấu trúc thư mục

```
backend/      # Spring Boot (chia package theo tầng: controller, service, repository, ...), Dockerfile
frontend/     # React + Vite
docs/         # tài liệu dự án
.github/      # CI (GitHub Actions)
docker-compose.yml   # MySQL cho môi trường dev
```

Mô tả chi tiết cấu trúc, quy ước code và quy trình làm việc nằm trong [docs/PROJECT_BRIEF.md](docs/PROJECT_BRIEF.md).

## Tài liệu

- [Tổng quan dự án](docs/PROJECT_BRIEF.md)
- [Quy tắc nghiệp vụ](docs/BUSINESS_RULES.md)
- [Đặc tả API](docs/API.md)
- [Cẩm nang kiến thức và vấn đáp](docs/TONG_HOP_KIEN_THUC_VA_VAN_DAP.md)
- [Quy trình khởi động hằng ngày](docs/SetUpEveryday.md)
