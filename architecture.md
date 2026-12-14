# ARCHITECTURE: BlueMoon (Phase 1)

## 1. Cấu trúc Monorepo

```text
bluemoon/
├── SPEC.md, ARCHITECTURE.md, AGENTS.md
├── .env.example
├── .gitignore                 # .env, .env.*, !.env.example, target/, node_modules/, dist/, *.pem, *serviceAccount*.json
├── docs/openapi.yaml          # chuẩn API, tạo ở bước sau
├── backend/
│   ├── pom.xml, mvnw, mvnw.cmd, .mvn/
│   └── src/
│       ├── main/java/vn/bluemoon/
│       │   ├── BlueMoonApplication.java
│       │   ├── config/        # properties, clock, scheduling, OpenAPI, kiểm tra biến môi trường
│       │   ├── security/      # SecurityConfig, JWT, filter, rate limit, principal
│       │   ├── common/
│       │   │   ├── dto/       # ApiResponse, PageResponse, ApiErrorResponse
│       │   │   ├── exception/ # exception nghiệp vụ, GlobalExceptionHandler
│       │   │   └── entity/    # BaseEntity
│       │   ├── auth/  user/  apartment/  household/  resident/  vehicle/
│       │   ├── fee/  billing/  contribution/  payment/
│       │   ├── statistics/  audit/
│       │   └── seed/
│       ├── main/resources/
│       │   ├── application.yml, application-dev.yml
│       │   ├── db/migration/V1__init_phase1.sql
│       │   └── seed/building.yml
│       └── test/java/vn/bluemoon/   # cùng cấu trúc module + support/
└── frontend/
    ├── package.json, package-lock.json, vite.config.js, index.html
    └── src/
        ├── main.jsx, App.jsx
        ├── api/               # client.js + mỗi domain một file: authApi.js, billApi.js...
        ├── guards/            # AuthGuard.jsx
        ├── layouts/           # AuthLayout, AdminLayout, UserLayout
        ├── routes/            # index.jsx gộp; tách riêng residenceRoutes.jsx (Nhóm B) và financeRoutes.jsx (Nhóm A)
        ├── components/        # UI dùng chung
        ├── features/<domain>/ # pages/, components/, test đặt cạnh file
        └── utils/             # format tiền, ngày, đọc claim token
```

### 1.1 Module backend
Mỗi domain module chỉ tạo thư mục con khi cần: `controller/`, `service/`, `repository/`, `entity/`, `dto/`.

| Module | Miền (Nhóm 3 + 2) | Sở hữu |
|---|---|---|
| `auth` | Nhóm B | Đăng ký, đăng nhập |
| `user` | Nhóm B | `User`, hồ sơ, đổi mật khẩu, duyệt/khoá/liên kết, tạo `ADMIN` |
| `apartment` | Nhóm B | `Floor`, `Apartment` (+ `ApartmentQueryService` read-only dựng ở Giai đoạn 0) |
| `household` | Nhóm B | `Household` (+ `HouseholdQueryService` read-only dựng ở Giai đoạn 0) |
| `resident` | Nhóm B | `Resident`, `ResidencyChange`, `TemporaryResidence`, `TemporaryAbsence` |
| `vehicle` | Nhóm B | `Vehicle` (+ `VehicleQueryService` read-only dựng ở Giai đoạn 0) |
| `audit` | Nhóm B (dùng chung) | `AuditLog` (`AuditLogService` dựng ở Giai đoạn 0) |
| `fee` | Nhóm A | `FeeType`, `FeeRate` |
| `billing` | Nhóm A | `CollectionPeriod`, `Bill`, `Invoice`, `InvoiceItem`, sinh phí, scheduler, tiện ích theo lô |
| `contribution` | Nhóm A | `ContributionType`, `Contribution`, `ResidentContribution` |
| `payment` | Nhóm A | `Payment`, `PaymentReference`, thu trực tiếp, `mark-paid` |
| `statistics` | Nhóm A | Truy vấn tổng hợp, chỉ đọc |
| `seed` | Nền tảng (GĐ 0) | Dữ liệu khởi tạo 30 tầng/150 căn, đơn giá mặc định, admin đầu tiên |

### 1.2 Ranh giới tầng & Giao tiếp song song 2 nhóm
| Tầng | Được | Cấm |
|---|---|---|
| `Controller` | Nhận DTO, `@Valid`, `@PreAuthorize`, gọi `Service`, trả DTO | Logic nghiệp vụ, `Repository`, `@Transactional`, trả Entity |
| `Service` | Toàn bộ nghiệp vụ, `@Transactional`, kiểm tra sở hữu, khoá, map Entity ↔ DTO | Phụ thuộc `HttpServletRequest` |
| `Repository` | Truy vấn, khai báo khoá | Quyết định nghiệp vụ |

- Quan hệ JPA được tham chiếu Entity của module khác. Muốn đọc hoặc ghi dữ liệu module khác thì gọi `Service` của module đó, không gọi `Repository` của nó.
- **Hỗ trợ làm việc song song (Nhóm A & Nhóm B):** Trong **Giai đoạn 0**, bắt buộc dựng sẵn 3 read-only query service cơ bản là `ApartmentQueryService`, `HouseholdQueryService`, `VehicleQueryService` (cung cấp truy vấn căn hộ, hộ hiệu lực tại mốc chốt ngày 1, phương tiện theo hộ tại mốc chốt) để Nhóm A (tài chính) gọi đọc và kiểm thử ngay mà không phụ thuộc tiến độ CRUD của Nhóm B (cư dân).
- `statistics` là ngoại lệ: có repository truy vấn chỉ đọc riêng trên nhiều bảng.
- `common` không phụ thuộc domain module. Không tạo phụ thuộc vòng giữa các service.
- Thao tác đụng nhiều module do một service chủ trì mở transaction (ví dụ `payment` gọi `billing`).

### 1.3 Mở rộng Phase 2 và 3
Chỉ **thêm** khi tới phase tương ứng, không tạo thư mục rỗng trước:

| Phase | Backend | Frontend | Database |
|---|---|---|---|
| 2 | `sepay`, `notification`, `report`; API cư dân đặt trong domain sẵn có | `features/portal`, `features/notification`, `features/reconciliation` | Migration mới `V2__...` trở đi |
| 3 | `complaint`, `passwordreset`; tuỳ chọn `parking` | Feature tương ứng | Migration mới |

