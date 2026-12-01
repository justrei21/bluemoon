# SPEC: Phần mềm Quản lý thu phí chung cư BlueMoon

> Trạng thái: **ĐÃ DUYỆT** (01/12/2026). Bước tiếp theo là thiết kế kiến trúc; chưa viết code.
> Thứ tự ưu tiên khi mâu thuẫn: (1) đề tài BlueMoon, (2) SPEC này. Project mẫu không phải nguồn chuẩn.

## 1. Tổng quan dự án & Tech Stack

**Mục tiêu:** thay việc quản lý thủ công (giấy, Excel) bằng ứng dụng web giúp Ban quản trị quản lý khoản thu, việc thu phí, căn hộ, nhân khẩu, tra cứu và thống kê.

**Toà nhà:** diện tích 450 m², xây từ 2021 đến 2023, gồm 30 tầng.

| Tầng | Loại tầng | Số tầng | Căn seed mỗi tầng | Diện tích | Tổng căn |
|---|---|---|---|---|---|
| 1 | Kiot | 1 | 4 kiot | 50 m² | 4 |
| 2–5 | Tầng đế | 4 | Không có căn thu phí | | 0 |
| 6–29 | Nhà ở | 24 | 6 căn: 2 × 65, 2 × 75, 2 × 90 | 65, 75, 90 m² | 144 |
| 30 | Penthouse | 1 | 2 penthouse | 150 m² | 2 |
| **Tổng** | | **30** | | | **150** |

**Seed:**
- Tạo đủ 30 tầng và 150 căn theo bảng trên. Loại căn khớp loại tầng: `KIOT`, `STANDARD`, `PENTHOUSE`.
- Đơn giá mặc định cho cả ba loại căn: phí dịch vụ **10.000 đ/m²/tháng**, phí quản lý **7.000 đ/m²/tháng**. Admin cấu hình được riêng theo loại căn. Giá seed có hiệu lực từ tháng cấu hình trong seed.
- Số liệu seed nằm trong file cấu hình. Seed cố định, không sinh ngẫu nhiên, chạy lại không tạo trùng và không ghi đè dữ liệu đã sửa.
- Không mang theo logic 10 tầng hay penthouse tầng 15.
- Dữ liệu cư dân mẫu là dữ liệu giả.

**Tech stack**

| Thành phần | Yêu cầu |
|---|---|
| Backend | Java, Spring Boot, REST API, Spring Security + JWT, JPA/Hibernate, `@EnableScheduling` |
| Frontend | ReactJS, dựng mới, không dùng template Horizon UI |
| Database | MySQL Server 8 tập trung |
| Tài liệu API | `openapi.yaml`, Springdoc |
| Không dùng | Redis |

**Dựng mới hoàn toàn:** không clone, không copy rồi vá code, asset hay cấu hình của project mẫu. Mẫu chỉ để tham khảo luồng tính năng và ý tưởng UI/UX.

## 2. Vai trò, Phân quyền & Security Baseline

| Vai trò | Quyền |
|---|---|
| `ADMIN` (Ban quản trị) | Toàn bộ nghiệp vụ quản trị, gồm tạo tài khoản `ADMIN` khác |
| `USER` | Phase 1: hồ sơ và mật khẩu của mình. Từ Phase 2: dữ liệu căn hộ mình được liên kết, thanh toán, thông báo |

Tài khoản chưa liên kết căn hộ không xem được dữ liệu căn hộ nào. Dữ liệu quản lý căn hộ, nhân khẩu, khoản thu và thống kê toàn toà chỉ dành cho `ADMIN` đã đăng nhập.

### 2.1 Cấu hình Security
- **SEC-01:** bắt buộc bật `@EnableMethodSecurity`.
- **SEC-02:** thứ tự `requestMatchers`: ngoại lệ ẩn danh (SEC-03) → mọi đường dẫn quản trị (`/api/admin/**` và SEC-05) → luật `USER` → `anyRequest().denyAll()` (đường dẫn tài liệu ở SEC-08 chỉ thêm khi chạy `dev`). API cần đăng nhập phải được khai báo rõ.
- **SEC-03:** cấm `permitAll()` cho `/api/contributions/**`, `/api/contribution-types/**`, `/api/parking-rentals/**` và mọi API ghi dữ liệu nghiệp vụ. Ngoại lệ ẩn danh của API nghiệp vụ chỉ gồm bảng sau, khai báo đúng method và đường dẫn, không wildcard:

| Endpoint | Phase | Bảo vệ thay thế |
|---|---|---|
| `POST /api/auth/register` | 1 | DTO whitelist, validation, rate limit in-memory |
| `POST /api/auth/login` | 1 | Rate limit in-memory |
| `POST /api/webhooks/sepay` | 2 | Filter xác thực API Key (2.4); thiếu hoặc sai thì từ chối trước controller |
| `POST /api/auth/forgot-password`, `reset-password` | 3 | OTP, rate limit in-memory |

- **SEC-04 (vô hiệu hoá JWT, không dùng Redis):**
  - `User` có cột `tokenVersion`; JWT mang giá trị này tại lúc cấp.
  - `JwtAuthenticationFilter` đọc `User` từ DB ở mỗi request cần xác thực: chỉ chấp nhận khi `status = ACTIVE` và `tokenVersion` khớp. Vai trò dùng để phân quyền lấy từ DB.
  - Đổi hoặc đặt lại mật khẩu tăng `tokenVersion` trong cùng transaction; người dùng phải đăng nhập lại. Khoá tài khoản cũng tăng `tokenVersion`, để mở khoá không làm token cũ sống lại.
  - Token sai chữ ký, hết hạn, sai version hoặc thuộc tài khoản không `ACTIVE` trả `401`; sai quyền trả `403`. Thời hạn token đọc từ cấu hình.
