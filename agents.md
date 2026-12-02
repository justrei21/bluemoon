# AGENTS.md — Quy tắc BẮT BUỘC cho AI & Team BlueMoon

> Đọc toàn bộ file này trước khi lập kế hoạch hoặc viết bất kỳ dòng code nào.

## 1. Thứ tự nguồn chuẩn & Phạm vi
- Thứ tự ưu tiên khi có mâu thuẫn: **`SPEC.md` → `ARCHITECTURE.md` → `docs/openapi.yaml` → `TASKS.md`**.
- **CẤM** copy code, cấu hình, khóa bí mật hay asset từ project mẫu sang repo này.
- **CẤM** tự ý thêm tính năng, bảng DB, nút bấm hay trang chờ của Phase 2/3 khi đang làm Phase 1 (`ParkingSlot`, SePay, Notification, Complaint, OTP, Firebase, Excel/PDF).
- **CẤM** cài thêm thư viện ngoài Dependency Whitelist trong `ARCHITECTURE.md` (không kéo thêm Redis, Tailwind, Chakra, template dashboard, thư viện state toàn cục).
- **CẤM** dùng H2 cho Integration Test; bắt buộc dùng MySQL 8.4 (Testcontainers hoặc profile `test-local`).

## 2. Luật Bảo mật (Zero Tolerance)
- **BẮT BUỘC** bật `@EnableMethodSecurity` trên `SecurityConfig`.
- **BẮT BUỘC** bảo vệ **2 lớp** cho mọi API quản trị: `SecurityFilterChain` (`/api/admin/**`, `/api/fee-units/**`, `/api/utility-bills/**`) **VÀ** `@PreAuthorize("hasRole('ADMIN')")` trên từng Controller quản trị.
- **BẮT BUỘC** đặt đúng thứ tự `requestMatchers`: `DispatcherType.ERROR` → ngoại lệ ẩn danh (`POST /api/auth/register`, `POST /api/auth/login`) → luật `ADMIN` → luật `USER` (`/api/me`) → Swagger (chỉ ở profile `dev`) → `anyRequest().denyAll()`.
- **CẤM** dùng `permitAll()` cho `/api/contributions/**`, `/api/contribution-types/**`, `/api/parking-rentals/**` hoặc bất kỳ API nghiệp vụ nào.
- **BẮT BUỘC** tắt đăng ký tự động của servlet container (`FilterRegistrationBean.setEnabled(false)`) cho mọi custom filter (`RateLimitFilter`, `JwtAuthenticationFilter`).
- **BẮT BUỘC** lấy danh tính người gọi từ `SecurityContextHolder` (`AuthPrincipal`). **CẤM** tin `userId`, `residentId`, `role`, `status` gửi từ request body/param để xác định người gọi hay quyền.
- **BẮT BUỘC** kiểm tra `status = ACTIVE` và `tokenVersion` trong DB ở `JwtAuthenticationFilter`; tăng `tokenVersion` trong cùng transaction khi đổi mật khẩu hoặc khoá tài khoản.
- **BẮT BUỘC** dùng DTO whitelist riêng cho đăng ký, tạo `ADMIN`, đổi mật khẩu và bật chế độ từ chối trường lạ (`400`); không cho tự khoá mình hoặc khoá `ADMIN` đang `ACTIVE` cuối cùng.
- **CẤM** hardcode mật khẩu DB, JWT secret, thông tin `BOOTSTRAP_ADMIN_*` hay đặt giá trị mặc định cho bí mật trong `application.yml`. Mọi bí mật đọc từ biến môi trường và bị từ chối khi khởi động nếu rỗng hoặc còn `${`.
  - *Ngoại lệ duy nhất:* 5 biến `BOOTSTRAP_ADMIN_*` được phép dùng mặc định rỗng `${...:}` trong `application.yml` để không chặn khởi động khi DB đã có `ADMIN`, và bắt buộc qua `SecretValidator.validateBootstrapAdmin` chặn khi DB chưa có `ADMIN`.
- **CẤM** trả mật khẩu, hash, OTP hoặc stack trace trong response/log. Ở Frontend, **CẤM** dùng `console.log` in token, header `Authorization`, mật khẩu; `AuthGuard` phải kiểm tra cả token, hạn dùng và `role`.

