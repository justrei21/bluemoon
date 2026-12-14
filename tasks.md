# TASKS.md — Kế hoạch triển khai Phase 1–3 (Nhóm 5 người: 3 + 2 song song)

> Nguồn chuẩn: `SPEC.md` (ĐÃ DUYỆT) & `ARCHITECTURE.md`.
> Quy tắc bắt buộc: đọc `AGENTS.md` trước khi làm mỗi task. Mỗi task làm trên nhánh riêng `feat/<ma-task>` và chỉ đánh dấu `[x]` khi build + test xanh.

---

## Tổng quan phân công

| Giai đoạn / Nhóm | Thành viên | Phạm vi phụ trách |
|---|---|---|
| **Giai đoạn 0** | 1–2 người Lead (VD: B1 + A1) | Dựng monorepo, DB `V1`, toàn bộ Entity/Repo cơ bản, Security Baseline, Seed + Dev Fixtures, khung FE |
| **Nhóm A (3 người)**<br>*Tài chính, Thu phí & Thống kê* | **A1** | Đơn giá (`fee`), Đợt thu & Sinh phí định kỳ (`billing`), Tiện ích theo lô |
| | **A2** | Gom hóa đơn (`Invoice`/`InvoiceItem`), Mã `RF...`, Thu phí trực tiếp (`payment`), Hủy hóa đơn |
| | **A3** | Quỹ & Đóng góp tự nguyện (`contribution`), Thống kê (`statistics`), Trang Tổng quan |
| **Nhóm B (2 người)**<br>*Tài khoản, Căn hộ & Nhân khẩu* | **B1** | `auth`, `user` (duyệt/khóa/liên kết, tạo `ADMIN`), `apartment`, `household`, xem `audit` |
| | **B2** | `resident` (nhân khẩu, biến đổi, tạm trú, tạm vắng), `vehicle` (phương tiện theo hộ) |

---

## GIAI ĐOẠN 0 — NỀN MÓNG CHUNG (Bắt buộc merge vào `dev` trước khi tách 2 nhóm)

### `[x] S0-01` — Khởi tạo Monorepo, Dependency & Cấu hình môi trường
- **Phụ trách:** Lead (B1) | **Nhánh:** `feat/S0-01-monorepo-setup`
- **Phụ thuộc:** Không
- **Phạm vi file:** `.gitignore`, `.env.example`, `backend/pom.xml`, `backend/src/main/resources/application*.yml`, `frontend/package.json`, `frontend/vite.config.js`, `frontend/.env.example`, `ARCHITECTURE.md`
- **Công việc:**
  - Khởi tạo project Spring Boot 3.5.x (Java 21, Maven Wrapper) và React + Vite + Ant Design + Axios + Recharts + Dayjs + Vitest theo whitelist ở `ARCHITECTURE.md`.
  - Cài đặt thực tế thành công, chốt số phiên bản chính xác (bỏ `^` ở `package.json`, commit `package-lock.json`) và cập nhật lại bảng phiên bản trong `ARCHITECTURE.md`.
  - Tạo `.env.example`, `application.yml` (`ddl-auto: validate`, `open-in-view: false`, tắt Springdoc, không có mặc định cho bí mật), `application-dev.yml` (bật Springdoc, cho phép tắt `startup-catchup-enabled`), bộ kiểm tra khởi động từ chối biến bí mật rỗng hoặc còn `${`.
  - Cấu hình test support: Testcontainers `mysql:8.4` mặc định + profile `test-local` dùng `TEST_DB_*` cho máy không chạy Docker.
- **Definition of Done:** `cd backend && ./mvnw test-compile` và `cd frontend && npm ci && npm run build` chạy xanh; chạy app thiếu `JWT_SECRET` hoặc `DB_PASSWORD` bị dừng ngay lúc khởi động.

### `[x] S0-02` — Migration DB `V1`, toàn bộ Entity, Repository & Read-only Query Services
- **Phụ trách:** Lead (A1) | **Nhánh:** `feat/S0-02-db-entities-queries`
- **Phụ thuộc:** `S0-01`
- **Phạm vi file:** `backend/src/main/resources/db/migration/V1__init_phase1.sql`, `backend/src/main/java/vn/bluemoon/common/entity/BaseEntity.java`, toàn bộ `entity/` và `repository/` của các module Phase 1, `ApartmentQueryService`, `HouseholdQueryService`, `VehicleQueryService`, `AuditLogService`, `SchemaConstraintIT.java`
- **Công việc:**
  - Tạo `V1__init_phase1.sql` khớp 100% thiết kế ở Mục 3 `ARCHITECTURE.md` (generated column `STORED`, `DECIMAL(15,2)`, `amount > 0`, `CHECK` của `payments` và `payment_references`, bỏ composite FK `fk_households_head`).
  - Tạo toàn bộ JPA Entity (không dùng `@Data`/`@ToString`/`@EqualsAndHashCode`; map generated column `insertable=false, updatable=false`) và Repository cơ bản.
  - Dựng sẵn 3 read-only query service (`ApartmentQueryService`, `HouseholdQueryService`, `VehicleQueryService`) lấy danh sách căn/hộ/xe hiệu lực tại mốc chốt ngày 1 để Nhóm A dùng ngay.
  - Dựng `AuditLogService` ghi log quản trị.