- **SEC-05:** các thao tác sau chỉ `ADMIN`, chặn ở **cả** `SecurityFilterChain` **lẫn** `@PreAuthorize`: `mark-paid`; xoá/huỷ hoá đơn; `/api/fee-units/**`; `/api/utility-bills/**`; tạo đợt thu; tạo/sửa/đóng/huỷ đợt đóng góp; quản lý loại quỹ; tạo tài khoản `ADMIN`. Quy tắc hai lớp áp dụng cho mọi thao tác quản trị khác.
- **SEC-06:** mật khẩu băm bằng BCrypt, tối thiểu 8 ký tự. Không trả mật khẩu, hash, OTP trong response hay log. CORS chỉ cho phép origin trong cấu hình. JWT gửi qua header `Authorization`.
- **SEC-07 (rate limit in-memory, không dùng Redis):** `login` chặn sau 5 lần sai trong 15 phút theo cặp username + IP, kèm giới hạn tổng theo IP; `register` tối đa 5 request mỗi giờ theo IP. Vượt ngưỡng trả `429`. Ngưỡng đọc từ cấu hình; bộ nhớ đệm phải tự hết hạn và có giới hạn kích thước. IP lấy từ kết nối, chỉ tin header proxy khi proxy đã được cấu hình tin cậy. Chấp nhận giới hạn: chạy một instance, bộ đếm mất khi khởi động lại.
- **SEC-08 (tài liệu API):** `GET /v3/api-docs/**` và `/swagger-ui/**` chỉ bật và cho truy cập ẩn danh ở profile `dev`; tắt ở môi trường khác. Đây không phải API nghiệp vụ.

### 2.2 Chống IDOR, chiếm tài khoản, mass assignment
- Định danh người gọi lấy từ `SecurityContextHolder`. **Không tin `userId`, `residentId`, `role` từ request** để xác định người gọi hay quyền.
- Đổi mật khẩu: DTO chỉ có `oldPassword`, `newPassword`.
- Trước khi trả căn hộ, nhân khẩu, hoá đơn, QR, file xuất hay lịch sử đóng góp cho `USER`, phải kiểm tra liên kết còn hiệu lực giữa tài khoản và hộ. Dữ liệu tài chính chỉ trong phạm vi hộ đó, không thấy dữ liệu của hộ ở trước.
- `ADMIN` tạo tài khoản `ADMIN` qua endpoint quản trị riêng `POST /api/admin/users/admins` (SEC-05). DTO không có `role`, `status`; Service gán cứng `ADMIN`, `ACTIVE`; ghi `AuditLog`. Không được tự khoá tài khoản của mình hoặc khoá `ADMIN` đang hoạt động cuối cùng.
- Đăng ký dùng DTO riêng không có `role`, `status`, `householdId`, `apartmentId`. Service gán cứng `role = USER`. Trường lạ bị từ chối `400`.
- Reset mật khẩu (Phase 3): server tự lấy email của tài khoản theo `username`; nếu client gửi `email` thì phải khớp. OTP gắn với đúng tài khoản và mục đích `RESET_PASSWORD`, lưu dạng băm, hết hạn sau 5 phút, dùng một lần, tối đa 5 lần nhập sai. Response không tiết lộ tài khoản có tồn tại hay không.

### 2.3 Quản lý bí mật
- Mật khẩu DB, mật khẩu mail, SePay token/API key, JWT secret, khoá Firebase, thông tin admin đầu tiên đều đọc từ biến môi trường (khoá Firebase có thể là đường dẫn file ngoài repo, truyền qua biến môi trường).
- `.env` và file khoá nằm trong `.gitignore`. Chỉ commit `.env.example` với giá trị rỗng hoặc giả.
- Không có giá trị mặc định cho bí mật. Thiếu biến bắt buộc của tính năng đang bật thì ứng dụng dừng khi khởi động.
- Admin đầu tiên chỉ được tạo khi chưa có admin, bằng thông tin từ biến môi trường.
- **Không dùng lại bất kỳ khoá hay mật khẩu nào của project mẫu.**

### 2.4 SePay Webhook (Phase 2)
- Bắt buộc header `Authorization: Apikey <key>`, key từ biến môi trường, so sánh constant-time. HMAC-SHA256 là lớp tăng cường tuỳ chọn.
- **Idempotency:** ràng buộc `UNIQUE (provider, providerTransactionId)`, với `providerTransactionId` là trường `id` của SePay. Lưu thêm `bankReferenceCode` (`referenceCode`), số tài khoản, thời gian giao dịch để đối soát.
- Ghi giao dịch và cập nhật nghiệp vụ trong cùng một transaction. Khoá đối tượng được thanh toán để hai giao dịch đồng thời không cùng gạch nợ.
- Chỉ gạch nợ khi: tiền vào, đúng tài khoản nhận, `paymentReferenceCode` khớp chính xác, số tiền đúng bằng số phải trả, đối tượng chưa trả và chưa huỷ.
- Giao dịch hợp lệ về xác thực nhưng không khớp (sai mã, sai tiền, trả lần hai) được lưu `NEEDS_REVIEW` để Admin xử lý, không tự gạch nợ.
- Giao dịch đã lưu (kể cả gửi lại) trả `200/201` với `{"success": true}` (không dùng format ở mục 7). Lỗi tạm thời khi lưu thì trả lỗi để SePay gửi lại.

### 2.5 Frontend Security
- `AuthGuard` kiểm tra token tồn tại, hạn dùng và `role`; `/admin/*` yêu cầu `ADMIN`. Đây chỉ là lớp UX, backend là nơi chặn thật.
- Cấm dùng `console.log` hay bất kỳ hàm log nào để in token, header `Authorization`, mật khẩu, OTP, ở `apiConfig.js` và mọi file.
- Biến môi trường của React là công khai, không đặt bí mật vào đó.

