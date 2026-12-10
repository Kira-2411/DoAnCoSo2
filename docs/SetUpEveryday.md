# Quy trình khởi động và tắt máy hằng ngày

## Trước khi tắt máy

1. Tắt Frontend và Backend: nhấn `Ctrl + C` ở các terminal đang chạy (hoặc bấm nút Stop đỏ trong IntelliJ).
2. Tắt MySQL an toàn, mở terminal tại thư mục gốc dự án:

```bash
docker compose stop
```

> ⚠️ **Tuyệt đối KHÔNG dùng `docker compose down -v` khi tắt máy.** Cờ `-v` xóa sạch toàn bộ dữ liệu (phim, suất chiếu, tài khoản, vé...) trong database.

## Hôm sau mở máy: 4 bước khởi động lại

**Bước 1: Mở Docker Desktop.** Đợi 10 đến 30 giây đến khi Docker báo *Engine running*.

**Bước 2: Khởi động MySQL.** Tại thư mục gốc dự án:

```bash
docker compose up -d mysql
```

Lệnh này đánh thức lại container MySQL và giữ nguyên dữ liệu hôm trước.

**Bước 3: Khởi động Backend.** Mở thư mục `backend` bằng IntelliJ IDEA, chạy lớp `AkashiCinemaApplication` (JDK 21). Backend đọc cấu hình từ `.env`, kết nối MySQL (cổng 3307), chạy Flyway và mở ở cổng 8080.

**Bước 4: Khởi động Frontend.** Mở terminal mới:

```bash
cd frontend
npm run dev
```

Mở trình duyệt tại `http://localhost:5173`.

## Khi vừa kéo code mới (`git pull`)

- Nếu `frontend/package.json` có thư viện mới (ví dụ `recharts`), chạy lại `npm install --legacy-peer-deps` trong `frontend/`, rồi **khởi động lại** `npm run dev`. Nếu trang trắng hoặc lỗi lạ, chạy `npm run dev -- --force` và bấm `Ctrl + Shift + R` trong trình duyệt.
- Nếu có file migration mới trong `backend/src/main/resources/db/migration/`, chỉ cần chạy lại backend, Flyway tự áp dụng.
- Nếu `.env.example` có biến mới, thêm biến đó vào `.env` của bạn.

## Lưu ý về tài khoản MySQL

MySQL chỉ đọc `DB_USER`, `DB_PASSWORD` từ `.env` để tạo tài khoản ở **lần đầu** volume được tạo. Nếu đổi các giá trị này sau đó mà muốn áp dụng, phải dựng lại database (mất dữ liệu):

```bash
docker compose down -v
docker compose up -d mysql
```

Chỉ làm khi chấp nhận mất dữ liệu cục bộ. Hằng ngày chỉ dùng `docker compose up -d mysql`.