Không sửa migration đã merge vào `dev`; thay đổi schema luôn là file migration mới.

## 2. Tech Stack & Dependency Whitelist

> **Lưu ý chốt phiên bản:** Không ghim trước các số patch chưa kiểm chứng trên registry. Bảng dưới chốt nhánh phiên bản mục tiêu; **ngay sau khi chạy `mvnw` và `npm install` thành công ở Giai đoạn 0**, bắt buộc ghi lại đúng phiên bản thực tế từ `pom.xml` / `package-lock.json` vào bảng này và commit `package-lock.json`. Không tự nâng major khi chưa được duyệt.

**Nền tảng:** Java 21 (LTS), Maven qua Maven Wrapper, MySQL **8.4 LTS**, Node.js ≥ 22 LTS, npm, JavaScript (JSX).

### 2.1 Backend
| Thư viện (artifact) | Phiên bản chốt thực tế / Quản lý phiên bản |
|---|---|
| `spring-boot-starter-parent` | `3.5.16` (nhánh 3.5; lưu ý OSS EOL 06/2026, phù hợp phạm vi đồ án) |
| `spring-boot-starter-web`, `-security`, `-data-jpa`, `-validation` | Theo parent (`3.5.16`) |
| `flyway-core`, `flyway-mysql` | Theo parent (`11.7.2`) |
| `mysql-connector-j` | Theo parent (`9.7.0`) |
| `lombok` | Theo parent (`1.18.46`) |
| `com.github.ben-manes.caffeine:caffeine` (rate limit in-memory) | Theo parent (`3.2.4`) |
| `jjwt-api`, `jjwt-impl`, `jjwt-jackson` | `0.12.7` |
| `springdoc-openapi-starter-webmvc-ui` | `2.8.17` (tương thích Spring Boot 3.5; không dùng nhánh 3.x) |
| `org.apache.poi:poi-ooxml` (xuất Excel `.xlsx` Phase 2) | `5.4.1` |
| `com.github.librepdf:openpdf` (xuất PDF tiếng Việt Phase 2) | `2.0.3` |
| `spring-boot-starter-mail` (gửi OTP quên mật khẩu Phase 3; tắt mặc định qua `MAIL_ENABLED=false`) | Theo parent (`3.5.16`) |
| *Test:* `spring-boot-starter-test`, `spring-security-test`, `spring-boot-testcontainers`, Testcontainers `junit-jupiter` và `mysql` | Theo parent (`spring-boot-starter-test` / `spring-boot-testcontainers` `3.5.16`, `spring-security-test` `6.5.11`, Testcontainers `1.21.4`) |

"Theo parent" nghĩa là không ghi `<version>`. Lombok: không dùng `@Data`, `@ToString`, `@EqualsAndHashCode` trên Entity.

### 2.2 Frontend
Đã chốt số phiên bản chính xác (bỏ tiền tố `^`/`~`) trong `frontend/package.json`, commit `frontend/package-lock.json`, CI dùng `npm ci`. Tương thích cả Node.js `20.18+` và `22 LTS`.

| Package | Phiên bản chốt thực tế | Vai trò |
|---|---|---|
| `react`, `react-dom` | `18.3.1` | Core UI (tương thích nguyên bản với `antd@5` và `recharts@2`) |
| `vite`, `@vitejs/plugin-react` | `6.4.6`, `4.7.0` | Build tool & dev server |
| `react-router-dom` | `6.30.6` | Định tuyến SPA |
| `axios` | `1.22.0` | HTTP client dùng chung trong `src/api/client.js` |
| `antd`, `@ant-design/icons` | `5.29.3`, `5.6.1` | Bộ UI duy nhất cho bảng, form, modal, layout |
| `recharts` | `2.15.4` | Biểu đồ cơ bản cho thống kê và tổng quan |
| `dayjs` | `1.11.23` | Xử lý ngày `YYYY-MM-DD` (đồng bộ với `antd`) |
| *Dev:* `vitest`, `@testing-library/react`, `@testing-library/dom`, `jsdom`, `eslint`, `@eslint/js` | `3.2.7`, `16.3.3`, `10.4.2`, `26.1.0`, `9.39.5`, `9.39.5` | Kiểm thử và lint |

Không dùng Tailwind, Chakra, template dashboard, thư viện state toàn cục. Thêm package phải được duyệt và cập nhật bảng này.

### 2.3 Cấu hình môi trường
`.env.example` (chỉ tên biến, **bí mật để trống**):

```dotenv
SPRING_PROFILES_ACTIVE=
DB_URL=
DB_USERNAME=
DB_PASSWORD=
JWT_SECRET=
BOOTSTRAP_ADMIN_USERNAME=
BOOTSTRAP_ADMIN_PASSWORD=
BOOTSTRAP_ADMIN_FULL_NAME=
BOOTSTRAP_ADMIN_EMAIL=
BOOTSTRAP_ADMIN_PHONE=
APP_CORS_ALLOWED_ORIGINS=
```

| File | Nội dung |
|---|---|
| `application.yml` | Bí mật bắt buộc (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `APP_CORS_ALLOWED_ORIGINS`) chỉ viết dạng `${TEN_BIEN}`, **không có `:mặc-định`**; ngoại lệ duy nhất là 5 biến `BOOTSTRAP_ADMIN_{USERNAME,PASSWORD,FULL_NAME,EMAIL,PHONE}` dưới `app.bootstrap-admin.*` được phép dùng mặc định rỗng `${...:}` để không chặn khởi động khi DB đã có `ADMIN` (vẫn bị `SecretValidator.validateBootstrapAdmin` chặn khi rỗng hoặc còn `${`); `ddl-auto: validate`; `open-in-view: false`; `hibernate.jdbc.time_zone: UTC`; `jackson.deserialization.fail-on-unknown-properties: true`; Flyway bật; Springdoc **tắt**; không đặt profile mặc định là `dev`. Giá trị không bí mật có mặc định: thời hạn JWT, ngưỡng rate limit (`trusted-proxy-cidrs: []`), `app.billing.due-day: 15`, `app.billing.startup-catchup-enabled: true` |
| `application-dev.yml` | Bật `api-docs` và `swagger-ui`; đặt `app.billing.startup-catchup-enabled: false` (tránh tự sinh hóa đơn bù khi dev bật/tắt server liên tục); log phục vụ phát triển (`vn.bluemoon: DEBUG`) nhưng không log tham số SQL nhạy cảm; không chứa bí mật |
| `frontend/.env.example` | Chỉ `VITE_API_BASE_URL=`. Mọi biến `VITE_*` là công khai |

