# BlueMoon — Phần mềm quản lý thu phí chung cư

Ứng dụng web giúp Ban quản trị chung cư BlueMoon quản lý căn hộ, hộ gia đình, nhân khẩu, phương tiện, các khoản thu, thu phí, quỹ đóng góp và thống kê. Cư dân có cổng riêng để xem hoá đơn, thanh toán QR, nhận thông báo và gửi phản ánh.

Tài liệu chuẩn (đọc theo thứ tự ưu tiên): [`spec.md`](spec.md) → [`architecture.md`](architecture.md) → [`docs/openapi.yaml`](docs/openapi.yaml) → [`tasks.md`](tasks.md). Quy tắc làm việc cho cả nhóm và AI: [`agents.md`](agents.md).

## Công nghệ

| Phần | Công nghệ |
|---|---|
| Backend | Java 21, Spring Boot 3.5, Spring Security (JWT), Spring Data JPA, Flyway, MySQL 8.4 |
| Frontend | React 18, Vite 6, Ant Design 5, React Router, Axios |
| Kiểm thử | JUnit 5 + Testcontainers (MySQL 8.4 thật), Vitest + Testing Library |

## Tính năng theo Phase

- **Phase 1 – Lõi:** đăng ký/đăng nhập, duyệt và khoá tài khoản; căn hộ, hộ, nhân khẩu, biến đổi nhân khẩu, tạm trú/tạm vắng, phương tiện; đơn giá, sinh phí định kỳ, tiện ích theo lô; hoá đơn, mã tham chiếu `RF...`, thu phí trực tiếp; quỹ đóng góp; thống kê, trang tổng quan; nhật ký hệ thống.
- **Phase 2 – Cổng cư dân & thanh toán:** căn hộ của tôi, hoá đơn và đóng góp, lịch sử; QR chuyển khoản + webhook SePay, đối soát giao dịch; thông báo trong hệ thống (gồm thông báo thu tiền hằng tháng); xuất Excel/PDF.
- **Phase 3 – Mở rộng:** phản ánh của cư dân; quên/đặt lại mật khẩu bằng OTP email.

## Chạy trên máy

### Yêu cầu
- JDK 21, Node.js 20.18+ hoặc 22 LTS.
- MySQL 8.4 (cài trực tiếp hoặc Docker). Docker Desktop là **bắt buộc** để chạy integration test (Testcontainers).

### 1. Cơ sở dữ liệu
Ví dụ với Docker (đổi mật khẩu theo ý bạn):

```bash
docker run -d --name bluemoon-mysql -e MYSQL_ROOT_PASSWORD=<mat-khau> -e MYSQL_DATABASE=bluemoon -p 3306:3306 mysql:8.4
```

Flyway tự tạo bảng (`V1`–`V4`) khi backend khởi động lần đầu.

### 2. Biến môi trường
Sao chép `.env.example` thành `.env` ở thư mục gốc rồi điền giá trị. **Không commit `.env`.**

| Nhóm biến | Bắt buộc | Ghi chú |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Có | Kết nối MySQL |
| `JWT_SECRET` | Có | Chuỗi Base64, giải mã ≥ 32 byte |
| `APP_CORS_ALLOWED_ORIGINS` | Có | Ví dụ `http://localhost:5173` |
| `BOOTSTRAP_ADMIN_*` | Lần chạy đầu | Tạo tài khoản `ADMIN` đầu tiên khi DB chưa có admin |
| `SEPAY_*` | Không | `SEPAY_ENABLED=false` mặc định (webhook trả 401, không sinh QR) |
| `MAIL_*` | Không | `MAIL_ENABLED=false` mặc định: không gửi OTP. OTP **không bao giờ** được ghi log |

Ứng dụng từ chối khởi động nếu thiếu bí mật bắt buộc hoặc còn placeholder `${...}`.

### 3. Backend (cổng 8080)

```bash
cd backend
set -a && source ../.env && set +a   # Git Bash / Linux / macOS
./mvnw spring-boot:run               # Windows: mvnw.cmd spring-boot:run
```

Ở profile `dev`: Swagger UI tại http://localhost:8080/swagger-ui.html, và có sẵn dữ liệu mẫu (3 hộ gia đình, tài khoản cư dân `cu_dan_test` — mật khẩu mặc định khai báo trong `DevFixtureSeeder`, có thể đổi bằng biến `DEV_FIXTURE_USER_PASSWORD`).

### 4. Frontend (cổng 5173)

```bash
cd frontend
npm ci
npm run dev
```

Mở http://localhost:5173.

### Thử gửi OTP quên mật khẩu trên máy
Chạy một SMTP giả như Mailpit (`docker run -d -p 1025:1025 -p 8025:8025 axllent/mailpit`), đặt `MAIL_ENABLED=true`, `MAIL_HOST=localhost`, `MAIL_PORT=1025`, `MAIL_FROM=no-reply@bluemoon.local`, khởi động lại backend rồi xem email tại http://localhost:8025.

## Kiểm thử (cổng xác nhận bắt buộc)

```bash
cd backend && ./mvnw clean verify                 # unit + integration test (cần Docker)
cd frontend && npm run lint && npm test -- --run && npm run build
```

Không chạy Maven/Testcontainers song song với Vitest trên cùng máy.

## Cấu trúc thư mục

```
backend/   Spring Boot, mỗi module nghiệp vụ một package (auth, user, apartment, household, resident,
           vehicle, fee, billing, payment, contribution, statistics, notification, sepay, report,
           complaint, passwordreset, audit)
frontend/  React; gọi API chỉ qua src/api/, màn hình trong src/features/
docs/      openapi.yaml — hợp đồng API, frontend phải khớp 100%
```