## 3. Phạm vi tính năng theo 3 Phase

**Cổng chuyển phase:** build được, toàn bộ tiêu chí nghiệm thu của phase hiện tại và phase trước đạt. Phase sau không được làm hỏng test cũ. Thay đổi schema đi qua migration có version.

### Phase 1: Lõi chuẩn đề (v1.0 + v2.0)

| Nhóm | Phạm vi |
|---|---|
| Tài khoản | Đăng ký, đăng nhập, xem/sửa hồ sơ, đổi mật khẩu; Admin duyệt, khoá, liên kết tài khoản; Admin tạo tài khoản `ADMIN` khác |
| Căn hộ, nhân khẩu | CRUD căn hộ, hộ, nhân khẩu; biến đổi nhân khẩu, tạm trú, tạm vắng; tra cứu để cung cấp cho cơ quan chức năng |
| Phí tháng | Phí dịch vụ, phí quản lý, phí gửi xe tính từ `Vehicle`; thu hộ điện, nước, internet (nhập từng hộ hoặc theo lô) |
| Sinh phí | Tự động đầu tháng **và** nút "Tạo đợt thu tháng MM/YYYY" |
| Đóng góp | Quản lý loại quỹ và đợt thu (người nghèo, biển đảo, từ thiện, khuyến học...) |
| Thu và báo cáo | Admin thu trực tiếp; tra cứu đa tiêu chí; thống kê thu phí và đóng góp |

- Thêm cư dân vào căn hộ trống **không** tự chuyển trạng thái `RENT`, **không** tạo "phí thuê theo m²" hay bất kỳ hoá đơn nào.

### Phase 2: Chặt chẽ và trải nghiệm
Cổng cư dân (căn hộ, hoá đơn, lịch sử đóng góp và thanh toán); QR và webhook SePay; thông báo trong hệ thống, gồm thông báo thu tiền hằng tháng; xuất Excel/PDF tiếng Việt (cư dân, tạm trú/tạm vắng, hoá đơn, sổ thu quỹ tự nguyện); validation tuỳ biến và hoàn thiện `GlobalExceptionHandler`.

Phase 1 vẫn bắt buộc có validation cơ bản, security baseline và format lỗi ở mục 7.

### Phase 3: Mở rộng
Phản ánh của cư dân; quên mật khẩu bằng OTP email (theo 2.2). Tuỳ chọn: Firebase push, xuất Word, sơ đồ chỗ đỗ (`ParkingSlot`, `ParkingAssignment`).

### Tiêu chí nghiệm thu tối thiểu của Phase 1
1. `USER` gọi API quản trị nhận `403`; không có token nhận `401`.
2. Gửi `role: "ADMIN"` khi đăng ký bị từ chối.
3. Chạy sinh phí hai lần, hoặc chạy đồng thời tự động và thủ công, không tạo trùng.
4. Đổi đơn giá, diện tích hay danh sách xe không làm đổi hoá đơn cũ.
5. `mark-paid` trên `Invoice` làm mọi `Bill` con thành `PAID`; lỗi giữa chừng thì rollback toàn bộ.
6. Hai request thu cùng một khoản chỉ có một request thành công.
7. Xác nhận một khoản đóng góp nhiều lần chỉ cộng tiền một lần, đúng đợt.
8. Hộ không đóng góp không xuất hiện trong công nợ.
9. Đổi mật khẩu hoặc khoá tài khoản làm token cũ nhận `401`; vượt rate limit nhận `429`.
10. Chỉ `ADMIN` tạo được `ADMIN`; không khoá được `ADMIN` đang hoạt động cuối cùng.
11. Seed ra đúng 30 tầng, 150 căn; chạy lại không tạo thêm.

## 4. Quy tắc nghiệp vụ & Toàn vẹn dữ liệu (bắt buộc)

### 4.1 Tiền và diện tích
- Mọi trường tiền, đơn giá, diện tích, chỉ số tiêu thụ dùng `BigDecimal` (Java) và `DECIMAL(15,2)` (MySQL). Cấm `Double`, `float`, và cấm dùng `Long` cho tiền.
- Số tiền phải trả làm tròn đến đồng, `HALF_UP`, ở từng `Bill`; `Invoice.totalAmount` là tổng các `Bill` đã làm tròn. Không nhận số âm.

### 4.2 Công thức phí

| Loại | Công thức mỗi tháng | Ràng buộc đơn giá |
|---|---|---|
| Phí dịch vụ | diện tích × đơn giá | 2.500 – 16.500 đ/m² |
| Phí quản lý | diện tích × đơn giá | ≥ 7.000 đ/m² |
| Xe máy | số xe × 70.000 | Cố định 70.000 đ/xe |
| Ô tô | số xe × 1.200.000 | Cố định 1.200.000 đ/xe |
| Điện, nước, internet | Theo thông báo nhà cung cấp | Nhập số tiền; chỉ số, đơn giá lưu kèm nếu có |