- **Definition of Done:** `SchemaConstraintIT` chạy xanh trên MySQL 8.4 (xác nhận `ddl-auto: validate` pass, các generated column + `UNIQUE`, `CHECK` `amount > 0`, `ck_payments_one_target`, và kịch bản `TRANSFER` chủ hộ cũ của hộ `ENDED`).

### `[x] S0-03` — Security Baseline, Error Handling & Seed 30 tầng / 150 căn
- **Phụ trách:** Lead (B1) | **Nhánh:** `feat/S0-03-security-seed`
- **Phụ thuộc:** `S0-02`
- **Phạm vi file:** `backend/src/main/java/vn/bluemoon/security/**`, `common/dto/**`, `common/exception/**`, `config/**`, `seed/**`, `resources/seed/building.yml`, `SeedIT.java`
- **Công việc:**
  - Dựng `SecurityConfig` (`@EnableMethodSecurity`, đúng thứ tự `requestMatchers` SEC-01→08), `JwtService`, `JwtAuthenticationFilter` (đọc DB kiểm tra `ACTIVE` + `tokenVersion`), `RateLimitFilter` + `LoginAttemptService` (Caffeine), tắt đăng ký kép servlet container (`FilterRegistrationBean`).
  - Dựng `ApiResponse`, `PageResponse`, `ApiErrorResponse`, `GlobalExceptionHandler` (xử lý riêng `AccessDeniedException`, MySQL error 1062 → `409`, từ chối trường JSON lạ → `400`).
  - Dựng `seed/building.yml` + Seeder idempotent (30 tầng, 150 căn, 7 `FeeType`, đơn giá mặc định 10.000/7.000/70.000/1.200.000, `ADMIN` đầu tiên từ `BOOTSTRAP_ADMIN_*`).
  - Dựng `DevFixtureSeeder` (chỉ bật ở profile `dev`) tạo dữ liệu giả tối thiểu (xem mục Test Fixtures cuối file) để Nhóm A làm việc ngay.