- Properties không bí mật dùng `@Validated` (`AppProperties`); các bí mật khởi động (`DB_*`, `JWT_SECRET`, `APP_CORS_ALLOWED_ORIGINS`) được `StartupSecretCheck` + `SecretValidator` kiểm tra ngay lúc khởi động, **từ chối giá trị rỗng, còn chuỗi `${`, hoặc wildcard `*` trong CORS**.
- `JWT_SECRET`: Base64 của ít nhất 32 byte ngẫu nhiên.
- Biến `BOOTSTRAP_ADMIN_*` không gắn `@NotBlank`/`@Email` trên `AppProperties` và chỉ bắt buộc khi DB chưa có `ADMIN` (được `SecretValidator.validateBootstrapAdmin` kiểm tra khi gọi `UserService.createBootstrapAdmin`). Biến SePay, mail, Firebase chỉ thêm ở phase tương ứng.
- Spring Boot không tự đọc `.env`: người chạy nạp biến qua shell hoặc cấu hình run của IDE.

## 3. Thiết kế Database Phase 1 (MySQL 8)

Một migration `V1__init_phase1.sql`, nội dung thiết kế là khối SQL dưới đây. **Không** tạo `parking_slots`, `parking_assignments`, `bank_transactions`, `notifications`, `complaints`, `password_reset_otps`.

Quy ước: `snake_case`; InnoDB, `utf8mb4`; khoá ngoại mặc định `RESTRICT`, không cascade; enum là `VARCHAR` + `CHECK`; tiền, đơn giá, diện tích, chỉ số là `DECIMAL(15,2)`; thời điểm là `DATETIME(6)` lưu UTC; ngày nghiệp vụ là `DATE` theo `Asia/Ho_Chi_Minh`.