- Đề ghi phí ô tô "1.200.000 nghìn đồng". SPEC coi đây là lỗi đánh máy, giá đúng là **1.200.000 đồng**.
- Đơn giá dịch vụ và quản lý có ngày hiệu lực theo tháng. Cấu hình được theo loại căn hộ; mặc định 10.000 và 7.000 đ/m². Loại căn chưa có đơn giá hiệu lực thì không cho tạo đợt thu.
- Cấm tính phí gửi xe theo đơn giá giờ × số ngày.
- Chỉ căn đang có hộ sở hữu hoặc sử dụng mới bị lập phí. Căn chưa bàn giao không bị lập phí.
- Không chia theo ngày. Hộ chịu phí và danh sách xe được chốt theo trạng thái tại ngày 1 của kỳ; thay đổi sau đó áp dụng từ kỳ sau. Tạo bù một kỳ cũng dùng mốc này.
- Phase 1 và 2 chỉ dùng `Vehicle`. Nếu làm `ParkingSlot` ở Phase 3: `AVAILABLE` → `RENTED` khi gán; tự trở về `AVAILABLE` khi hết hạn (tác vụ hằng ngày, kiểm tra bù khi khởi động) hoặc ngay khi Admin huỷ. Chỗ đỗ không làm thay đổi giá phí.

### 4.3 Sinh phí định kỳ
- Scheduler (ngày 1 hằng tháng, 00:05, `Asia/Ho_Chi_Minh`) và nút thủ công gọi **cùng một service**.
- `CollectionPeriod` định kỳ: `UNIQUE (year, month)`.
- Mỗi căn chỉ có **một `Bill` chưa huỷ** cho mỗi cặp (kỳ, loại phí), được bảo đảm bằng ràng buộc DB. Phí xe gom theo loại xe, lưu số lượng.
- Chạy lại một kỳ chỉ tạo khoản còn thiếu, không sửa khoản đã có, trả báo cáo số tạo mới, bỏ qua, lỗi.
- Khi khởi động, nếu kỳ của tháng hiện tại còn thiếu thì chạy bù.
- Tiện ích nhập sau khi có hoá đơn nhà cung cấp, gắn vào kỳ tương ứng, cũng chống trùng theo quy tắc trên. Nhập lô: xem trước, báo lỗi từng dòng, chỉ lưu khi cả lô hợp lệ.

### 4.4 Hoá đơn và thanh toán
- `Bill` là một khoản phải thu. `Invoice` gom các `Bill` chưa trả của **cùng một hộ**. Một `Bill` thuộc tối đa một `Invoice` chưa huỷ.
- `Bill` đã nằm trong `Invoice` chỉ được trả qua `Invoice` đó.
- `mark-paid` trên `Invoice` chạy trong `@Transactional`: tạo `Payment`, chuyển `Invoice` và **toàn bộ** `Bill` con sang `PAID`. Gọi lại trên hoá đơn đã trả bị từ chối (`409`).
- Mỗi lần trả đủ 100%; không hỗ trợ trả một phần, trả trước, không phạt trễ. "Quá hạn" được suy ra từ `dueDate` khi khoản còn `UNPAID`.
- Không tự tạo `Invoice` khi sinh phí ngày 1. `Bill` được gom thành `Invoice` khi Admin thu hoặc phát hành; khoản đến sau vào hoá đơn khác.
- Không xoá cứng hoá đơn. Huỷ phải có lý do. Huỷ `Invoice` thì gỡ liên kết hiện hành để `Bill` được gom lại, vẫn giữ các dòng lịch sử. Không sửa số tiền hay huỷ trực tiếp chứng từ đã `PAID`; hoàn tiền và đảo giao dịch nằm ngoài phạm vi hiện tại.

### 4.5 Mã tham chiếu và QR
- `paymentReferenceCode` (dạng `RF...`, duy nhất toàn hệ thống, dùng để đối soát) và `qrCodeUrl` (URL ảnh QR) là **hai trường tách biệt**. Cấm gán URL vào mã tham chiếu.
- Mã không đổi khi xem lại hay tạo lại QR. Tạo QR lỗi không làm mất mã. API đọc không được làm thay đổi dữ liệu.

### 4.6 Đóng góp tự nguyện
- Tham gia là không bắt buộc: không tạo `Bill`, không tính công nợ, không bắt buộc số tiền. Đóng góp không gộp vào `Invoice` phí.
- Mục tiêu của đợt (nếu có) không phải nghĩa vụ của từng hộ.
- Cả webhook lẫn `setPaid` của Admin phải tìm đợt bằng `residentContribution.getContribution().getId()` (ID của `Contribution`), **không** dùng ID của `ResidentContribution`, và đi qua cùng một service.
- Chuyển `PENDING` → `PAID` và cộng `currentAmount` trong một transaction, cập nhật nguyên tử, đúng một lần.
- Bất biến: `currentAmount` = tổng `ResidentContribution` đã `PAID` của đợt.
- Đợt đã đóng hoặc huỷ không nhận ghi nhận mới. Tiền QR đến sau đó chuyển `NEEDS_REVIEW`. Đợt đã có tiền thu không được huỷ, chỉ được đóng.

### 4.7 Quan hệ, snapshot, soft delete
- Quan hệ dùng khoá ngoại DB và `@ManyToOne` / `@OneToMany`. Không liên kết bằng chuỗi số phòng hay tập ID rời.
- `Bill` snapshot: số căn, loại phí, đơn giá, diện tích hoặc số xe, danh sách biển số (phí xe), số tiền. `Invoice` snapshot: số căn, tên chủ hộ, tổng tiền; `InvoiceItem` giữ đơn giá, diện tích hoặc số xe, số tiền của từng dòng. Snapshot không đổi theo dữ liệu hiện tại.
- Soft delete cho căn hộ, hộ, cư dân, loại quỹ, phương tiện đã phát sinh giao dịch hoặc lịch sử. Bản ghi đã xoá mềm bị loại khỏi lựa chọn mới nhưng còn trong lịch sử và thống kê.
- Thao tác quản trị quan trọng (thu, huỷ, đổi giá, duyệt tài khoản, biến đổi nhân khẩu, xuất dữ liệu) ghi `AuditLog`.