## 3. Luật Dữ liệu, Nghiệp vụ & Transaction
- **BẮT BUỘC** dùng `BigDecimal` (Java) và `DECIMAL(15,2)` (MySQL) cho mọi trường tiền, đơn giá, diện tích, chỉ số; làm tròn đến đồng `HALF_UP`. **CẤM** `Double`, `float`, và **CẤM** dùng `Long` cho tiền.
- **BẮT BUỘC** giữ `amount > 0` cho `Bill`, `Invoice`, `InvoiceItem`, `Payment`, `ResidentContribution` (không tạo `Bill` 0 đồng).
- **BẮT BUỘC** tuân thủ công thức phí chuẩn đề: Phí dịch vụ `2.500–16.500 đ/m²`, Phí quản lý `≥ 7.000 đ/m²`, Xe máy `70.000 đ/xe/tháng`, Ô tô `1.200.000 đ/xe/tháng`. **CẤM** tính phí gửi xe theo giờ × số ngày; **CẤM** tự chuyển căn sang `RENT` hay tính "phí thuê theo m²" khi thêm cư dân.
- **BẮT BUỘC** giữ đúng thứ tự khoá `PESSIMISTIC_WRITE` và `Isolation.READ_COMMITTED` theo Mục 3.2 `ARCHITECTURE.md` để tránh deadlock và phantom/stale read.
- **BẮT BUỘC** chạy `mark-paid` trên `Invoice` trong `@Transactional`: tạo `Payment`, cập nhật `Invoice` và **toàn bộ `Bill` con** sang `PAID`; trả `409` nếu đã trả.
- **BẮT BUỘC** tìm đợt đóng góp bằng `residentContribution.getContribution().getId()` (tuyệt đối không dùng ID của `ResidentContribution`); cập nhật `PAID` và cộng `currentAmount` đúng một lần trong cùng transaction.
- **BẮT BUỘC** tách bạch `paymentReferenceCode` (`RF...`, cấp qua `PaymentReferenceService`) và `qrCodeUrl` (`NULL` ở Phase 1). **CẤM** gán URL ảnh QR vào `paymentReferenceCode`.
- **BẮT BUỘC** lưu đầy đủ snapshot vào `Bill`, `Invoice`, `InvoiceItem` để thay đổi đơn giá/diện tích/xe không làm sai lịch sử cũ; áp dụng soft delete cho dữ liệu lõi đã phát sinh giao dịch và ghi `AuditLog` cho thao tác quản trị quan trọng.
- **CẤM** chỉnh sửa file Flyway migration đã merge vào `dev` (`V1__init_phase1.sql`); mọi thay đổi schema phải tạo file `V2__...` mới.
- **BẮT BUỘC** chỉ chạy bù sinh phí khi khởi động nếu `app.billing.startup-catchup-enabled=true` **VÀ** kỳ tháng hiện tại chưa tồn tại trong `collection_periods`.

## 4. Ranh giới Kiến trúc & Chất lượng Code
- **Controller:** chỉ nhận DTO (`@Valid`), gắn `@PreAuthorize`, gọi `Service`, trả `ApiResponse`/`PageResponse`. **CẤM** đặt logic nghiệp vụ, gọi `Repository`, đặt `@Transactional` hay trả JPA Entity trực tiếp.
- **Service:** chứa toàn bộ nghiệp vụ, `@Transactional`, kiểm tra sở hữu, khoá dòng, kiểm tra "chủ hộ thuộc chính hộ đó", map Entity ↔ DTO. **CẤM** phụ thuộc `HttpServletRequest`; **CẤM** gọi `Repository` của module khác (trừ `statistics`).
- **Entity:** **CẤM** dùng `@Data`, `@ToString`, `@EqualsAndHashCode` của Lombok; map generated column bằng `insertable = false, updatable = false` (hoặc không map).
- **Giới hạn độ dài file:** giữ mọi file code dưới **300–400 dòng**. Nếu file bắt đầu vượt ngưỡng, dừng thêm tính năng và refactor tách helper/sub-component trước.
- **Frontend:** chỉ dùng `antd` làm bộ UI; mọi lời gọi API đi qua `src/api/` và phải khớp 100% `docs/openapi.yaml`; **CẤM** gọi `fetch`/`axios` trực tiếp trong page/component; **CẤM** gọi endpoint không có trong contract; **CẤM** dùng `dangerouslySetInnerHTML`.

## 5. Luật Làm việc Song song (File Ownership — Nhóm 3 + 2)
- Chỉ tách nhánh tính năng sau khi **Giai đoạn 0** (Foundation + Read-only Query Services) đã merge xanh vào `dev`.
- **Nhóm A (3 người — Tài chính):** sở hữu BE `fee`, `billing`, `contribution`, `payment`, `statistics`; FE `features/{fee,billing,contribution,payment,statistics}`, `src/routes/financeRoutes.jsx` và các file `src/api/*` tương ứng. Đọc dữ liệu cư dân/căn/xe thông qua `ApartmentQueryService`, `HouseholdQueryService`, `VehicleQueryService`.
- **Nhóm B (2 người — Cư dân & Hệ thống):** sở hữu BE `auth`, `user`, `apartment`, `household`, `resident`, `vehicle`, `audit`; FE `features/{auth,user,apartment,household,resident,vehicle,audit}`, `src/routes/residenceRoutes.jsx` và các file `src/api/*` tương ứng.
- **CẤM** sửa chéo file thuộc phạm vi module của nhóm kia. Các file dùng chung (`SecurityConfig`, `GlobalExceptionHandler`, `V1__init_phase1.sql`, `routes/index.jsx`) chỉ chỉnh sửa khi cả hai nhóm thống nhất.

## 6. Quy trình Vibe Code mỗi lượt
1. **Plan trước khi Code:** liệt kê ngắn gọn các file sẽ tạo/sửa và luồng xử lý chính để xác nhận trước khi sửa code.
2. **Đúng 1 Task mỗi lượt:** chỉ làm trọn vẹn 1 mã task trong `TASKS.md` trên nhánh riêng `feat/<ma-task>`.
3. **Bắt buộc xác minh xanh:** chỉ báo hoàn thành khi đã chạy và pass:
   - Backend: `cd backend && ./mvnw verify` (hoặc test của module đang làm + compile sạch).
   - Frontend: `cd frontend && npm run lint && npm test -- --run && npm run build`.
4. **Chống lặp bug:** nếu sửa cùng một lỗi quá 2 lần chưa xong, dừng sửa ngay, kiểm tra log/giá trị thực tế hoặc traceback để chỉ đúng nguyên nhân gốc rồi mới vá.