```sql
CREATE TABLE residents (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  household_id BIGINT NOT NULL,
  full_name VARCHAR(150) NOT NULL,
  date_of_birth DATE NOT NULL,
  gender VARCHAR(10) NOT NULL,
  identity_number VARCHAR(30) NULL,
  phone VARCHAR(20) NULL,
  relationship_to_head VARCHAR(50) NOT NULL,
  residence_type VARCHAR(20) NOT NULL,
  status VARCHAR(20) NOT NULL,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_residents_identity (identity_number),
  KEY ix_residents_household (household_id, status),
  KEY ix_residents_name (full_name),
  CHECK (gender IN ('MALE','FEMALE','OTHER')),
  CHECK (residence_type IN ('PERMANENT','TEMPORARY')),
  CHECK (status IN ('ACTIVE','MOVED_OUT','DECEASED','INACTIVE'))
);

CREATE TABLE users (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(50) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  full_name VARCHAR(150) NOT NULL,
  email VARCHAR(254) NOT NULL,
  phone VARCHAR(20) NOT NULL,
  role VARCHAR(10) NOT NULL,
  status VARCHAR(10) NOT NULL,
  token_version INT NOT NULL DEFAULT 0,
  resident_id BIGINT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_users_username (username),
  UNIQUE KEY uk_users_email (email),
  UNIQUE KEY uk_users_resident (resident_id),
  KEY ix_users_role_status (role, status),
  FOREIGN KEY (resident_id) REFERENCES residents(id),
  CHECK (role IN ('ADMIN','USER')),
  CHECK (status IN ('PENDING','ACTIVE','REJECTED','LOCKED'))
);

CREATE TABLE floors (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  number INT NOT NULL,
  type VARCHAR(20) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_floors_number (number),
  CHECK (number BETWEEN 1 AND 30),
  CHECK (type IN ('KIOT','PODIUM','RESIDENTIAL','PENTHOUSE'))
);

CREATE TABLE apartments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  floor_id BIGINT NOT NULL,
  code VARCHAR(20) NOT NULL,
  area DECIMAL(15,2) NOT NULL,
  type VARCHAR(20) NOT NULL,
  status VARCHAR(20) NOT NULL,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_apartments_code (code),
  KEY ix_apartments_floor_status (floor_id, status),
  FOREIGN KEY (floor_id) REFERENCES floors(id),
  CHECK (area > 0),
  CHECK (type IN ('KIOT','STANDARD','PENTHOUSE')),
  CHECK (status IN ('NOT_HANDED_OVER','VACANT','OCCUPIED'))
);

CREATE TABLE households (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  apartment_id BIGINT NOT NULL,
  head_resident_id BIGINT NULL,
  code VARCHAR(30) NOT NULL,
  status VARCHAR(10) NOT NULL,
  start_date DATE NOT NULL,
  end_date DATE NULL,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  active_apartment_id BIGINT GENERATED ALWAYS AS
    (IF(status = 'ACTIVE' AND deleted = FALSE, apartment_id, NULL)) STORED,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_households_code (code),
  UNIQUE KEY uk_households_active (active_apartment_id),
  KEY ix_households_apartment_dates (apartment_id, start_date, end_date),
  FOREIGN KEY (apartment_id) REFERENCES apartments(id),
  CHECK (status IN ('ACTIVE','ENDED')),
  CHECK (end_date IS NULL OR end_date >= start_date),
  CHECK (status <> 'ENDED' OR end_date IS NOT NULL)
);

ALTER TABLE residents
  ADD CONSTRAINT fk_residents_household FOREIGN KEY (household_id) REFERENCES households(id);
-- Bỏ khóa ngoại composite (head_resident_id, id) để không chặn TRANSFER khi hộ cũ đã ENDED;
-- quy tắc "chủ hộ thuộc chính hộ đó" được kiểm tra ở tầng Service kèm khóa dòng Household và Resident.
ALTER TABLE households
  ADD CONSTRAINT fk_households_head FOREIGN KEY (head_resident_id) REFERENCES residents(id);

CREATE TABLE residency_changes (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  resident_id BIGINT NOT NULL,
  from_household_id BIGINT NULL,
  to_household_id BIGINT NULL,
  recorded_by BIGINT NOT NULL,
  type VARCHAR(20) NOT NULL,
  effective_date DATE NOT NULL,
  reason VARCHAR(500) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  KEY ix_changes_resident_date (resident_id, effective_date),
  KEY ix_changes_type_date (type, effective_date),
  FOREIGN KEY (resident_id) REFERENCES residents(id),
  FOREIGN KEY (from_household_id) REFERENCES households(id),
  FOREIGN KEY (to_household_id) REFERENCES households(id),
  FOREIGN KEY (recorded_by) REFERENCES users(id),
  CHECK (type IN ('MOVE_IN','MOVE_OUT','TRANSFER','BIRTH','DEATH','HEAD_CHANGE','CORRECTION'))
);

CREATE TABLE temporary_residences (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  resident_id BIGINT NOT NULL,
  household_id BIGINT NOT NULL,
  from_date DATE NOT NULL,
  to_date DATE NOT NULL,
  permanent_address VARCHAR(500) NOT NULL,
  reason VARCHAR(500) NOT NULL,
  status VARCHAR(10) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  KEY ix_tr_resident_dates (resident_id, from_date, to_date),
  KEY ix_tr_dates (from_date, to_date, status),
  FOREIGN KEY (resident_id) REFERENCES residents(id),
  FOREIGN KEY (household_id) REFERENCES households(id),
  CHECK (to_date >= from_date),
  CHECK (status IN ('ACTIVE','ENDED','CANCELLED'))
);

CREATE TABLE temporary_absences (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  resident_id BIGINT NOT NULL,
  from_date DATE NOT NULL,
  to_date DATE NOT NULL,
  destination VARCHAR(500) NOT NULL,
  reason VARCHAR(500) NOT NULL,
  status VARCHAR(10) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  KEY ix_ta_resident_dates (resident_id, from_date, to_date),
  KEY ix_ta_dates (from_date, to_date, status),
  FOREIGN KEY (resident_id) REFERENCES residents(id),
  CHECK (to_date >= from_date),
  CHECK (status IN ('ACTIVE','ENDED','CANCELLED'))
);

CREATE TABLE vehicles (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  household_id BIGINT NOT NULL,
  plate VARCHAR(20) NOT NULL,
  type VARCHAR(15) NOT NULL,
  registered_from DATE NOT NULL,
  registered_to DATE NULL,
  status VARCHAR(10) NOT NULL,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  active_plate VARCHAR(20) GENERATED ALWAYS AS
    (IF(status = 'ACTIVE' AND deleted = FALSE, plate, NULL)) STORED,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_vehicles_active_plate (active_plate),
  KEY ix_vehicles_household (household_id, status),
  KEY ix_vehicles_cutoff (registered_from, registered_to),
  FOREIGN KEY (household_id) REFERENCES households(id),
  CHECK (type IN ('MOTORBIKE','CAR')),
  CHECK (status IN ('ACTIVE','CANCELLED')),
  CHECK (registered_to IS NULL OR registered_to >= registered_from),
  CHECK (status <> 'CANCELLED' OR registered_to IS NOT NULL)
);

CREATE TABLE fee_types (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(30) NOT NULL,
  name VARCHAR(100) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_fee_types_code (code),
  CHECK (code IN ('SERVICE','MANAGEMENT','PARKING_MOTORBIKE','PARKING_CAR',
                  'ELECTRICITY','WATER','INTERNET'))
);

CREATE TABLE fee_rates (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  fee_type_id BIGINT NOT NULL,
  apartment_type VARCHAR(20) NULL,
  apartment_type_key VARCHAR(20) GENERATED ALWAYS AS (IFNULL(apartment_type, 'ALL')) STORED,
  unit_price DECIMAL(15,2) NOT NULL,
  effective_from DATE NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_fee_rates (fee_type_id, apartment_type_key, effective_from),
  FOREIGN KEY (fee_type_id) REFERENCES fee_types(id),
  CHECK (apartment_type IS NULL OR apartment_type IN ('KIOT','STANDARD','PENTHOUSE')),
  CHECK (unit_price > 0),
  CHECK (DAYOFMONTH(effective_from) = 1)
);

CREATE TABLE collection_periods (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  year SMALLINT NOT NULL,
  month TINYINT NOT NULL,
  due_date DATE NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_periods (year, month),
  CHECK (month BETWEEN 1 AND 12),
  CHECK (year BETWEEN 2000 AND 2100)
);

CREATE TABLE bills (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  household_id BIGINT NOT NULL,
  apartment_id BIGINT NOT NULL,
  collection_period_id BIGINT NOT NULL,
  fee_type_id BIGINT NOT NULL,
  fee_rate_id BIGINT NULL,
  amount DECIMAL(15,2) NOT NULL,
  status VARCHAR(10) NOT NULL,
  due_date DATE NOT NULL,
  apartment_code VARCHAR(20) NOT NULL,
  unit_price DECIMAL(15,2) NULL,
  area DECIMAL(15,2) NULL,
  vehicle_count INT NULL,
  vehicle_plates TEXT NULL,
  usage_quantity DECIMAL(15,2) NULL,
  provider_notice_code VARCHAR(100) NULL,
  payment_reference_code VARCHAR(32) NULL,
  qr_code_url VARCHAR(1000) NULL,
  cancel_reason VARCHAR(500) NULL,
  cancelled_at DATETIME(6) NULL,
  active_marker TINYINT GENERATED ALWAYS AS (IF(status = 'CANCELLED', NULL, 1)) STORED,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_bills_active (apartment_id, collection_period_id, fee_type_id, active_marker),
  UNIQUE KEY uk_bills_reference (payment_reference_code),
  KEY ix_bills_household_status (household_id, status),
  KEY ix_bills_period_status (collection_period_id, status),
  KEY ix_bills_status_due (status, due_date),
  FOREIGN KEY (household_id) REFERENCES households(id),
  FOREIGN KEY (apartment_id) REFERENCES apartments(id),
  FOREIGN KEY (collection_period_id) REFERENCES collection_periods(id),
  FOREIGN KEY (fee_type_id) REFERENCES fee_types(id),
  FOREIGN KEY (fee_rate_id) REFERENCES fee_rates(id),
  CHECK (amount > 0),
  CHECK (status IN ('UNPAID','PAID','CANCELLED')),
  CHECK (status <> 'CANCELLED' OR (cancel_reason IS NOT NULL AND cancelled_at IS NOT NULL))
);

CREATE TABLE invoices (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  household_id BIGINT NOT NULL,
  apartment_id BIGINT NOT NULL,
  number VARCHAR(40) NOT NULL,
  total_amount DECIMAL(15,2) NOT NULL,
  status VARCHAR(10) NOT NULL,
  due_date DATE NOT NULL,
  apartment_code VARCHAR(20) NOT NULL,
  head_name VARCHAR(150) NOT NULL,
  payment_reference_code VARCHAR(32) NULL,
  qr_code_url VARCHAR(1000) NULL,
  cancel_reason VARCHAR(500) NULL,
  cancelled_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_invoices_number (number),
  UNIQUE KEY uk_invoices_reference (payment_reference_code),
  KEY ix_invoices_household_status (household_id, status),
  FOREIGN KEY (household_id) REFERENCES households(id),
  FOREIGN KEY (apartment_id) REFERENCES apartments(id),
  CHECK (total_amount > 0),
  CHECK (status IN ('UNPAID','PAID','CANCELLED')),
  CHECK (status <> 'CANCELLED' OR (cancel_reason IS NOT NULL AND cancelled_at IS NOT NULL))
);

CREATE TABLE invoice_items (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  invoice_id BIGINT NOT NULL,
  bill_id BIGINT NOT NULL,
  fee_type_code VARCHAR(30) NOT NULL,
  amount DECIMAL(15,2) NOT NULL,
  unit_price DECIMAL(15,2) NULL,
  area DECIMAL(15,2) NULL,
  vehicle_count INT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  active_bill_id BIGINT GENERATED ALWAYS AS (IF(active = TRUE, bill_id, NULL)) STORED,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_invoice_items_pair (invoice_id, bill_id),
  UNIQUE KEY uk_invoice_items_active_bill (active_bill_id),
  FOREIGN KEY (invoice_id) REFERENCES invoices(id),
  FOREIGN KEY (bill_id) REFERENCES bills(id),
  CHECK (amount > 0)
);

CREATE TABLE contribution_types (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(150) NOT NULL,
  description VARCHAR(1000) NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_contribution_types_name (name)
);

CREATE TABLE contributions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  contribution_type_id BIGINT NOT NULL,
  title VARCHAR(200) NOT NULL,
  start_date DATE NOT NULL,
  end_date DATE NOT NULL,
  target_amount DECIMAL(15,2) NULL,
  current_amount DECIMAL(15,2) NOT NULL DEFAULT 0,
  status VARCHAR(10) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  KEY ix_contributions_status_dates (status, start_date, end_date),
  FOREIGN KEY (contribution_type_id) REFERENCES contribution_types(id),
  CHECK (end_date >= start_date),
  CHECK (target_amount IS NULL OR target_amount > 0),
  CHECK (current_amount >= 0),
  CHECK (status IN ('ACTIVE','CLOSED','CANCELLED'))
);

CREATE TABLE resident_contributions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  contribution_id BIGINT NOT NULL,
  household_id BIGINT NOT NULL,
  resident_id BIGINT NULL,
  amount DECIMAL(15,2) NOT NULL,
  payer_name VARCHAR(150) NOT NULL,
  status VARCHAR(10) NOT NULL,
  payment_reference_code VARCHAR(32) NULL,
  qr_code_url VARCHAR(1000) NULL,
  idempotency_key VARCHAR(64) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_rc_reference (payment_reference_code),
  UNIQUE KEY uk_rc_idempotency (idempotency_key),
  KEY ix_rc_contribution_status (contribution_id, status),
  KEY ix_rc_household (household_id),
  FOREIGN KEY (contribution_id) REFERENCES contributions(id),
  FOREIGN KEY (household_id) REFERENCES households(id),
  FOREIGN KEY (resident_id) REFERENCES residents(id),
  CHECK (amount > 0),
  CHECK (status IN ('PENDING','PAID','CANCELLED'))
);

CREATE TABLE payments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  invoice_id BIGINT NULL,
  bill_id BIGINT NULL,
  resident_contribution_id BIGINT NULL,
  collected_by BIGINT NULL,
  amount DECIMAL(15,2) NOT NULL,
  method VARCHAR(20) NOT NULL,
  payer_name VARCHAR(150) NOT NULL,
  paid_at DATETIME(6) NOT NULL,
  note VARCHAR(500) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_payments_invoice (invoice_id),
  UNIQUE KEY uk_payments_bill (bill_id),
  UNIQUE KEY uk_payments_rc (resident_contribution_id),
  KEY ix_payments_paid_at (paid_at),
  FOREIGN KEY (invoice_id) REFERENCES invoices(id),
  FOREIGN KEY (bill_id) REFERENCES bills(id),
  FOREIGN KEY (resident_contribution_id) REFERENCES resident_contributions(id),
  FOREIGN KEY (collected_by) REFERENCES users(id),
  CONSTRAINT ck_payments_one_target CHECK (
    (invoice_id IS NOT NULL) + (bill_id IS NOT NULL)
    + (resident_contribution_id IS NOT NULL) = 1),
  CHECK (amount > 0),
  CHECK (method IN ('CASH','BANK_TRANSFER'))
);

CREATE TABLE payment_references (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(32) NOT NULL,
  invoice_id BIGINT NULL,
  bill_id BIGINT NULL,
  resident_contribution_id BIGINT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_refs_code (code),
  UNIQUE KEY uk_refs_invoice (invoice_id),
  UNIQUE KEY uk_refs_bill (bill_id),
  UNIQUE KEY uk_refs_rc (resident_contribution_id),
  FOREIGN KEY (invoice_id) REFERENCES invoices(id),
  FOREIGN KEY (bill_id) REFERENCES bills(id),
  FOREIGN KEY (resident_contribution_id) REFERENCES resident_contributions(id),
  CONSTRAINT ck_refs_one_target CHECK (
    (invoice_id IS NOT NULL) + (bill_id IS NOT NULL)
    + (resident_contribution_id IS NOT NULL) = 1),
  CHECK (code LIKE 'RF%')
);

CREATE TABLE audit_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  actor_user_id BIGINT NULL,
  action VARCHAR(60) NOT NULL,
  entity_type VARCHAR(60) NOT NULL,
  entity_id BIGINT NULL,
  detail JSON NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  KEY ix_audit_entity (entity_type, entity_id),
  KEY ix_audit_actor_time (actor_user_id, created_at),
  KEY ix_audit_time (created_at),
  FOREIGN KEY (actor_user_id) REFERENCES users(id)
);
```