### 4.8 Ràng buộc duy nhất có điều kiện trên MySQL 8
MySQL không hỗ trợ partial unique index (`UNIQUE ... WHERE`). Dùng **generated column** trả `NULL` khi bản ghi hết hiệu lực, rồi đánh `UNIQUE` trên cột đó (nhiều giá trị `NULL` không bị coi là trùng). Kết hợp **khoá dòng trong transaction** ở tầng Service (`SELECT ... FOR UPDATE` hoặc pessimistic lock).

| Bảng | Generated column là `NULL` khi | Khi còn hiệu lực | `UNIQUE` trên | Dòng cha/đích cần khoá |
|---|---|---|---|---|
| `Bill` | `status = CANCELLED` | `activeMarker = 1` | (apartment, period, feeType, `activeMarker`) | `CollectionPeriod` |
| `InvoiceItem` | `active = false` (khi huỷ `Invoice`) | `activeBillId` = ID `Bill` | `activeBillId` | Các `Bill` được gom, theo thứ tự ID |
| `Household` | `status = ENDED` hoặc đã xoá mềm | `activeApartmentId` = ID căn | `activeApartmentId` | `Apartment` |
| `Vehicle` | `status = CANCELLED` hoặc đã xoá mềm | `activePlate` = biển số chuẩn hoá | `activePlate` | `Household` |

- Không khoá được dòng chưa tồn tại, nên phải khoá dòng đã có như bảng trên. `UNIQUE` là chốt chặn cuối, kể cả khi hai hộ cùng đăng ký một biển số.
- Vi phạm `UNIQUE` trả `409`, không trả `500`. Với `CollectionPeriod` được tạo đồng thời, transaction thua rollback và thử lại để dùng kỳ đã có.
- Xe hết hạn đăng ký phải được chuyển sang `CANCELLED`. Tính phí kỳ cũ dựa vào `registeredFrom`/`registeredTo`, không dựa vào trạng thái hiện tại.
- Điều kiện chống chồng khoảng thời gian (tạm trú, tạm vắng) không thể bảo đảm bằng `UNIQUE`: khoá dòng `Resident` rồi mới kiểm tra và ghi.

## 5. Bốn luồng nghiệp vụ trọng tâm

### 5.1 Đăng ký tài khoản (Phase 1)
> Đề vừa có luồng đăng ký, vừa yêu cầu chức năng quản trị đăng nhập bằng "tài khoản đã cung cấp". Đăng ký công khai chỉ tạo `USER`; tài khoản Ban quản trị được cấp riêng.

**A. Đăng ký tài khoản cư dân**

| Bước | Actor | Input | Xử lý & validation | DB (transaction) | Output |
|---|---|---|---|---|---|
| 1 | Khách | username, password, họ tên, email, SĐT | DTO whitelist; username, email duy nhất; định dạng hợp lệ | T1: tạo `User` (`USER`, `PENDING`), BCrypt | `201`, chờ duyệt |
| 2 | Admin | userId, duyệt/từ chối, hộ và nhân khẩu cần liên kết (tuỳ chọn) | Xác minh ngoài hệ thống; nhân khẩu thuộc đúng hộ; một nhân khẩu tối đa một tài khoản | T2: `User` → `ACTIVE`/`REJECTED`, gắn `residentId`, ghi `AuditLog` | Trạng thái mới |
| 3 | Người dùng | username, password | Chỉ `ACTIVE` được đăng nhập | Không đổi dữ liệu nghiệp vụ | JWT hoặc lỗi |

`userId` ở bước 2 là **đối tượng bị tác động**, không phải định danh người gọi.

**B. Admin tạo tài khoản `ADMIN` khác**

| Bước | Actor | Input | Xử lý & validation | DB (transaction) | Output |
|---|---|---|---|---|---|
| 1 | Admin | username, mật khẩu ban đầu, họ tên, email, SĐT | Chỉ `ADMIN` (2 lớp); DTO không có `role`; username, email duy nhất; mật khẩu theo SEC-06 | T: tạo `User` (`ADMIN`, `ACTIVE`), BCrypt, ghi `AuditLog` người tạo | `201`, không trả mật khẩu |

### 5.2 Tạo khoản thu

**A. Đợt thu định kỳ**

| Bước | Actor | Input | Xử lý & validation | DB (transaction) | Output |
|---|---|---|---|---|---|
| 1 | Admin | Đơn giá, tháng hiệu lực | Đúng khoảng ở 4.2; không sửa giá đã dùng, chỉ thêm giá mới | T: thêm `FeeRate` | Bảng giá |
| 2 | Admin hoặc Scheduler | MM/YYYY, hạn nộp (scheduler lấy từ cấu hình) | Kiểm tra quyền, kỳ hợp lệ, đủ đơn giá, diện tích > 0 | T: lấy hoặc tạo `CollectionPeriod` (khoá theo kỳ) | Kỳ thu |
| 3 | Hệ thống | Hộ, căn, xe tại mốc chốt | Tính theo 4.2, bỏ qua khoản đã có | Cùng T với bước 2: tạo `Bill` + snapshot | Số tạo, bỏ qua, lỗi |

Lỗi hệ thống làm rollback cả lần chạy. Bước 3 không tạo `Invoice` (xem 4.4).

**Tiện ích:** Admin → kỳ, loại, danh sách (căn, số tiền, chỉ số nếu có, mã thông báo nhà cung cấp) → kiểm tra theo 4.3 → T: tạo toàn bộ `Bill` của lô → số khoản đã tạo hoặc lỗi từng dòng.

**B. Đợt đóng góp tự nguyện**