- **Definition of Done:** `SeedIT` pass (**Tiêu chí #11**: đúng 30 tầng, 150 căn, chạy lại không trùng, không ghi đè); khởi động profile `dev` mở được Swagger UI.

### `[x] S0-04` — Khung Frontend, API Client, `AuthGuard` & Tách Route 2 nhóm
- **Phụ trách:** Lead (A1) | **Nhánh:** `feat/S0-04-frontend-scaffold`
- **Phụ thuộc:** `S0-01`
- **Phạm vi file:** `frontend/src/api/client.js`, `src/guards/AuthGuard.jsx`, `src/layouts/**`, `src/routes/{index,financeRoutes,residenceRoutes}.jsx`, `src/utils/**`, `src/App.jsx`
- **Công việc:**
  - Dựng `src/api/client.js` (Axios instance đọc `VITE_API_BASE_URL`, gắn `Authorization` từ `sessionStorage`, gặp `401` xóa token về `/login`, cấm `console.log` token/header).
  - Dựng `AuthGuard` kiểm tra token, hạn dùng và `role` (`/admin/*` yêu cầu `ADMIN`).
  - Dựng `AuthLayout`, `AdminLayout` (Sidebar đọc menu từ 2 file tách biệt `residenceRoutes.jsx` và `financeRoutes.jsx` để 2 nhóm không conflict).
  - Tạo `utils/format.js` (format tiền VND, ngày `YYYY-MM-DD`).
- **Definition of Done:** Vitest test cho `AuthGuard` và interceptor `401` chạy xanh; `npm run lint && npm run build` pass.

### `[x] S0-05` — Chốt API Contract Phase 1 (`docs/openapi.yaml`)
- **Phụ trách:** B1 + A1 cùng duyệt | **Nhánh:** `feat/S0-05-openapi-contract`
- **Phụ thuộc:** `S0-03`
- **Phạm vi file:** `docs/openapi.yaml`
- **Công việc:**
  - Khai báo đầy đủ endpoint, method, quyền, request/response DTO và mã lỗi cho toàn bộ Phase 1 của cả Nhóm A và Nhóm B theo chuẩn mục 7 `SPEC.md`.
- **Definition of Done:** Cả 2 nhóm duyệt xong `docs/openapi.yaml` và merge vào `dev`. Từ mốc này, **Nhóm A và Nhóm B tách nhánh làm song song**.

---

## NHÓM A (3 NGƯỜI) — MIỀN TÀI CHÍNH, THU PHÍ & THỐNG KÊ

### Thành viên A1: Đơn giá, Sinh phí định kỳ & Tiện ích theo lô

#### `[x] A1-01` — Quản lý Loại phí & Đơn giá (`/api/fee-units/**`)
- **Phụ trách:** A1 | **Nhánh:** `feat/A1-01-fee-rates`
- **Phụ thuộc:** Giai đoạn 0
- **Phạm vi file:** BE `fee/**`; FE `src/api/feeApi.js`, `src/features/fee/**`, `src/routes/financeRoutes.jsx`
- **Công việc:**
  - BE: CRUD/xem danh sách `FeeType` và thêm `FeeRate` mới có `effectiveFrom` (ngày 1 của tháng). Kiểm tra chặt khoảng giá (`SERVICE` 2.500–16.500, `MANAGEMENT` ≥ 7.000, cấm đổi giá xe máy/ô tô hoặc đặt giá xe theo loại căn); không sửa giá đã dùng; ghi `AuditLog`.
  - FE: Màn hình Đơn giá (bảng lịch sử đơn giá theo loại căn + form thêm bảng giá mới).
- **Definition of Done:** Test xác nhận từ chối giá ngoài khoảng (`400`), `USER` gọi nhận `403`, đổi giá mới không sửa bản ghi cũ.

#### `[x] A1-02` — Sinh phí định kỳ (Scheduler + Thủ công) & Danh sách `Bill`
- **Phụ trách:** A1 | **Nhánh:** `feat/A1-02-billing-generation`
- **Phụ thuộc:** `A1-01`
- **Phạm vi file:** BE `billing/{controller,service,dto}/` (phần `CollectionPeriod`, `Bill`, `BillingGenerationService`, `BillingScheduler`); FE `src/api/billingApi.js`, `src/features/billing/**`, `src/routes/financeRoutes.jsx`
- **Công việc:**
  - BE: Dựng `BillingGenerationService.generate(year, month, dueDate, actor)` dùng `BigDecimal` + làm tròn `HALF_UP`, mốc chốt ngày 1 (đọc qua `ApartmentQueryService`, `HouseholdQueryService`, `VehicleQueryService`), khóa `collection_periods`, retry tối đa 3 lần nếu đua tạo kỳ, lưu đầy đủ snapshot vào `Bill`, bỏ qua xe = 0.
  - Gắn Scheduler ngày 1 lúc 00:05 (`Asia/Ho_Chi_Minh`) và startup catch-up (chỉ chạy khi `startup-catchup-enabled=true` **và** kỳ tháng hiện tại chưa tồn tại).
  - API tra cứu/lọc `Bill` đa tiêu chí và hủy `Bill` chưa trả (có lý do, ghi `AuditLog`).
  - FE: Màn hình Đợt thu tháng (nút "Tạo đợt thu tháng MM/YYYY", hiển thị kết quả `created/skipped/errors`) và bảng tra cứu `Bill`.
- **Definition of Done:** `BillingGenerationIT` và `BillSnapshotIT` pass (**Tiêu chí #3, #4**: chạy 2 lần/đồng thời không trùng; đổi giá/diện tích/xe không đổi `Bill` cũ; restart không tạo lại `Bill` đã hủy).

#### `[x] A1-03` — Nhập tiện ích Điện, Nước, Internet theo lô (`/api/utility-bills/**`)
- **Phụ trách:** A1 | **Nhánh:** `feat/A1-03-utility-batch`
- **Phụ thuộc:** `A1-02`
- **Phạm vi file:** BE `billing/` (phần `UtilityBillController`, `UtilityBillService`); FE `src/features/billing/pages/UtilityBatchPage.jsx`
- **Công việc:**
  - BE: API nhập lẻ và nhập theo lô (validate toàn bộ lô: `amount > 0`, căn tồn tại, hộ hiệu lực, không trùng `Bill` chưa hủy trong kỳ; có bước preview báo lỗi từng dòng; chỉ lưu khi cả lô hợp lệ trong 1 transaction).
  - FE: Màn hình Tiện ích theo lô (nhập bảng/CSV/form nhiều dòng, xem trước lỗi từng dòng trước khi bấm Lưu).
- **Definition of Done:** Integration test xác nhận lô có 1 dòng sai (`amount <= 0` hoặc trùng kỳ) thì không lưu bất kỳ dòng nào; lô hợp lệ tạo đủ `Bill` + snapshot.

---

### Thành viên A2: Gom hóa đơn, Mã tham chiếu `RF...` & Thu phí trực tiếp

#### `[x] A2-01` — Mã tham chiếu `RF...`, Gom hóa đơn (`Invoice`) & Hủy hóa đơn
- **Phụ trách:** A2 | **Nhánh:** `feat/A2-01-invoice-management`
- **Phụ thuộc:** Giai đoạn 0 (chạy song song với `A1-01`/`A1-02` nhờ Dev Fixtures)
- **Phạm vi file:** BE `payment/service/PaymentReferenceService.java`, `billing/` (phần `InvoiceController`, `InvoiceService`); FE `src/api/invoiceApi.js`, `src/features/billing/pages/Invoice*.jsx`, `src/routes/financeRoutes.jsx`
- **Công việc:**
  - BE: `PaymentReferenceService` sinh mã `RF...` duy nhất, ghi đồng thời vào `payment_references` và `invoices.payment_reference_code` (`qr_code_url` để `NULL`).
  - `InvoiceService`: tạo `Invoice` gom các `Bill` `UNPAID` cùng hộ (khóa các `Bill` theo ID tăng dần, `READ_COMMITTED`), tính `totalAmount` từ tổng `Bill` con, lưu snapshot `Invoice` và `InvoiceItem`.
  - API hủy `Invoice` `UNPAID` (có lý do, đặt `invoice_items.active = false` để `Bill` được gom lại, giữ dòng lịch sử, ghi `AuditLog`).
  - FE: Màn hình Khoản thu & Hóa đơn (chọn nhiều `Bill` chưa trả của 1 hộ để gom `Invoice`, xem chi tiết, hủy hóa đơn).
- **Definition of Done:** Integration test xác nhận 1 `Bill` không thể thuộc 2 `Invoice` active cùng lúc (`409`); hủy `Invoice` xong có thể gom lại `Bill` đó; `paymentReferenceCode` bắt đầu bằng `RF`.

#### `[x] A2-02` — Thu phí trực tiếp (`mark-paid` cho `Invoice` và `Bill` lẻ)
- **Phụ trách:** A2 | **Nhánh:** `feat/A2-02-direct-payment`
- **Phụ thuộc:** `A2-01`
- **Phạm vi file:** BE `payment/**`; FE `src/api/paymentApi.js`, `src/features/payment/**`, `src/routes/financeRoutes.jsx`
- **Công việc:**
  - BE: API `mark-paid` cho `Invoice` (khóa `Invoice` → các `Bill` con theo ID tăng dần, `READ_COMMITTED`, tạo `Payment`, chuyển `Invoice` + **toàn bộ `Bill` con** sang `PAID`, ghi `AuditLog`).
  - API `mark-paid` cho `Bill` lẻ (khóa `Bill`, chặn nếu `Bill` đang nằm trong `Invoice` active).
  - Server tự lấy số tiền từ `Invoice`/`Bill`, không tin số tiền từ client; trả `409` nếu đã `PAID` hoặc `CANCELLED`.
  - FE: Màn hình Thu phí (tìm theo căn/chủ hộ/kỳ, chọn `Invoice` hoặc `Bill` lẻ, nhập người nộp/phương thức `CASH`/`BANK_TRANSFER`/ghi chú, hiển thị biên nhận sau khi thu).
- **Definition of Done:** `InvoicePaymentIT` và `PaymentConcurrencyIT` pass (**Tiêu chí #5, #6**: mọi `Bill` con thành `PAID`; lỗi giữa chừng rollback toàn bộ; 2 request thu đồng thời chỉ 1 thành công và 1 nhận `409`).

---

### Thành viên A3: Quỹ đóng góp tự nguyện, Thống kê & Tổng quan

#### `[x] A3-01` — Quản lý Loại quỹ & Đợt đóng góp tự nguyện
- **Phụ trách:** A3 | **Nhánh:** `feat/A3-01-contribution-campaigns`
- **Phụ thuộc:** Giai đoạn 0
- **Phạm vi file:** BE `contribution/` (phần `ContributionType`, `Contribution`); FE `src/api/contributionApi.js`, `src/features/contribution/**`, `src/routes/financeRoutes.jsx`
- **Công việc:**
  - BE: CRUD Loại quỹ (`ContributionType`, soft delete) và Đợt đóng góp (`Contribution`, `currentAmount = 0`, tuyệt đối không tạo `Bill`). API đóng/hủy đợt (đợt đã có tiền thu không được hủy, chỉ được đóng; ghi `AuditLog`).
  - FE: Màn hình Quỹ & Đợt đóng góp (tab Loại quỹ + tab Đợt thu, trạng thái tiến độ nếu có mục tiêu).
- **Definition of Done:** Test xác nhận tạo đợt đóng góp không phát sinh `Bill`, đợt đã có tiền không hủy được (`400`/`409`).

#### `[x] A3-02` — Ghi nhận hộ đóng góp trực tiếp & Chống cộng trùng
- **Phụ trách:** A3 | **Nhánh:** `feat/A3-02-resident-contribution`
- **Phụ thuộc:** `A3-01`
- **Phạm vi file:** BE `contribution/` (phần `ResidentContribution`, `ContributionPaymentService`); FE `src/features/contribution/components/RecordContributionModal.jsx`
- **Công việc:**
  - BE: API ghi nhận đóng góp trực tiếp (kiểm tra đợt `ACTIVE`, `amount > 0`, ngày nộp trong thời gian đợt, hỗ trợ `idempotencyKey`).
  - Khóa `Contribution` → `ResidentContribution` (`READ_COMMITTED`), tìm đợt bằng `residentContribution.getContribution().getId()`, tạo `Payment`, chuyển `PAID` và cộng `currentAmount` trong cùng 1 transaction.
  - FE: Form ghi nhận đóng góp (tự sinh `idempotencyKey` mỗi lần mở form để chống double-click) và lịch sử đóng góp của đợt.
- **Definition of Done:** `ContributionPaymentIT` pass (**Tiêu chí #7**: fixture có `Contribution.id != ResidentContribution.id`, gửi lặp cùng `idempotencyKey` hoặc gọi đồng thời chỉ cộng tiền đúng 1 lần, `current_amount` = tổng `PAID`).

#### `[x] A3-03` — Thống kê Thu phí, Đóng góp & Trang Tổng quan
- **Phụ trách:** A3 | **Nhánh:** `feat/A3-03-statistics-dashboard`
- **Phụ thuộc:** `A3-02` (có thể bắt đầu sớm phần query nhờ Dev Fixtures)
- **Phạm vi file:** BE `statistics/**`; FE `src/api/statisticsApi.js`, `src/features/statistics/**`, `src/routes/financeRoutes.jsx`
- **Công việc:**
  - BE: Repository truy vấn chỉ đọc (`@Transactional(readOnly = true)`) cho:
    - Thống kê phí (tính trên `Bill`, không cộng `Invoice`: phải thu, đã thu, còn nợ, quá hạn, tỷ lệ thu; lọc theo kỳ của `Bill` hoặc khoảng ngày của `Payment`).
    - Thống kê đóng góp (chỉ tính `PAID`: tổng tiền, số lượt, số hộ tham gia không trùng, tiến độ mục tiêu; không có cột công nợ).
  - FE: Màn hình Thống kê (bộ lọc đa tiêu chí ghi rõ đang lọc theo kỳ hay ngày thu, bảng chi tiết, biểu đồ Recharts) và Trang Tổng quan Admin.
- **Definition of Done:** `StatisticsIT` pass (**Tiêu chí #8**: hộ không đóng góp không xuất hiện trong công nợ; tổng phải thu/đã thu khớp DB).

---

## NHÓM B (2 NGƯỜI) — MIỀN TÀI KHOẢN, CĂN HỘ, NHÂN KHẨU & PHƯƠNG TIỆN

### Thành viên B1: Tài khoản, Phân quyền, Căn hộ, Hộ gia đình & AuditLog

#### `[x] B1-01` — Đăng ký, Đăng nhập, Hồ sơ & Đổi mật khẩu
- **Phụ trách:** B1 | **Nhánh:** `feat/B1-01-auth-profile`
- **Phụ thuộc:** Giai đoạn 0
- **Phạm vi file:** BE `auth/**`, `user/` (phần `/api/me`); FE `src/api/authApi.js`, `src/features/auth/**`, `src/routes/residenceRoutes.jsx`
- **Công việc:**
  - BE: `POST /api/auth/register` (DTO whitelist không có `role`/`status`, gán cứng `USER` + `PENDING`, BCrypt), `POST /api/auth/login` (chỉ `ACTIVE`, tích hợp `LoginAttemptService` 5 lần sai/15 phút → `429`), `GET/PUT /api/me`, `PUT /api/me/password` (lấy `userId` từ `SecurityContextHolder`, tăng `tokenVersion` trong cùng transaction).
  - FE: Màn hình Đăng nhập, Đăng ký, Hồ sơ cá nhân, Đổi mật khẩu.
- **Definition of Done:** `RegistrationSecurityIT`, `TokenRevocationIT`, `RateLimitIT` pass (**Tiêu chí #2, #9**: gửi `role: "ADMIN"` bị `400`; đổi mật khẩu làm token cũ nhận `401`; vượt ngưỡng login/register nhận `429`).

#### `[x] B1-02` — Quản trị Tài khoản (Duyệt, Khóa, Liên kết, Tạo `ADMIN`) & Xem `AuditLog`
- **Phụ trách:** B1 | **Nhánh:** `feat/B1-02-admin-users-audit`
- **Phụ thuộc:** `B1-01`
- **Phạm vi file:** BE `user/` (phần `/api/admin/users/**`), `audit/controller/**`; FE `src/api/userApi.js`, `src/features/user/**`, `src/features/audit/**`, `src/routes/residenceRoutes.jsx`
- **Công việc:**
  - BE: Danh sách user, duyệt/từ chối `PENDING` kèm liên kết `residentId` (1 nhân khẩu tối đa 1 tài khoản), khóa/mở khóa (tăng `tokenVersion` khi khóa; khóa các `ADMIN` `ACTIVE` theo ID để chặn tự khóa mình hoặc khóa `ADMIN` cuối cùng), `POST /api/admin/users/admins` tạo `ADMIN` mới; mọi thao tác ghi `AuditLog`. API tra cứu `AuditLog`.
  - FE: Màn hình Duyệt & Quản lý tài khoản (có nút tạo `ADMIN`), màn hình tra cứu `AuditLog`.
- **Definition of Done:** `AdminAccountIT` pass (**Tiêu chí #10**: `USER` gọi nhận `403`, không khóa được chính mình hoặc admin cuối kể cả khi 2 admin khóa nhau đồng thời).

#### `[x] B1-03` — Quản lý Căn hộ (`Floor`, `Apartment`) & Hộ gia đình (`Household`)
- **Phụ trách:** B1 | **Nhánh:** `feat/B1-03-apartments-households`
- **Phụ thuộc:** `B1-02`
- **Phạm vi file:** BE `apartment/**`, `household/**`; FE `src/api/apartmentApi.js`, `src/api/householdApi.js`, `src/features/apartment/**`, `src/features/household/**`, `src/routes/residenceRoutes.jsx`
- **Công việc:**
  - BE: CRUD/tra cứu Căn hộ (kiểm tra loại căn khớp loại tầng, không tự đổi `RENT` hay sinh phí thuê khi thêm cư dân, soft delete).
  - CRUD Hộ gia đình: tạo hộ (khóa `Apartment` → tạo hộ → tạo nhân khẩu đầu tiên → gán chủ hộ trong 1 transaction), đổi chủ hộ (khóa `Household` + `Resident`, kiểm tra chủ hộ thuộc chính hộ đó), kết thúc hộ (`ENDED` + `endDate`, cập nhật trạng thái căn), ghi `AuditLog`.
  - FE: Màn hình Căn hộ (lọc theo tầng/loại/trạng thái) và màn hình Hộ gia đình (tạo hộ, xem chi tiết, đổi chủ hộ, kết thúc hộ).
- **Definition of Done:** Integration test xác nhận 1 căn không có 2 hộ `ACTIVE` (`409`), thêm cư dân vào căn trống không phát sinh hóa đơn hay phí thuê.

---

### Thành viên B2: Nhân khẩu, Biến đổi nhân khẩu, Tạm trú/Tạm vắng & Phương tiện

#### `[x] B2-01` — Quản lý Nhân khẩu (`Resident`) & Biến đổi nhân khẩu (`ResidencyChange`)
- **Phụ trách:** B2 | **Nhánh:** `feat/B2-01-residents-changes`
- **Phụ thuộc:** Giai đoạn 0 (chạy song song với `B1-03` nhờ Dev Fixtures)
- **Phạm vi file:** BE `resident/` (phần `Resident`, `ResidencyChange`); FE `src/api/residentApi.js`, `src/features/resident/**`, `src/routes/residenceRoutes.jsx`
- **Công việc:**
  - BE: CRUD & tra cứu nhân khẩu (theo họ tên, giấy tờ, hộ, căn, `residenceType`, `status`).
  - Ghi nhận biến đổi nhân khẩu (`MOVE_IN`, `MOVE_OUT`, `TRANSFER`, `BIRTH`, `DEATH`, `HEAD_CHANGE`, `CORRECTION`): khóa `Resident` (theo ID tăng dần), cập nhật hồ sơ hiện tại và thêm bản ghi lịch sử `ResidencyChange` (chỉ thêm, không sửa/xóa) trong cùng 1 transaction, ghi `AuditLog`.
  - FE: Màn hình Nhân khẩu & Biến đổi nhân khẩu (tra cứu đa tiêu chí phục vụ cung cấp cho cơ quan chức năng).
- **Definition of Done:** Integration test xác nhận kịch bản `TRANSFER` cư dân (kể cả từng là chủ hộ của hộ `ENDED`) cập nhật đúng hộ mới và lưu đủ lịch sử `ResidencyChange`.

#### `[x] B2-02` — Quản lý Tạm trú (`TemporaryResidence`) & Tạm vắng (`TemporaryAbsence`)
- **Phụ trách:** B2 | **Nhánh:** `feat/B2-02-temp-residence-absence`
- **Phụ thuộc:** `B2-01`
- **Phạm vi file:** BE `resident/` (phần `TemporaryResidence`, `TemporaryAbsence`); FE `src/features/resident/pages/TemporaryStayPage.jsx`
- **Công việc:**
  - BE: Đăng ký/kết thúc/hủy tạm trú (tạo hoặc dùng lại `Resident` với `residenceType = TEMPORARY` + tạo `TemporaryResidence` trong cùng transaction; chuyển sang thường trú cập nhật `residenceType` + ghi `ResidencyChange`).
  - Đăng ký/kết thúc/hủy tạm vắng (chỉ áp dụng cho `PERMANENT`, không tự đổi phí).
  - Khóa `Resident` trước khi kiểm tra không chồng khoảng thời gian (`fromDate`–`toDate`); tra cứu theo người, hộ, căn, loại, khoảng thời gian.
  - FE: Màn hình Tạm trú / Tạm vắng (2 tab rõ ràng, bộ lọc theo khoảng thời gian để tra cứu nhanh).
- **Definition of Done:** Integration test xác nhận chặn 2 đợt tạm trú/tạm vắng chồng thời gian (`409`/`400`), chặn đăng ký tạm vắng cho người `TEMPORARY`.

#### `[x] B2-03` — Quản lý Phương tiện (`Vehicle`)
- **Phụ trách:** B2 | **Nhánh:** `feat/B2-03-vehicles`
- **Phụ thuộc:** Giai đoạn 0
- **Phạm vi file:** BE `vehicle/**`; FE `src/api/vehicleApi.js`, `src/features/vehicle/**`, `src/routes/residenceRoutes.jsx`
- **Công việc:**
  - BE: CRUD & tra cứu phương tiện theo hộ/căn/loại xe (`MOTORBIKE`, `CAR`)/biển số (chuẩn hóa biển số in hoa, bỏ khoảng trắng thừa). Khóa `Household` khi đăng ký/hủy; hủy xe đặt `status = CANCELLED` và `registeredTo` (không xóa cứng nếu đã phát sinh lịch sử); ghi `AuditLog`.
  - FE: Màn hình Phương tiện (thêm/hủy xe gắn với hộ, lọc theo loại xe và trạng thái).
- **Definition of Done:** Integration test xác nhận 1 biển số không có 2 đăng ký `ACTIVE` (`409`), hủy xe xong có thể đăng ký lại biển số đó.

---

## GIAI ĐOẠN TÍCH HỢP CUỐI PHASE 1 (Cả 5 thành viên)

### `[x] INT-01` — Kiểm thử Bảo mật toàn cục & Đối soát Contract
- **Phụ trách:** B1 + A1 | **Nhánh:** `feat/INT-01-phase1-gate`
- **Phụ thuộc:** Toàn bộ task `A1-*`, `A2-*`, `A3-*`, `B1-*`, `B2-*` đã merge vào `dev`
- **Công việc:**
  - Viết và chạy `SecurityAccessIT` (**Tiêu chí #1**: duyệt toàn bộ mapping quản trị — không token `401`, `USER` `403`, kiểm tra mọi controller quản trị có `@PreAuthorize`).
  - Rà soát thủ công `frontend/src/api/` khớp 100% `docs/openapi.yaml` và Swagger UI; đảm bảo không có file thừa, không có `console.log` token.
  - Chạy toàn bộ cổng xác nhận Phase 1: `cd backend && ./mvnw verify` và `cd frontend && npm ci && npm run lint && npm test -- --run && npm run build`.
- **Definition of Done:** Đạt **11/11 tiêu chí nghiệm thu Phase 1** trong `SPEC.md`, sẵn sàng demo hoặc mở Phase 2.

---

## PHASE 2 — CHẶT CHẼ & TRẢI NGHIỆM (`SPEC.md` Mục 3)

| Mã | Nội dung | Nhánh / PR | Trạng thái |
|---|---|---|---|
| `P2-00` | Nền Phase 2: migration `V2`, Security portal/webhook, `PortalContextService`, contract | `feat/P2-phase2` | `[x]` |
| `P2-G1` | Nhóm 1: Căn hộ của tôi, Thông báo (gồm thông báo thu tiền hằng tháng) | PR #34 → `feat/P2-phase2` | `[x]` |
| `P2-2.1` | Nhóm 2: API cổng cư dân hoá đơn/đóng góp/lịch sử, xuất Excel/PDF | PR #35 → `main` | `[x]` |
| `P2-2.2` | Nhóm 2: QR SePay, webhook, đối soát giao dịch | PR #35 → `main` | `[x]` |
| `P2-2.3` | Nhóm 2: Giao diện hoá đơn & QR, lịch sử, đối soát, nút xuất báo cáo | PR #36 → `main` | `[x]` |

## PHASE 3 — MỞ RỘNG

| Mã | Nội dung | Nhánh / PR | Trạng thái |
|---|---|---|---|
| `P3-01` | Phản ánh cư dân (migration `V3`, portal + admin, AuditLog) | PR #40 → `feat/P2-phase2` | `[x]` |
| `P3-02` | Quên / đặt lại mật khẩu bằng OTP email (migration `V4`, rate limit, mail) | PR #40 → `feat/P2-phase2` | `[x]` |
| `P3-OPT` | Tuỳ chọn: Firebase push, xuất Word, sơ đồ chỗ đỗ (`ParkingSlot`) | — | `[ ]` không làm (tuỳ chọn) |

### `[x] INT-02` — Cổng tích hợp Phase 2 + Phase 3
- **Nhánh:** `feat/INT-02-phase2-phase3-gate` (từ `feat/P2-phase2`, merge `main` chứa Nhóm 2) → PR vào `dev`.
- **Công việc:**
  - Gộp Nhóm 1 + Nhóm 2 + Phase 3. Xung đột chỉ nằm ở test mốc schema/bảo mật.
  - Chốt số lượng: **26 entity, 26 bảng** (`V1`–`V4`), **20 controller quản trị** có `@PreAuthorize("hasRole('ADMIN')")`; mọi controller `Portal*` có `hasRole('USER')`.
  - Bổ sung mục menu admin "Đối soát giao dịch" (`/admin/reconciliation`) vốn có route nhưng thiếu menu.
  - Đối soát `docs/openapi.yaml`: không trùng key/`operationId`, không `$ref` gãy.
  - Chạy toàn bộ cổng xác nhận: `./mvnw clean verify` và `npm run lint && npm test -- --run && npm run build`.
- **Definition of Done:** Toàn bộ cổng xanh; `dev` chứa đủ Phase 1 + 2 + 3 bắt buộc.

---

## 1. Lịch trình đồng bộ & Merge Checkpoints

| Mốc | Thời điểm dự kiến | Điều kiện đạt mốc (Merge vào `dev`) |
|---|---|---|
| **Mốc 1 — Foundation** | Ngày 1–2 | Xong `S0-01` → `S0-05`. Chạy được backend + frontend trống, seed 30 tầng/150 căn + Dev Fixtures, chốt `openapi.yaml`. **Tách 2 nhóm chạy song song.** |
| **Mốc 2 — Core CRUD & Sinh phí** | Ngày 5–6 | Nhóm A xong `A1-01`, `A1-02`, `A2-01`, `A3-01`; Nhóm B xong `B1-01`, `B1-02`, `B2-01`, `B2-03`. Pull `dev` về đồng bộ giữa 2 nhóm. |
| **Mốc 3 — Hoàn thiện luồng** | Ngày 8–9 | Xong toàn bộ task còn lại (`A1-03`, `A2-02`, `A3-02`, `A3-03`, `B1-03`, `B2-02`). Test liên thông từ tạo hộ/xe (Nhóm B) → sinh phí/thu tiền/thống kê (Nhóm A). |
| **Mốc 4 — Cổng Phase 1** | Ngày 10 | Xong `INT-01`. Xanh toàn bộ 11 tiêu chí nghiệm thu, tag release `v1.0-phase1`. |

---

## 2. Dữ liệu giả dùng chung cho Nhóm A (`DevFixtureSeeder` — chỉ bật ở profile `dev`)

Để Nhóm A test ngay sinh phí, gom hóa đơn, thu tiền và đóng góp từ Ngày 2 mà không phải đợi Nhóm B làm xong giao diện nhập liệu, `S0-03` tạo sẵn bộ dữ liệu giả cố định (idempotent) sau ở profile `dev`:
- **3 Hộ gia đình `ACTIVE`:**
  1. Căn `T01-01` (`KIOT`, 50 m²) — Hộ `HO-T0101` (`start_date = 2026-11-01`), 2 nhân khẩu, 1 xe máy (`29A1-11111`).
  2. Căn `T06-01` (`STANDARD`, 65 m²) — Hộ `HO-T0601` (`start_date = 2026-11-01`), 3 nhân khẩu, 2 xe máy + 1 ô tô (`30K-12345`).
  3. Căn `T30-01` (`PENTHOUSE`, 150 m²) — Hộ `HO-T3001` (`start_date = 2026-11-01`), 2 nhân khẩu, 2 ô tô.
- **1 Căn `NOT_HANDED_OVER`** (`T06-02`) và **1 Căn `VACANT`** (`T06-03`) để test điều kiện bỏ qua khi sinh phí.
- **1 Tài khoản `USER` `ACTIVE`** (`cu_dan_test`, liên kết nhân khẩu hộ `HO-T0601`) và **1 Tài khoản `USER` `PENDING`** (`cu_dan_cho_duyet`) để test phân quyền `403` và luồng duyệt.