### 3.1 Quy tắc đi kèm schema
- **Generated column:** Entity map `insertable = false, updatable = false` hoặc không map.
- **Thống nhất `amount > 0`:** Mọi `Bill` (kể cả nhập tiện ích điện/nước/internet), `Invoice`, `InvoiceItem`, `Payment` bắt buộc số tiền dương (`> 0`). Khi nhập tiện ích theo lô, nếu dòng nào có số tiền `<= 0` thì báo lỗi validation (không tạo `Bill` 0 đồng).
- **Mã `RF...`:** chỉ `PaymentReferenceService` sinh (`RF` + chuỗi ngẫu nhiên in hoa và số). Ghi `payment_references` và cột `payment_reference_code` của đối tượng trong cùng transaction; mã không đổi. Phase 1 cấp cho `Invoice` khi tạo; cột `qr_code_url` để `NULL` tới Phase 2.
- **Huỷ `Invoice`:** đặt mọi item `active = false` cùng transaction, giữ dòng.
- **Soft delete:** `code`, `name`, số giấy tờ đã dùng vẫn bị giữ chỗ; muốn dùng lại thì khôi phục bản ghi.
- **Tạo hộ & chủ hộ:** tạo hộ (chủ hộ `NULL`) → tạo nhân khẩu → gán chủ hộ trong cùng một transaction. Hộ `ACTIVE` đã lưu xong bắt buộc có chủ hộ. Quy tắc "chủ hộ phải là nhân khẩu thuộc chính hộ đó" kiểm tra ở tầng Service kèm khoá dòng `Household` và `Resident`.
- DB không thể hiện được, Service phải kiểm tra: khoảng đơn giá; không đổi giá gửi xe (70.000 và 1.200.000) và không đặt giá riêng theo loại căn cho phí xe; loại căn khớp loại tầng; chủ hộ thuộc chính hộ đó; hộ, căn, `Bill` trong cùng `Invoice` nhất quán; không chồng thời gian; số tiền `Payment` bằng số phải trả; `Bill` trong `Invoice` không trả lẻ.
- Phase 2 thêm `bank_transactions`, `payments.bank_transaction_id` và giá trị `SEPAY` bằng migration mới.