| Bước | Actor | Input | Xử lý & validation | DB (transaction) | Output |
|---|---|---|---|---|---|
| 1 | Admin | Tên, mô tả loại quỹ | Tên không trùng | T: tạo `ContributionType` | Loại quỹ |
| 2 | Admin | Loại quỹ, tên đợt, ngày bắt đầu/kết thúc, mục tiêu (tuỳ chọn) | Loại còn hoạt động; kết thúc ≥ bắt đầu | T: tạo `Contribution`, `currentAmount = 0`; **không tạo `Bill`** | Đợt thu |
| 3 | Admin | Đóng hoặc huỷ, lý do | Chuyển trạng thái hợp lệ theo 4.6 | T: đổi trạng thái, ghi `AuditLog` | Trạng thái mới |

### 5.3 Thu phí và ghi nhận đóng góp

**A. Admin thu trực tiếp (Phase 1)**

| Bước | Actor | Input | Xử lý & validation | DB (transaction) | Output |
|---|---|---|---|---|---|
| 1 | Admin | Căn, chủ hộ, kỳ | Tìm các khoản chưa trả | Chỉ đọc | Danh sách phải thu |
| 2 (tuỳ chọn) | Admin | Hộ, danh sách `billId` | Cùng hộ, `UNPAID`, chưa thuộc hoá đơn khác | T: tạo `Invoice`, `InvoiceItem` | Hoá đơn tổng |
| 3 | Admin | ID hoá đơn hoặc `Bill` lẻ, người nộp, phương thức, ngày nộp, ghi chú | Khoá bản ghi; kiểm tra trạng thái; số tiền do server lấy | T: tạo `Payment`; cập nhật `PAID` cho đối tượng và mọi `Bill` con | Biên nhận trên màn hình |

**Đóng góp trực tiếp:** Admin → đợt, hộ, người nộp, số tiền > 0, ngày nộp → đợt `ACTIVE` và ngày nộp trong thời gian đợt → T: tạo `ResidentContribution` `PENDING`, tạo `Payment`, chuyển `PAID`, cộng `currentAmount` → biên nhận. Client gửi khoá idempotency để bấm hai lần không tạo hai bản ghi. Một hộ được đóng nhiều lần.

**B. Cư dân chuyển khoản QR qua SePay (Phase 2)**

| Bước | Actor | Input | Xử lý & validation | DB (transaction) | Output |
|---|---|---|---|---|---|
| 1 | `USER` | `Invoice`/`Bill`; hoặc đợt đóng góp và số tiền | Kiểm tra sở hữu, trạng thái; đóng góp cần đợt đang mở, số tiền > 0 | T: cấp `paymentReferenceCode` nếu chưa có; đóng góp: tạo `ResidentContribution` `PENDING` | QR và mã |
| 2 | Cư dân | Chuyển khoản tại ngân hàng | Ngoài hệ thống | Chưa đổi | |
| 3 | SePay | Payload webhook | Xác thực, chống trùng, đối soát theo 2.4 | T: tạo `BankTransaction`; nếu khớp thì tạo `Payment`, cập nhật `PAID` (và `Bill` con, hoặc cộng quỹ) | `{"success": true}` |
| 4 | `USER` | Tải lại trạng thái | Kiểm tra sở hữu | Chỉ đọc | Đã trả hoặc đang chờ |

Việc hiển thị QR hay lời báo từ frontend không bao giờ làm khoản thu thành `PAID`.

### 5.4 Thống kê đóng góp và hiện trạng thu phí (Phase 1)

| Bước | Actor | Input | Xử lý & validation | DB (transaction) | Output |
|---|---|---|---|---|---|
| 1 | Admin | Kỳ/khoảng ngày, loại phí hoặc quỹ, đợt, tầng, căn, hộ, trạng thái | Kiểm tra quyền, khoảng ngày; phân trang; kết hợp bộ lọc bằng AND | Chỉ đọc | |
| 2 | Hệ thống | Bộ lọc | Tổng hợp theo định nghĩa bên dưới | Transaction read-only, số liệu nhất quán | Bảng, tổng, biểu đồ cơ bản |
| 3 | Admin | Chọn một dòng | Kiểm tra quyền | Chỉ đọc | Chi tiết giao dịch |

- **Phí:** phải thu = tổng `Bill` chưa huỷ; đã thu = tổng `Bill` `PAID`; còn nợ = tổng `Bill` `UNPAID`; quá hạn là phần còn nợ đã qua hạn. Tính trên `Bill`, **không cộng thêm** `Invoice`. Tỷ lệ thu = đã thu / phải thu (phải thu bằng 0 thì hiện "—").
- **Đóng góp:** chỉ tính `PAID`; gồm tổng tiền, số lượt, số hộ tham gia (đếm không trùng), tiến độ nếu có mục tiêu. Không có cột "còn nợ".
- Lọc theo kỳ dùng kỳ của `Bill`; lọc theo khoảng ngày thu dùng ngày của `Payment`. Giao diện phải ghi rõ đang dùng loại nào.
- Excel/PDF của các báo cáo này thuộc Phase 2.

## 6. Mô hình dữ liệu khái niệm

Ký hiệu: `money` = `BigDecimal` / `DECIMAL(15,2)`; `→` là khoá ngoại (N–1). Mọi entity có `id` và thời gian tạo/sửa.

### 6.1 Tài khoản, căn hộ, nhân khẩu

| Entity | Trường trọng yếu | Khoá ngoại / ràng buộc |
|---|---|---|
| `User` | username, passwordHash, fullName, email, phone, role(`ADMIN`,`USER`), status(`PENDING`,`ACTIVE`,`REJECTED`,`LOCKED`), tokenVersion (số nguyên, mặc định 0) | → `Resident` (tuỳ chọn, unique); username, email unique |
| `Floor` | number, type(`KIOT`,`PODIUM`,`RESIDENTIAL`,`PENTHOUSE`) | number unique |
| `Apartment` | code, area `DECIMAL(15,2)`, type, status(`NOT_HANDED_OVER`,`VACANT`,`OCCUPIED`), deleted | → `Floor`; code unique |
| `Household` | code, status(`ACTIVE`,`ENDED`), startDate, endDate, deleted | → `Apartment`; → `Resident` (chủ hộ, thuộc chính hộ đó). Một căn tối đa một hộ `ACTIVE` (4.8) |
| `Resident` | họ tên, ngày sinh, giới tính, số giấy tờ (tuỳ chọn), SĐT, quan hệ với chủ hộ, residenceType(`PERMANENT`: thường trú, `TEMPORARY`: tạm trú), status, deleted | → `Household` hiện tại |

### 6.2 Phần mới: biến đổi nhân khẩu, tạm trú, tạm vắng

| Entity | Trường trọng yếu | Khoá ngoại / ràng buộc |
|---|---|---|
| `ResidencyChange` | type(`MOVE_IN`,`MOVE_OUT`,`TRANSFER`,`BIRTH`,`DEATH`,`HEAD_CHANGE`,`CORRECTION`), effectiveDate, lý do | → `Resident`, → `Household` đi/đến (tuỳ loại), → `User` ghi nhận. Chỉ thêm, sửa sai bằng bản ghi mới |
| `TemporaryResidence` | fromDate, toDate, địa chỉ thường trú, lý do, status(`ACTIVE`,`ENDED`,`CANCELLED`) | → `Resident`, → `Household` nơi tạm trú |
| `TemporaryAbsence` | fromDate, toDate, nơi đến, lý do, status như trên | → `Resident` |

**Người tạm trú:** hồ sơ cá nhân lưu trong `Resident` với `residenceType = TEMPORARY`, gắn hộ nơi tạm trú; từng đợt và lịch sử lưu ở `TemporaryResidence`. Không tạo bảng hồ sơ người riêng. Đăng ký tạm trú tạo (hoặc dùng lại) `Resident` và tạo `TemporaryResidence` trong cùng transaction. Hết đợt thì kết thúc trạng thái cư trú, không xoá hồ sơ. Chuyển sang thường trú thì cập nhật `residenceType` và ghi `ResidencyChange`. Tạm vắng chỉ áp dụng cho người `PERMANENT`.

Ngày kết thúc ≥ ngày bắt đầu; không có hai đợt cùng loại chồng thời gian cho một người. Biến động cập nhật hồ sơ hiện tại và ghi lịch sử trong cùng transaction. Tạm vắng không tự đổi phí. Tra cứu được theo người, hộ, căn, loại, khoảng thời gian.

### 6.3 Phần mới: phương tiện và phí gửi xe

| Entity | Trường trọng yếu | Khoá ngoại / ràng buộc |
|---|---|---|
| `Vehicle` | biển số (đã chuẩn hoá), type(`MOTORBIKE`,`CAR`), registeredFrom, registeredTo, status(`ACTIVE`,`CANCELLED`), deleted | → `Household`; một biển số tối đa một đăng ký `ACTIVE` (4.8) |

Phí xe tính từ `Vehicle`.

**Tuỳ chọn Phase 3** (không tạo bảng ở Phase 1 và 2):

| Entity | Trường trọng yếu | Khoá ngoại / ràng buộc |
|---|---|---|
| `ParkingSlot` | code, vehicleType, status(`AVAILABLE`,`RENTED`) | code unique |
| `ParkingAssignment` | startDate, endDate, status(`ACTIVE`,`EXPIRED`,`CANCELLED`) | → `ParkingSlot`, → `Vehicle`; đúng loại xe; không chồng lấn (generated column và khoá dòng `ParkingSlot`, theo cách ở 4.8) |

### 6.4 Khoản thu, thanh toán, đóng góp

| Entity | Trường trọng yếu | Khoá ngoại / ràng buộc |
|---|---|---|
| `FeeType` | code(`SERVICE`,`MANAGEMENT`,`PARKING_MOTORBIKE`,`PARKING_CAR`,`ELECTRICITY`,`WATER`,`INTERNET`), tên | code unique |
| `FeeRate` | unitPrice `money`, loại căn (tuỳ chọn), effectiveFrom | → `FeeType`; không trùng (loại phí, loại căn, hiệu lực) |
| `CollectionPeriod` | month, year, dueDate | `UNIQUE (year, month)` |
| `Bill` | amount `money`, status(`UNPAID`,`PAID`,`CANCELLED`), dueDate, paymentReferenceCode, qrCodeUrl, mã thông báo nhà cung cấp; **snapshot:** apartmentCode, unitPrice `money`, area, vehicleCount, vehiclePlates, usage | → `Household`, `Apartment`, `CollectionPeriod`, `FeeType`; → `FeeRate` (tuỳ chọn); duy nhất theo 4.8 |
| `Invoice` | number, totalAmount `money`, status(`UNPAID`,`PAID`,`CANCELLED`), dueDate, paymentReferenceCode, qrCodeUrl; **snapshot:** apartmentCode, headName | → `Household`, `Apartment` |
| `InvoiceItem` | amount, unitPrice `money`, area, vehicleCount (snapshot), active | → `Invoice`, `Bill`; mỗi `Bill` tối đa một item active (4.8) |
| `ContributionType` | name, description, active, deleted | name unique |
| `Contribution` | title, startDate, endDate, targetAmount, currentAmount `money`, status(`ACTIVE`,`CLOSED`,`CANCELLED`) | → `ContributionType` |
| `ResidentContribution` | amount `money`, payerName, status(`PENDING`,`PAID`,`CANCELLED`), paymentReferenceCode, qrCodeUrl, idempotencyKey (unique, tuỳ chọn) | → `Contribution`, `Household`; → `Resident` (tuỳ chọn) |
| `Payment` | amount `money`, method(`CASH`,`BANK_TRANSFER`,`SEPAY`), payerName, paidAt | → đúng **một** trong `Invoice`, `Bill`, `ResidentContribution` (mỗi đối tượng tối đa một payment); → `User` thu (tuỳ chọn); → `BankTransaction` (tuỳ chọn, unique) |