### 3.2 Khoá và transaction
| Thao tác | Khoá (`PESSIMISTIC_WRITE`) |
|---|---|
| Sinh phí, nhập tiện ích | Dòng `collection_periods` |
| Tạo `Invoice` | Các `Bill`, theo ID tăng dần |
| Thu hoặc huỷ `Invoice` | `Invoice` → các `Bill` theo ID |
| Thu hoặc huỷ `Bill` lẻ | `Bill`; kiểm tra item active sau khi khoá |
| Ghi nhận, `setPaid`, đóng đợt đóng góp | `Contribution` → `ResidentContribution` |
| Tạo/kết thúc hộ, đổi chủ hộ | `Apartment` → `Household` → `Resident` (theo ID tăng dần) |
| Đăng ký/huỷ xe | `Household` |
| Tạm trú, tạm vắng, biến động | `Resident`, theo ID tăng dần nếu nhiều người |
| Khoá tài khoản `ADMIN` | Các `ADMIN` đang `ACTIVE`, theo ID |

Giữ đúng thứ tự khoá để tránh deadlock. Các transaction kiểm tra sau khi khoá dùng `READ_COMMITTED` để không đọc snapshot cũ của `REPEATABLE READ`.

## 4. Bảo mật & Xử lý lỗi

### 4.1 Chuỗi filter

```text
Request
  → CorsFilter                 chỉ origin trong cấu hình
  → RateLimitFilter            login/register theo IP → 429
  → JwtAuthenticationFilter    chữ ký, hạn → đọc User từ DB → ACTIVE + tokenVersion → 401
  → AuthorizationFilter        requestMatchers → 401 / 403
  → Controller @PreAuthorize   lớp thứ hai → 403
  → Service                    kiểm tra sở hữu → 404
```

- `RateLimitFilter` giới hạn tổng theo IP. Bộ đếm 5 lần đăng nhập sai theo username + IP nằm ở `LoginAttemptService` (package `security`) do `auth` gọi, nên filter không phải đọc body.
- Bộ đếm dùng Caffeine có hết hạn và `maximumSize`.
- `JwtAuthenticationFilter` bỏ qua các endpoint ẩn danh. Principal là `AuthPrincipal(userId, role)` lấy từ DB.
- Hai filter tự viết phải tắt đăng ký tự động của servlet container (`FilterRegistrationBean`, `enabled = false`) để không chạy hai lần.
- Session `STATELESS`; tắt CSRF vì token chỉ đi qua header, không dùng cookie; tắt form login, HTTP Basic.

### 4.2 Thứ tự `requestMatchers`

| Thứ tự | Matcher | Quy tắc |
|---|---|---|
| 0 | `DispatcherType.ERROR` | `permitAll` (chỉ cho error dispatch nội bộ) |
| 1 | `POST /api/auth/register`, `POST /api/auth/login` | `permitAll` |
| 2 | `/api/admin/**` | `hasRole("ADMIN")` |
| 3 | `/api/fee-units/**`, `/api/utility-bills/**` | `hasRole("ADMIN")` |
| 4 | `GET`, `PUT /api/me`; `PUT /api/me/password` | `hasAnyRole("USER","ADMIN")` |
| 5 | Chỉ khi profile `dev`: `GET /v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html` | `permitAll` |
| 6 | `anyRequest()` | `denyAll` |

- **Quy ước đường dẫn:** mọi API quản trị nằm dưới `/api/admin/**`, trừ hai tiền tố ở dòng 3. Mọi thao tác SEC-05 khác (`mark-paid`, huỷ hoá đơn, đợt thu, đợt đóng góp, loại quỹ, tạo `ADMIN`) đều thuộc `/api/admin/**`.
- Mỗi controller quản trị có `@PreAuthorize("hasRole('ADMIN')")`.
- Endpoint ẩn danh của Phase 2, 3 chỉ được thêm khi làm phase đó.
- Phase 1 chưa có API cho `USER` xem dữ liệu căn hộ.

### 4.3 Đối chiếu SEC