Đăng ký mã `RF...` ở một bảng chung `PaymentReference` (code unique, đối tượng sở hữu) để bảo đảm không trùng giữa ba loại đối tượng.

### 6.5 Hỗ trợ

| Entity | Phase | Trường và quan hệ chính |
|---|---|---|
| `AuditLog` | 1 | hành động, đối tượng, thời gian; → `User` (trống nếu do hệ thống) |
| `BankTransaction` | 2 | provider, providerTransactionId (unique cùng provider), bankReferenceCode, amount `money`, status(`MATCHED`,`NEEDS_REVIEW`,`IGNORED`,`RESOLVED`) |
| `Notification`, `NotificationRecipient` | 2 | nội dung; → `User`, readAt |
| `Complaint` | 3 | nội dung, trạng thái; → `User`, `Household` |
| `PasswordResetOtp` | 3 | otpHash, purpose, expiresAt, attempts, usedAt; → `User` |

## 7. Đồng bộ API & tinh gọn Frontend

### 7.1 Quy ước API
- Prefix `/api`, JSON, ngày `YYYY-MM-DD`, thời gian ISO 8601, tiền VND. Frontend không tự quyết định số tiền phải thu.

| Trường hợp | Format |
|---|---|
| Thành công | `{ "success": true, "data": ..., "message": "..." }` |
| Danh sách | `data = { "items": [], "page": 0, "size": 20, "totalItems": 0, "totalPages": 0 }` |
| Lỗi | `{ "success": false, "error": { "code": "...", "message": "...", "fields": {} }, "timestamp": "..." }` |

- HTTP status: `200`, `201`, `400`, `401`, `403`, `404`, `409`, `429`, `500`. Không trả `200` cho lỗi; không lộ stack trace; không trả trực tiếp JPA entity. File tải về và webhook SePay là ngoại lệ về format.
- Truy cập tài nguyên không thuộc quyền sở hữu trả `404`; sai vai trò trả `403`.

### 7.2 API Contract
- `openapi.yaml` là **chuẩn** (method, path, quyền, phase, request, response, lỗi), được duyệt trước khi code. Thay đổi API thì sửa và duyệt file này trước.
- Backend dùng **Springdoc** để hiển thị API đã hiện thực; tài liệu sinh ra được đối chiếu với `openapi.yaml` và không thay thế file chuẩn.
- Toàn bộ lời gọi API của frontend nằm trong **`src/api/`**, dùng chung một client. Component và page không gọi `fetch`/`axios` trực tiếp. Frontend chỉ gọi endpoint có trong contract.
- Ở cổng mỗi phase, rà soát thủ công `src/api/`, `openapi.yaml` và Swagger UI. Không viết script phân tích AST để tự làm fail build.
- Không mang theo lời gọi "ma" như `/api/payments/process`, `/api/admin/users/batch/notify`. Chức năng của phase chưa làm thì không có nút hay trang chờ.

### 7.3 Danh sách màn hình (toàn bộ frontend)

| Phase | Nhóm | Màn hình |
|---|---|---|
| 1 | Chung | Đăng nhập, Đăng ký, Hồ sơ, Đổi mật khẩu |
| 1 | Admin | Tổng quan; Duyệt và quản lý tài khoản (gồm tạo tài khoản `ADMIN`); Căn hộ; Hộ và nhân khẩu; Biến đổi nhân khẩu, tạm trú, tạm vắng; Phương tiện; Đơn giá; Đợt thu tháng; Tiện ích theo lô; Khoản thu và hoá đơn; Thu phí; Quỹ và đợt đóng góp; Thống kê |
| 2 | Admin | Thông báo; Đối soát giao dịch; nút xuất báo cáo trên màn hình sẵn có |
| 2 | Cư dân | Căn hộ của tôi; Hoá đơn và thanh toán QR; Đóng góp; Lịch sử; Thông báo |
| 3 | Chung | Quên/đặt lại mật khẩu |
| 3 | Admin, Cư dân | Phản ánh |
| 3 (tuỳ chọn) | Admin | Sơ đồ và gán chỗ đỗ |

Không có trang hay asset thừa: `marketplace`, `rtl`, `nfts`, `dataTables`, trang demo, file nháp, mã bị comment bỏ.

## 8. Các điểm đã chốt trước khi sang Bước 2

| # | Nội dung | Quyết định |
|---|---|---|
| Q1 | Gom hoá đơn | Không tự tạo `Invoice` ngày 1; gom `Bill` thành `Invoice` khi thu hoặc phát hành |
| Q2 | Tài khoản | `USER` đăng ký, chờ duyệt, Admin xác minh và liên kết với nhân khẩu; `ADMIN` tạo được tài khoản `ADMIN` khác |
| Q3 | Gửi xe | Phase 1 chỉ dùng `Vehicle`; `ParkingSlot`, `ParkingAssignment` là tuỳ chọn Phase 3 |
| Q4 | Seed và đơn giá | 150 căn theo mục 1; dịch vụ 10.000 đ/m², quản lý 7.000 đ/m², cấu hình được theo loại căn |
| Q5 | Thu phí | Trả đủ 100%; chốt mốc ngày 1, không chia theo ngày; không trả trước; không phạt trễ |

Mọi thay đổi sau khi duyệt phải được cập nhật vào SPEC và duyệt lại.