| SEC | Hiện thực |
|---|---|
| 01 | `@EnableMethodSecurity` ở `SecurityConfig` |
| 02, 03 | Bảng 4.2, khai báo đúng method và path |
| 04 | `JwtAuthenticationFilter`; tăng `token_version` cùng transaction khi đổi mật khẩu hoặc khoá (reset: Phase 3) |
| 05 | Matcher dòng 2, 3 + `@PreAuthorize` |
| 06 | BCrypt; response DTO không có hash; CORS từ cấu hình; header `Authorization` |
| 07 | `RateLimitFilter` + `LoginAttemptService`; không tin `X-Forwarded-For` khi chưa cấu hình proxy tin cậy |
| 08 | Springdoc tắt ở `application.yml`, bật ở `application-dev.yml`; matcher dòng 5 theo profile |

DTO đầu vào bật chế độ từ chối trường lạ (`400`). Frontend lưu token trong `sessionStorage`, chỉ truy cập qua một module; không dùng `dangerouslySetInnerHTML`. `AuthGuard` kiểm tra token, hạn và role. `api/client.js` gặp `401` thì xoá token và về đăng nhập, không log request.

### 4.4 Cấu trúc response (Java `record`)

| Kiểu | Trường |
|---|---|
| `ApiResponse<T>` | `boolean success` (true), `T data`, `String message` |
| `PageResponse<T>` | `List<T> items`, `int page` (từ 0), `int size` (tối đa 100), `long totalItems`, `int totalPages` |
| `ApiErrorResponse` | `boolean success` (false), `ErrorBody error { String code, String message, Map<String,String> fields }`, `Instant timestamp` |

Danh sách trả `ApiResponse<PageResponse<T>>`. Trường tiền serialize thành số JSON từ `BigDecimal`; frontend chỉ hiển thị, không tự tính số phải thu.

### 4.5 Exception → HTTP

| Exception | HTTP | `code` |
|---|---|---|
| `MethodArgumentNotValidException`, `ConstraintViolationException`, JSON sai hoặc trường lạ, sai kiểu tham số, `BusinessRuleException` | 400 | `VALIDATION_ERROR`, `BAD_REQUEST`, `BUSINESS_RULE` |
| `AuthenticationException`, token không hợp lệ | 401 | `UNAUTHORIZED` |
| `AccessDeniedException` (gồm `@PreAuthorize`) | 403 | `FORBIDDEN` |
| `ResourceNotFoundException` (gồm không thuộc sở hữu), không có route | 404 | `NOT_FOUND` |
| `ConflictException`, vi phạm `UNIQUE` (MySQL 1062), lỗi lấy khoá hoặc deadlock | 409 | `CONFLICT` |
| `RateLimitExceededException` | 429 | `RATE_LIMITED` |
| `Exception` còn lại, gồm `DataIntegrityViolationException` không phải trùng khoá | 500 | `INTERNAL_ERROR` |

- Chỉ vi phạm trùng khoá (MySQL error 1062) mới thành `409`; không đổi mọi lỗi toàn vẹn thành `409`.
- Lỗi phát sinh trong filter không đi qua `GlobalExceptionHandler`: `AuthenticationEntryPoint`, `AccessDeniedHandler` và `RateLimitFilter` dùng chung một writer để trả `ApiErrorResponse`.
- Handler phải khai báo riêng `AccessDeniedException` để không rơi xuống `500`. Lỗi `405`, `415` của framework giữ nguyên status.
- `500` trả thông báo chung; chi tiết chỉ ghi log server, không kèm dữ liệu nhạy cảm.

## 5. Seed & Scheduler

### 5.1 Seed
`seed/building.yml` (không chứa bí mật) gồm:

| Mục | Nội dung |
|---|---|
| Tầng | 1: `KIOT`; 2–5: `PODIUM`; 6–29: `RESIDENTIAL`; 30: `PENTHOUSE` |
| Mẫu căn | Tầng 1: 4 × 50; tầng 6–29: vị trí 01–02: 65, 03–04: 75, 05–06: 90; tầng 30: 2 × 150 |
| Mã căn | `T{tầng 2 chữ số}-{thứ tự 2 chữ số}`, ví dụ `T06-01` |
| Trạng thái đầu | `VACANT` |
| Loại phí | 7 mã trong `fee_types` |
| Đơn giá | Với mỗi loại căn: `SERVICE` 10.000, `MANAGEMENT` 7.000. `PARKING_MOTORBIKE` 70.000 và `PARKING_CAR` 1.200.000 áp dụng chung |
| `effective-from` | Một ngày **cố định** (đề xuất `2026-12-01`), không tính theo ngày chạy |

| Thứ tự | Seeder | Khoá nhận biết đã có |
|---|---|---|
| 1 | Tầng, căn | `floors.number`, `apartments.code` (kể cả đã xoá mềm) |
| 2 | Loại phí, đơn giá | `code`; (loại phí, loại căn, `effective_from`) |
| 3 | `ADMIN` đầu tiên | Đã tồn tại bất kỳ `ADMIN` nào |

- Chỉ insert bản ghi thiếu, **không update, không delete**. Mỗi seeder chạy trong transaction; lỗi thì dừng khởi động.
- Cấu hình được validate trước khi ghi: 30 tầng, 150 căn.
- Admin đầu tiên: đọc `BOOTSTRAP_ADMIN_*`, băm BCrypt, `ADMIN` + `ACTIVE`. Không log mật khẩu. Chưa có admin mà thiếu biến thì dừng. Đã có admin thì bỏ qua, không reset mật khẩu.
- Dữ liệu cư dân/hộ/xe giả cho phát triển nằm ở seeder riêng chỉ bật ở `dev`, không thuộc seed chính; nội dung chốt khi chia task.

### 5.2 Sinh phí
```text
Scheduler (ngày 1, 00:05, Asia/Ho_Chi_Minh) ─────────┐
Chạy bù khi khởi động (nếu bật & chưa có kỳ tháng) ──┼─► BillingGenerationService.generate(year, month, dueDate, actor)
Admin "Tạo đợt thu tháng MM/YYYY" ───────────────────┘        └─► kết quả: created, skipped, errors
```

1. Lớp điều phối (không transaction) gọi phương thức `@Transactional`. Nếu thua cuộc đua tạo `CollectionPeriod`, rollback rồi thử lại, tối đa 3 lần.
2. Trong transaction: kiểm tra đơn giá hiệu lực → lấy/tạo kỳ → khoá dòng kỳ → đọc dữ liệu tại ngày 1 (qua `ApartmentQueryService`, `HouseholdQueryService`, `VehicleQueryService`) → tạo khoản còn thiếu kèm snapshot → ghi `AuditLog`.
3. Mốc chốt (ngày `D` = ngày 1 của kỳ): hộ chưa xoá có `start_date ≤ D` và (`end_date` trống hoặc `≥ D`); xe chưa xoá có `registered_from ≤ D` và (`registered_to` trống hoặc `≥ D`). Căn `NOT_HANDED_OVER` bị bỏ qua. Không lọc theo `status` hiện tại của hộ hay xe.
4. Đơn giá: bản mới nhất có `effective_from ≤ D`; ưu tiên giá đúng loại căn rồi tới giá chung.
5. `DECIMAL`, làm tròn đến đồng `HALF_UP` theo từng `Bill`. Không tạo khoản phí xe khi số xe bằng 0; mọi `Bill` phát sinh phải có `amount > 0`.
6. Đã có `Bill` chưa huỷ thì tính `skipped`. Khi Admin chủ động bấm chạy lại kỳ, `Bill` đã huỷ có thể được tạo lại nếu còn thiếu.

- Hạn nộp tự động: ngày cấu hình `app.billing.due-day` (mặc định 15, giới hạn 1–28). Nút thủ công nhận `dueDate`; kỳ đã tồn tại thì giữ hạn cũ.
- **Chạy bù khi khởi động:** Điều khiển qua cờ `app.billing.startup-catchup-enabled` (mặc định `true`, đặt `false` ở `dev` khi demo tạo tay). Chỉ chạy khi tháng hiện tại không sớm hơn `effective-from` của seed **VÀ `collection_periods` của tháng hiện tại chưa tồn tại** — tuyệt đối không chạy lại trên kỳ đã có để không tự tạo lại các `Bill` mà Admin đã chủ động huỷ.
- Scheduler hoặc chạy bù gặp lỗi: rollback, ghi log và `AuditLog` ở transaction riêng, không làm sập ứng dụng.
- Thời gian lấy từ bean `Clock` để test được.

## 6. Chiến lược kiểm thử

| Lớp | Công cụ | Quy tắc |
|---|---|---|
| Unit | JUnit 5 | Công thức phí, làm tròn, mốc chốt; dùng `Clock` cố định |
| Integration | `@SpringBootTest` + `MockMvc` + Testcontainers `mysql:8.4` | Chạy Flyway thật. **Cấm H2** vì cần generated column, `CHECK`, khoá dòng. Mặc định dùng Testcontainers (CI và máy có Docker); máy thành viên không chạy Docker được phép override qua profile `test-local` trỏ tới schema MySQL 8.4 local (`bluemoon_test`) qua biến môi trường `TEST_DB_*` |
| Concurrency | `ExecutorService` + `CountDownLatch` | Test **không** bọc `@Transactional`; mỗi luồng dùng transaction riêng; có timeout; dọn dữ liệu sau test |
| Frontend | Vitest + Testing Library | `AuthGuard`, client xử lý `401` |

Secret test được sinh hoặc cấp qua cấu hình test lúc chạy, không dùng secret thật. Lệnh xác nhận: `cd backend && ./mvnw verify`; `cd frontend && npm ci && npm run lint && npm test -- --run && npm run build`.

| # | Tiêu chí `SPEC.md` | Test class | Cách kiểm chứng |
|---|---|---|---|
| 1 | `401` / `403` | `SecurityAccessIT` | Dùng JWT thật. Duyệt mọi mapping quản trị: không token → 401, `USER` → 403. Kiểm tra mọi controller quản trị có `@PreAuthorize`; gọi trực tiếp bean với `USER` bị từ chối |
| 2 | Đăng ký gửi `role` | `RegistrationSecurityIT` | `400`, không có dòng `User` mới; đăng ký hợp lệ ra `USER`, `PENDING` |
| 3 | Sinh phí không trùng | `BillingGenerationIT` | Chạy hai lần; chạy đồng thời đường scheduler và API từ lúc chưa có kỳ; xác nhận startup catch-up không tạo lại `Bill` đã huỷ khi kỳ đã tồn tại |
| 4 | Snapshot | `BillSnapshotIT` | Đổi giá, diện tích, xe rồi đọc lại; mọi trường snapshot của `Bill`, `InvoiceItem` không đổi |
| 5 | `mark-paid` và rollback | `InvoicePaymentIT` | Mọi `Bill` con `PAID`; dùng spy bean gây lỗi giữa chừng, đọc DB thấy không có thay đổi |
| 6 | Thu đồng thời | `PaymentConcurrencyIT` | Hai request: một thành công, một `409`, đúng một `Payment`. Thêm ca thu `Bill` lẻ đồng thời với gom hoá đơn |
| 7 | Cộng quỹ đúng một lần | `ContributionPaymentIT` | Cùng `idempotencyKey` và `setPaid` lặp, tuần tự và đồng thời; `current_amount` = tổng `PAID`. Fixture có ID `Contribution` khác ID `ResidentContribution` |
| 8 | Không đóng góp ≠ nợ | `StatisticsIT` | Tạo đợt đóng góp: số `Bill` và công nợ không đổi |
| 9 | Token cũ và rate limit | `TokenRevocationIT`, `RateLimitIT` | Đổi mật khẩu, khoá rồi mở khoá: token cũ `401`; vượt ngưỡng login và register → `429` |
| 10 | Quyền tạo/khoá `ADMIN` | `AdminAccountIT` | `USER` → 403; khoá chính mình và admin cuối bị từ chối; hai admin khoá nhau đồng thời vẫn còn ít nhất một `ACTIVE` |
| 11 | Seed | `SeedIT` | 30 tầng, 150 căn, đúng phân bố diện tích; chạy seeder lần hai không thêm, không ghi đè bản ghi đã sửa |

Ngoài 11 tiêu chí, có `SchemaConstraintIT` thử trực tiếp từng generated column + `UNIQUE`, `CHECK` của `payments`/`payment_references`, `amount > 0`, và kịch bản `TRANSFER` cư dân từng là chủ hộ của hộ `ENDED`.