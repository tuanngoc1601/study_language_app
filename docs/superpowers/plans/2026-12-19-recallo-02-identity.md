# Recallo 02 — Tài khoản (identity): Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Người dùng đăng ký bằng email + mật khẩu, xác minh email (Mailpit khi dev), đăng nhập / đăng xuất,
quên / đặt lại mật khẩu, đăng nhập bằng Google; mọi trang trong app được bảo vệ.

**Architecture:** Module Spring Modulith `app.recallo.identity`. Phiên đăng nhập là cookie `SESSION`
(Spring Session JDBC), CSRF dạng SPA (`csrf.spa()`), principal là `AuthUser` cho cả đăng nhập mật khẩu lẫn
Google. Email gửi sau khi transaction commit. Frontend gọi API qua client sinh từ OpenAPI, trang đăng nhập /
đăng ký nằm ngoài `AppShell`, `RequireAuth` bảo vệ phần còn lại.

**Tech Stack:** Spring Security 7.2 (+ OAuth2 Client), Spring Session JDBC, Spring Data JPA, Flyway,
Thymeleaf (mẫu email), Bucket4j; React Router, TanStack Query, react-hook-form + zod, openapi-fetch,
openapi-typescript, MSW (test).

**Spec:** `docs/superpowers/specs/2026-12-19-recallo-design.md` (§6 Bảo mật, Xác minh email…; §7 users,
user_identities, auth_tokens; §9 API auth; §11 màn hình Đăng nhập / email) ·
**Lộ trình:** `docs/superpowers/plans/2026-12-19-recallo-roadmap.md`

## Global Constraints

- Nhánh `feat/plan-02-identity`. Commit message tiếng Anh, Conventional Commits, scope `identity`,
  `frontend`, `db`, `ci`… (`.claude/rules/git.md`). Kết thúc commit bằng dòng `Co-Authored-By` của phiên.
- Package `app.recallo.identity`; các module khác chỉ dùng kiểu ở package gốc `app.recallo.identity`.
- Migration duy nhất của kế hoạch: `backend/src/main/resources/db/migration/V2__identity.sql`.
- API dưới `/api/v1`; lỗi là Problem Details có `code` (dùng `ApiException` / `ApiProblem` có sẵn).
- Mật khẩu 8–128 ký tự, `DelegatingPasswordEncoder` (mặc định bcrypt).
- Cookie phiên: `HttpOnly`, `SameSite=Lax`, `Secure` theo `COOKIE_SECURE` (mặc định `false` khi dev),
  hết hạn sau **30 ngày** không hoạt động.
- Token xác minh email hiệu lực **24 giờ**; token đặt lại mật khẩu **1 giờ**, dùng một lần. Token là 32 byte ngẫu
  nhiên (base64url), DB chỉ lưu **SHA-256**.
- Gửi lại email xác minh và quên mật khẩu: tối đa **1 lần / phút, 5 lần / giờ** mỗi email.
- Liên kết trong email: `${APP_BASE_URL}/verify-email?token=…`, `${APP_BASE_URL}/reset-password?token=…`.
- Thông báo lỗi đăng nhập luôn là "Email hoặc mật khẩu không đúng". "Quên mật khẩu" luôn trả 202.
- Không đọc / in `.env`. Không gọi Google thật trong test.
- Mọi chữ hiển thị (UI, email, `detail` lỗi) bằng tiếng Việt.

### Mã lỗi (dùng đúng chuỗi này ở backend và frontend)

| HTTP | `code` | `detail` |
|---|---|---|
| 400 | `VALIDATION_FAILED` | Dữ liệu không hợp lệ (+ `errors[]`) |
| 400 | `TOKEN_INVALID` | Liên kết không hợp lệ hoặc đã hết hạn |
| 401 | `UNAUTHENTICATED` | Bạn cần đăng nhập |
| 401 | `INVALID_CREDENTIALS` | Email hoặc mật khẩu không đúng |
| 403 | `EMAIL_NOT_VERIFIED` | Email chưa được xác minh |
| 403 | `CSRF_INVALID` | Phiên làm việc đã hết hạn, vui lòng tải lại trang |
| 403 | `WRONG_PASSWORD` | Mật khẩu hiện tại không đúng *(dành cho kế hoạch 07)* |
| 409 | `EMAIL_TAKEN` | Email này đã được đăng ký |
| 429 | `RATE_LIMITED` | Bạn thao tác quá nhiều lần. Vui lòng thử lại sau. (+ header `Retry-After` giây) |

Thông báo validation theo field: email "Email không hợp lệ", mật khẩu "Mật khẩu cần 8–128 ký tự",
tên "Tên hiển thị cần 1–60 ký tự", token "Thiếu mã xác minh".

## Review Focus

1. **Email khác hoa / thường hoặc có khoảng trắng** (`  Ngoc@Gmail.com `) → coi là cùng một tài khoản khi đăng
   ký, đăng nhập, quên mật khẩu, Google. Test ở Task 1 (`Emails.normalize`) và Task 5 (đăng ký trùng khác hoa).
2. **Bấm liên kết trong email hai lần / mở trên thiết bị khác** → lần hai báo `TOKEN_INVALID` rõ ràng, không lỗi
   500; người đã đăng nhập vẫn dùng app bình thường. Test ở Task 3 và Task 9.
3. **Phiên hết hạn hoặc cookie CSRF mất giữa chừng** (để tab mở qua đêm) → POST trả 403 `CSRF_INVALID` dạng JSON,
   frontend lấy lại token và thử lại một lần thay vì báo lỗi khó hiểu. Test ở Task 2 và Task 8.
4. **Đặt lại mật khẩu khi đang đăng nhập ở thiết bị khác** → các phiên khác bị hủy (đúng spec), phiên vừa đặt lại
   vẫn đăng nhập. Test ở Task 6.
5. **Đăng nhập Google khi chưa cấu hình `GOOGLE_CLIENT_ID`** → nút Google ẩn, `/oauth2/authorization/google`
   không gây lỗi 500, app vẫn khởi động. Test ở Task 7.

---

### Task 1: Schema, entity, repository, Spring Session

**Files:**
- Create: `backend/src/main/resources/db/migration/V2__identity.sql`,
  `backend/src/main/java/app/recallo/identity/package-info.java`,
  `backend/src/main/java/app/recallo/identity/domain/User.java`,
  `backend/src/main/java/app/recallo/identity/domain/UserIdentity.java`,
  `backend/src/main/java/app/recallo/identity/domain/AuthToken.java`,
  `backend/src/main/java/app/recallo/identity/domain/TokenPurpose.java`,
  `backend/src/main/java/app/recallo/identity/domain/Emails.java`,
  `backend/src/main/java/app/recallo/identity/persistence/UserRepository.java`,
  `backend/src/main/java/app/recallo/identity/persistence/UserIdentityRepository.java`,
  `backend/src/main/java/app/recallo/identity/persistence/AuthTokenRepository.java`
- Modify: `backend/src/main/resources/application.yml`
- Test: `backend/src/test/java/app/recallo/identity/domain/EmailsTest.java`,
  `backend/src/test/java/app/recallo/identity/persistence/IdentitySchemaTest.java`

**Interfaces:**
- Consumes: `Ids.newId()`, `TestcontainersConfig` (01).
- Produces:
  - `Emails.normalize(String raw): String` — `strip()` + `toLowerCase(Locale.ROOT)`; `null` → `""`.
  - `enum TokenPurpose { VERIFY_EMAIL, RESET_PASSWORD }` (cột lưu `verify_email` / `reset_password`).
  - Entity `User` (bảng `users`): `UUID id`, `String email`, `String passwordHash` (nullable),
    `String displayName`, `Instant emailVerifiedAt` (nullable), `Instant createdAt`, `Instant updatedAt`;
    `static User register(String email, String passwordHash, String displayName, Instant now)`;
    `boolean isEmailVerified()`, `void markEmailVerified(Instant now)`, `void changePassword(String hash, Instant now)`,
    `void removePassword(Instant now)`, `boolean hasPassword()`.
  - Entity `UserIdentity` (bảng `user_identities`): `id`, `userId`, `provider` (`"google"`), `subject`, `createdAt`.
  - Entity `AuthToken` (bảng `auth_tokens`): `id`, `userId`, `TokenPurpose purpose`, `byte[] tokenHash`,
    `Instant expiresAt`, `Instant usedAt`, `Instant createdAt`.
  - `UserRepository`: `Optional<User> findByEmail(String normalizedEmail)`.
  - `UserIdentityRepository`: `Optional<UserIdentity> findByProviderAndSubject(String, String)`,
    `List<UserIdentity> findByUserId(UUID)`.
  - `AuthTokenRepository`: `Optional<AuthToken> findByTokenHash(byte[])`,
    `@Modifying int invalidateActive(UUID userId, TokenPurpose purpose, Instant now)` (đặt `used_at = now`
    cho token chưa dùng của người đó + mục đích đó).

- [ ] **Step 1: Viết test thất bại**

```java
// EmailsTest
@Test void bo_khoang_trang_va_chu_hoa() { assertThat(Emails.normalize("  Ngoc@Gmail.COM ")).isEqualTo("ngoc@gmail.com"); }
@Test void null_thanh_chuoi_rong() { assertThat(Emails.normalize(null)).isEmpty(); }

// IdentitySchemaTest (@SpringBootTest @Import(TestcontainersConfig.class) @Transactional)
@Test void luu_va_tim_user_theo_email() {
  users.save(User.register("ngoc@gmail.com", "{bcrypt}x", "Ngọc", NOW));
  assertThat(users.findByEmail("ngoc@gmail.com")).get().extracting(User::isEmailVerified).isEqualTo(false);
}
@Test void email_trung_bi_chan_boi_db() {
  users.saveAndFlush(User.register("a@b.com", null, "A", NOW));
  assertThatThrownBy(() -> users.saveAndFlush(User.register("A@B.com", null, "A2", NOW)))
    .isInstanceOf(DataIntegrityViolationException.class);   // citext UNIQUE
}
@Test void invalidate_active_chi_danh_dau_token_cung_muc_dich() { /* 2 token VERIFY_EMAIL + 1 RESET_PASSWORD → invalidateActive(VERIFY_EMAIL) = 2, token RESET vẫn usedAt null */ }
@Test void bang_spring_session_ton_tai() {
  assertThat(jdbc.queryForObject("select count(*) from information_schema.tables where table_name in ('spring_session','spring_session_attributes')", Integer.class)).isEqualTo(2);
}
```

- [ ] **Step 2: Chạy, xác nhận thất bại** — `backend/scripts/gradle-docker.sh test --tests 'app.recallo.identity.*'` → FAIL (thiếu lớp / bảng).
- [ ] **Step 3: Cài đặt**
  - `V2__identity.sql`: các bảng `users`, `user_identities`, `auth_tokens` đúng §7 spec (thêm `email_verified_at`,
    `auth_tokens.purpose text check (purpose in ('verify_email','reset_password'))`, index `(user_id, purpose)`),
    **cộng** nội dung `org/springframework/session/jdbc/schema-postgresql.sql` (chép nguyên văn từ jar
    `spring-session-jdbc`, ghi chú nguồn).
  - `application.yml`: bỏ dòng `spring.autoconfigure.exclude` (bật lại Spring Session JDBC), thêm
    `spring.session.timeout: 30d`, `server.servlet.session.cookie.{http-only: true, same-site: lax, secure: ${COOKIE_SECURE:false}}`.
  - `package-info.java`: `@ApplicationModule(displayName = "Identity")`.
  - `TokenPurpose` lưu bằng `AttributeConverter` sang chuỗi thường.
- [ ] **Step 4: Chạy, xác nhận pass** — cùng lệnh → PASS; `ModularityTests` vẫn pass (`backend/scripts/gradle-docker.sh test`).
- [ ] **Step 5: Commit** — `feat(identity): add user, identity and token schema with JDBC sessions`

---

### Task 2: Lõi bảo mật — đăng nhập, đăng xuất, `/me`, CSRF

**Files:**
- Create: `backend/src/main/java/app/recallo/identity/AuthUser.java`,
  `backend/src/main/java/app/recallo/identity/IdentityProperties.java`,
  `backend/src/main/java/app/recallo/identity/web/SecurityConfig.java` (chuyển từ `shared/web`),
  `backend/src/main/java/app/recallo/identity/web/AuthController.java`,
  `backend/src/main/java/app/recallo/identity/web/MeController.java`,
  `backend/src/main/java/app/recallo/identity/web/AuthDtos.java`,
  `backend/src/main/java/app/recallo/identity/application/LoginService.java`,
  `backend/src/main/java/app/recallo/identity/application/SessionLogin.java`,
  `backend/src/main/java/app/recallo/shared/web/RateLimiter.java`
- Delete: `backend/src/main/java/app/recallo/shared/web/SecurityConfig.java`
- Modify: `backend/build.gradle.kts` (thêm `com.bucket4j:bucket4j_jdk17-core`), `application.yml`,
  `backend/src/main/java/app/recallo/shared/web/ApiException.java` (field tùy chọn `Long retryAfterSeconds`),
  `backend/src/main/java/app/recallo/shared/web/GlobalExceptionHandler.java` (header `Retry-After`)
- Test: `backend/src/test/java/app/recallo/identity/IdentityTestSupport.java`,
  `backend/src/test/java/app/recallo/identity/web/LoginFlowTest.java`,
  `backend/src/test/java/app/recallo/identity/web/CsrfTest.java`,
  `backend/src/test/java/app/recallo/shared/web/RateLimiterTest.java`
- Modify test: `backend/src/test/java/app/recallo/shared/web/SecurityBaselineTest.java` (đổi package import nếu cần)

**Interfaces:**
- Consumes: Task 1 (`User`, `UserRepository`, `Emails`).
- Produces:
  - `public record AuthUser(UUID id, String email, String displayName) implements Principal, Serializable` —
    `getName()` trả `id.toString()` (để Spring Session đánh index theo người dùng).
  - `@ConfigurationProperties("app") record IdentityProperties(String baseUrl, Google google, Mail mail)` với
    `record Google(String clientId, String clientSecret)`, `record Mail(String from)`; yml:
    `app.base-url: ${APP_BASE_URL:http://localhost:5173}`, `app.google.client-id: ${GOOGLE_CLIENT_ID:}`,
    `app.google.client-secret: ${GOOGLE_CLIENT_SECRET:}`, `app.mail.from: ${MAIL_FROM:Recallo <no-reply@recallo.local>}`.
  - `SessionLogin.establish(AuthUser user, HttpServletRequest req, HttpServletResponse res)` — tạo
    `UsernamePasswordAuthenticationToken.authenticated(user, null, List.of())`, đổi session id
    (`req.changeSessionId()` nếu có session), lưu qua `SecurityContextRepository`. Dùng lại ở Task 5, 6, 7.
  - `LoginService.login(String email, String password): AuthUser` — ném `ApiException(401, INVALID_CREDENTIALS)`
    khi sai / không có mật khẩu; `ApiException(403, EMAIL_NOT_VERIFIED)` **chỉ khi mật khẩu đúng** nhưng chưa xác minh.
  - `RateLimiter.check(String key, Bandwidth... limits)` — ném `ApiException(429, RATE_LIMITED)`; header
    `Retry-After` (giây) do `GlobalExceptionHandler` thêm khi `ApiException` mang `retryAfterSeconds`
    (thêm field tùy chọn `Long retryAfterSeconds` vào `ApiException`). Bộ nhớ trong (Caffeine-free:
    `ConcurrentHashMap<String, Bucket>`), có comment "đổi sang Redis khi chạy nhiều bản sao".
  - DTO (`AuthDtos`): `LoginRequest(@Email @NotBlank String email, @NotBlank String password)`,
    `MeResponse(UUID id, String email, String displayName, boolean hasPassword, List<String> providers)`,
    `CsrfResponse(String headerName, String token)`, `ProvidersResponse(boolean google)`.
  - Endpoint: `GET /api/v1/auth/csrf` → `CsrfResponse`; `GET /api/v1/auth/providers` → `ProvidersResponse`
    (`google` = client-id không rỗng); `POST /api/v1/auth/login` → 200 `MeResponse`;
    `POST /api/v1/auth/logout` → 204 (hủy session, xóa cookie); `GET /api/v1/me` → `MeResponse` / 401.
  - SecurityConfig: `permitAll` cho `/actuator/health/**`, `/api/v1/auth/**`, `/oauth2/**`, `/login/oauth2/**`;
    còn lại `authenticated`. `csrf(c -> c.spa())` (cookie `XSRF-TOKEN`, header `X-XSRF-TOKEN`) cho **mọi**
    endpoint (bỏ dòng tắt CSRF của 01). `accessDeniedHandler` → 403 `CSRF_INVALID` khi là `CsrfException`.
    Tắt `formLogin`, `httpBasic`; `logout` tự viết trong controller.
  - Giới hạn đăng nhập: `RateLimiter.check("login:" + ip + ":" + email, 10 lần / 15 phút)`.
  - Test support (dùng lại ở mọi kế hoạch sau):
    `IdentityTestSupport.verifiedUser(UserRepository, PasswordEncoder, String email, String password): AuthUser`,
    `IdentityTestSupport.as(AuthUser): RequestPostProcessor` (gắn authentication + csrf, cho test MockMvc một request),
    `IdentityTestSupport.CookieClient` — `RestClient` trên cổng thật (`@LocalServerPort`) có kho cookie, tự lấy
    `XSRF-TOKEN` và gắn `X-XSRF-TOKEN`; `get(path)`, `post(path, jsonBody)` trả `ResponseEntity<String>`;
    `sessionId()` (giá trị cookie `SESSION`). **Test nào cần giữ phiên qua nhiều request dùng `CookieClient` với
    `@SpringBootTest(webEnvironment = RANDOM_PORT)`** — Spring Session dùng cookie `SESSION`, không dùng `MockHttpSession`.

- [ ] **Step 1: Viết test thất bại**

```java
// LoginFlowTest (@SpringBootTest(webEnvironment = RANDOM_PORT) @Import(TestcontainersConfig.class), dùng CookieClient)
@Test void dang_nhap_dung_tra_me_va_cookie_session() {
  verifiedUser("ngoc@gmail.com", "matkhau123");
  var login = client.post("/api/v1/auth/login", "{\"email\":\" Ngoc@Gmail.com \",\"password\":\"matkhau123\"}");
  assertThat(login.getStatusCode().value()).isEqualTo(200);
  assertThat(json(login)).containsEntry("email", "ngoc@gmail.com").containsEntry("hasPassword", true);
  assertThat(json(client.get("/api/v1/me"))).containsEntry("displayName", "Ngọc");
}
@Test void sai_mat_khau_va_email_khong_ton_tai_cung_mot_thong_bao() { /* cả hai → 401 INVALID_CREDENTIALS, detail "Email hoặc mật khẩu không đúng" */ }
@Test void chua_xac_minh_mat_khau_dung_tra_403_email_not_verified() { }
@Test void chua_xac_minh_mat_khau_sai_van_tra_401() { }
@Test void dang_xuat_xong_me_tra_401() { }
@Test void dang_nhap_doi_session_id() { /* id session trước và sau login khác nhau */ }
@Test void qua_10_lan_dang_nhap_tra_429_co_retry_after() { }
@Test void providers_google_false_khi_chua_cau_hinh() { mvc.perform(get("/api/v1/auth/providers")).andExpect(jsonPath("$.google").value(false)); }

// CsrfTest
@Test void post_khong_co_csrf_tra_403_csrf_invalid_json() {
  mvc.perform(post("/api/v1/auth/login").contentType(JSON).content("{}"))
    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
}
@Test void luong_spa_lay_cookie_roi_gui_header_thi_qua() {
  // GET /api/v1/auth/csrf → đọc cookie XSRF-TOKEN → POST /auth/login kèm cookie + header X-XSRF-TOKEN → không phải 403
}

// RateLimiterTest (thuần)
@Test void cho_phep_den_gioi_han_roi_nem_429() { }
@Test void khoa_khac_nhau_dem_rieng() { }
```

- [ ] **Step 2: Chạy, xác nhận thất bại** — `backend/scripts/gradle-docker.sh test --tests 'app.recallo.identity.web.*' --tests 'app.recallo.shared.web.*'` → FAIL.
- [ ] **Step 3: Cài đặt** theo Interfaces. IP lấy từ `request.getRemoteAddr()` (đã có `forward-headers-strategy`).
  `MeResponse.providers` = danh sách `provider` từ `UserIdentityRepository.findByUserId` (ví dụ `["google"]`).
  `/me` luôn đọc lại `User` từ DB theo `AuthUser.id` (không tin dữ liệu trong session); người dùng đã bị xóa → 401.
- [ ] **Step 4: Chạy, xác nhận pass** — `backend/scripts/gradle-docker.sh test` → tất cả pass (kể cả `SecurityBaselineTest`, `ModularityTests`).
- [ ] **Step 5: Commit** — `feat(identity): add session login, logout, me endpoint and SPA CSRF`

---

### Task 3: Token xác minh / đặt lại mật khẩu

**Files:**
- Create: `backend/src/main/java/app/recallo/identity/application/TokenService.java`,
  `backend/src/main/java/app/recallo/shared/TimeConfig.java` (`@Bean Clock clock()` = `Clock.systemUTC()`)
- Test: `backend/src/test/java/app/recallo/identity/application/TokenServiceTest.java`

**Interfaces:**
- Consumes: Task 1 (`AuthToken`, `AuthTokenRepository`, `TokenPurpose`).
- Produces:
  - `String TokenService.issue(UUID userId, TokenPurpose purpose)` — vô hiệu token cũ cùng mục đích
    (`invalidateActive`), sinh 32 byte `SecureRandom`, trả chuỗi base64url không padding, lưu SHA-256, hạn
    24 giờ (`VERIFY_EMAIL`) / 1 giờ (`RESET_PASSWORD`).
  - `UUID TokenService.consume(String rawToken, TokenPurpose purpose)` — tìm theo hash, kiểm tra đúng mục đích,
    chưa dùng, chưa hết hạn; đánh dấu `usedAt`; ngược lại ném `ApiException(400, TOKEN_INVALID)`.
  - Mọi thời điểm lấy từ bean `java.time.Clock` (`TimeConfig`), để test điều khiển thời gian; các task sau cũng dùng bean này.

- [ ] **Step 1: Viết test thất bại** (`@SpringBootTest` + Testcontainers, `@MockitoBean Clock` hoặc `MutableClock` test)

```java
@Test void token_dung_mot_lan() { var t = tokens.issue(uid, VERIFY_EMAIL); assertThat(tokens.consume(t, VERIFY_EMAIL)).isEqualTo(uid);
  assertThatThrownBy(() -> tokens.consume(t, VERIFY_EMAIL)).hasFieldOrPropertyWithValue("code", "TOKEN_INVALID"); }
@Test void xac_minh_het_han_sau_24_gio() { /* issue, tiến đồng hồ 24h + 1s → TOKEN_INVALID; 23h59m → ok */ }
@Test void dat_lai_mat_khau_het_han_sau_1_gio() { }
@Test void sai_muc_dich_bi_tu_choi() { /* token VERIFY dùng cho RESET → TOKEN_INVALID */ }
@Test void phat_token_moi_vo_hieu_token_cu() { }
@Test void db_khong_luu_token_goc() { /* select token_hash → khác bytes của token gốc, dài 32 */ }
@Test void chuoi_rac_hoac_rong_bao_token_invalid() { /* "", "abc", null */ }
```

- [ ] **Step 2: Chạy, xác nhận thất bại** — `... test --tests '*TokenServiceTest'` → FAIL.
- [ ] **Step 3: Cài đặt** theo Interfaces.
- [ ] **Step 4: Chạy, xác nhận pass** — cùng lệnh → PASS.
- [ ] **Step 5: Commit** — `feat(identity): add single-use hashed verification and reset tokens`

---

### Task 4: Gửi email (mẫu tiếng Việt, gửi sau commit)

**Files:**
- Create: `backend/src/main/java/app/recallo/identity/application/AuthMailer.java`,
  `backend/src/main/resources/templates/mail/verify-email.html`, `.../verify-email.txt`,
  `.../reset-password.html`, `.../reset-password.txt`
- Test: `backend/src/test/java/app/recallo/identity/application/AuthMailerTest.java`,
  `backend/src/test/java/app/recallo/RecordingMailSender.java` (test config: `@TestConfiguration` với
  `@Bean @Primary JavaMailSender` ghi lại `MimeMessage` thay vì gửi)

**Interfaces:**
- Consumes: `IdentityProperties` (Task 2).
- Produces:
  - `void AuthMailer.sendVerification(String email, String displayName, String rawToken)` và
    `void AuthMailer.sendPasswordReset(String email, String displayName, String rawToken)`.
    Nếu đang trong transaction: đăng ký `TransactionSynchronization.afterCommit` rồi gửi trên executor riêng
    (`ThreadPoolTaskExecutor` 2 luồng, tên `mail-`); ngoài transaction: gửi trên executor ngay. Lỗi gửi chỉ log
    `WARN` (không ném). **Không** dùng sự kiện Modulith (token gốc sẽ bị lưu vào bảng `event_publication`).
  - Tiêu đề: "Xác minh email của bạn — Recallo", "Đặt lại mật khẩu — Recallo". `From` = `app.mail.from`.
    Email multipart (HTML + text). Nội dung có tên hiển thị, nút / liên kết, thời hạn ("Liên kết có hiệu lực
    trong 24 giờ." / "… trong 1 giờ."), dòng "Nếu bạn không yêu cầu, hãy bỏ qua email này."
  - `RecordingMailSender.messages(): List<MimeMessage>`, `clear()`, `awaitCount(int n, Duration timeout)`.

- [ ] **Step 1: Viết test thất bại**

```java
@Test void email_xac_minh_co_lien_ket_dung_va_tieng_viet() {
  mailer.sendVerification("ngoc@gmail.com", "Ngọc", "tok123");
  var msg = recorder.awaitCount(1, ofSeconds(5)).get(0);
  assertThat(msg.getSubject()).isEqualTo("Xác minh email của bạn — Recallo");
  assertThat(bodyText(msg)).contains("http://localhost:5173/verify-email?token=tok123", "24 giờ", "Ngọc");
}
@Test void email_dat_lai_mat_khau_co_lien_ket_va_han_1_gio() { }
@Test void trong_transaction_bi_rollback_thi_khong_gui() {
  tx.execute(s -> { mailer.sendVerification("a@b.com", "A", "t"); s.setRollbackOnly(); return null; });
  assertThat(recorder.awaitCount(0, ofMillis(500))).isEmpty();
}
@Test void chi_gui_sau_khi_commit() { /* trong tx: gửi → recorder vẫn rỗng trước commit; sau commit có 1 */ }
@Test void loi_smtp_khong_nem_ra_ngoai() { /* recorder.failNext(); sendVerification không ném */ }
```

- [ ] **Step 2: Chạy, xác nhận thất bại** — `... test --tests '*AuthMailerTest'` → FAIL.
- [ ] **Step 3: Cài đặt** theo Interfaces; mẫu Thymeleaf dùng biến `displayName`, `link`.
- [ ] **Step 4: Chạy, xác nhận pass** → PASS.
- [ ] **Step 5: Commit** — `feat(identity): send Vietnamese verification and reset emails after commit`

---

### Task 5: Đăng ký, xác minh email, gửi lại email

**Files:**
- Create: `backend/src/main/java/app/recallo/identity/UserRegistered.java`,
  `backend/src/main/java/app/recallo/identity/application/RegistrationService.java`,
  `backend/src/main/java/app/recallo/identity/web/RegistrationController.java`
- Modify: `AuthDtos.java`
- Test: `backend/src/test/java/app/recallo/identity/web/RegistrationFlowTest.java`

**Interfaces:**
- Consumes: Task 2 (`SessionLogin`, `RateLimiter`, `LoginService`), Task 3 (`TokenService`), Task 4 (`AuthMailer`).
- Produces:
  - `public record UserRegistered(UUID userId)` — phát bằng `ApplicationEventPublisher` khi tạo tài khoản
    (email hoặc Google); kế hoạch 03 nghe sự kiện này để tạo bộ từ "Từ của tôi".
  - `RegisterRequest(@Email String email, @Size(min=8,max=128) String password, @Size(min=1,max=60) String displayName)`
    (tên được `strip()`); `VerifyEmailRequest(@NotBlank String token)`; `EmailRequest(@Email String email)`.
  - `POST /api/v1/auth/register` → 201 `{ "email": "<đã chuẩn hóa>" }`, **không** đăng nhập; email trùng (kể cả
    khác hoa / chưa xác minh) → 409 `EMAIL_TAKEN`. Giới hạn 10 lần / giờ / IP.
  - `POST /api/v1/auth/verify-email` → đánh dấu xác minh, **đăng nhập luôn**, 200 `MeResponse`.
  - `POST /api/v1/auth/verify-email/resend` → luôn 202; chỉ gửi khi email tồn tại và chưa xác minh;
    giới hạn 1 / phút + 5 / giờ / email (vượt → 429).
  - `RegistrationService.register(RegisterRequest): String`, `verify(String token): AuthUser`,
    `resend(String email): void`.

- [ ] **Step 1: Viết test thất bại** (`RANDOM_PORT` + `CookieClient`, `@Import({TestcontainersConfig.class, RecordingMailSender.class})`)

```java
@Test void dang_ky_gui_email_xac_minh_chua_dang_nhap() {
  post("/api/v1/auth/register", "{\"email\":\"Ngoc@Gmail.com\",\"password\":\"matkhau123\",\"displayName\":\" Ngọc \"}")
    .andExpect(status().isCreated()).andExpect(jsonPath("$.email").value("ngoc@gmail.com"));
  assertThat(linkIn(recorder.awaitCount(1, ofSeconds(5)).get(0))).startsWith("http://localhost:5173/verify-email?token=");
  // user lưu với displayName "Ngọc", chưa xác minh; GET /me không có session → 401
}
@Test void dang_ky_phat_su_kien_user_registered() { /* @RecordApplicationEvents: đúng 1 UserRegistered(userId) */ }
@Test void dang_ky_trung_email_khac_hoa_tra_409() { }
@Test void du_lieu_sai_tra_400_kem_loi_tung_truong() {
  // email "abc", password "123", displayName "" → errors có field email/password/displayName với đúng thông báo tiếng Việt
}
@Test void xac_minh_dang_nhap_luon_va_lan_hai_bao_token_invalid() {
  // token từ email → POST verify-email → 200, session dùng được cho GET /me; POST lại cùng token → 400 TOKEN_INVALID
}
@Test void sau_xac_minh_dang_nhap_bang_mat_khau_duoc() { }
@Test void gui_lai_luon_202_ke_ca_email_khong_ton_tai_va_khong_gui_mail() { }
@Test void gui_lai_lan_hai_trong_mot_phut_tra_429() { }
@Test void gui_lai_lam_token_cu_het_hieu_luc() { }
```

- [ ] **Step 2: Chạy, xác nhận thất bại** — `... test --tests '*RegistrationFlowTest'` → FAIL.
- [ ] **Step 3: Cài đặt** theo Interfaces. Đăng ký trong một transaction: lưu `User`, `issue(VERIFY_EMAIL)`,
  `sendVerification`, publish `UserRegistered`.
- [ ] **Step 4: Chạy, xác nhận pass** — `backend/scripts/gradle-docker.sh test` → tất cả pass.
- [ ] **Step 5: Commit** — `feat(identity): add registration, email verification and resend`

---

### Task 6: Quên mật khẩu và đặt lại mật khẩu

**Files:**
- Create: `backend/src/main/java/app/recallo/identity/application/PasswordResetService.java`,
  `backend/src/main/java/app/recallo/identity/web/PasswordController.java`
- Modify: `AuthDtos.java`
- Test: `backend/src/test/java/app/recallo/identity/web/PasswordResetFlowTest.java`

**Interfaces:**
- Consumes: Task 2 (`SessionLogin`, `RateLimiter`), Task 3, Task 4; Spring Session
  `FindByIndexNameSessionRepository<? extends Session>`.
- Produces:
  - `ResetPasswordRequest(@NotBlank String token, @Size(min=8,max=128) String password)`.
  - `POST /api/v1/auth/password/forgot` `{email}` → luôn 202; gửi email khi tài khoản tồn tại (kể cả chỉ có Google,
    kể cả chưa xác minh); giới hạn 1 / phút + 5 / giờ / email.
  - `POST /api/v1/auth/password/reset` → đổi mật khẩu, `markEmailVerified` nếu chưa, **xóa mọi session khác** của
    người dùng (`findByPrincipalName(userId.toString())` rồi `deleteById`), đăng nhập phiên hiện tại, 200 `MeResponse`.
  - `PasswordResetService.forgot(String email)`, `reset(String token, String newPassword): AuthUser`,
    `revokeOtherSessions(UUID userId, String keepSessionId)` (dùng lại ở kế hoạch 07 khi đổi mật khẩu).

- [ ] **Step 1: Viết test thất bại**

```java
@Test void quen_mat_khau_luon_202_va_chi_gui_khi_ton_tai() { }
@Test void dat_lai_xong_dang_nhap_bang_mat_khau_moi_duoc_mat_khau_cu_khong() { }
@Test void dat_lai_xac_minh_luon_tai_khoan_chua_xac_minh() { }
@Test void dat_lai_huy_phien_dang_nhap_o_thiet_bi_khac() {
  // session A đăng nhập (GET /me 200) → reset qua session B → GET /me bằng session A: 401; bằng session B: 200
}
@Test void lien_ket_dat_lai_dung_lan_hai_bao_token_invalid() { }
@Test void mat_khau_moi_qua_ngan_tra_400() { }
@Test void quen_mat_khau_lan_hai_trong_mot_phut_tra_429() { }
```

  (Dùng hai `CookieClient` riêng làm "thiết bị A" và "thiết bị B".)

- [ ] **Step 2: Chạy, xác nhận thất bại** — `... test --tests '*PasswordResetFlowTest'` → FAIL.
- [ ] **Step 3: Cài đặt** theo Interfaces.
- [ ] **Step 4: Chạy, xác nhận pass** — `backend/scripts/gradle-docker.sh test` → tất cả pass.
- [ ] **Step 5: Commit** — `feat(identity): add forgot and reset password with session revocation`

---

### Task 7: Đăng nhập Google

**Files:**
- Create: `backend/src/main/java/app/recallo/identity/application/GoogleAccountService.java`,
  `backend/src/main/java/app/recallo/identity/application/GoogleProfile.java`,
  `backend/src/main/java/app/recallo/identity/web/GoogleOAuthConfig.java`,
  `backend/src/main/java/app/recallo/identity/web/GoogleLoginSuccessHandler.java`
- Modify: `SecurityConfig.java`, `AuthController.java` (providers)
- Test: `backend/src/test/java/app/recallo/identity/application/GoogleAccountServiceTest.java`,
  `backend/src/test/java/app/recallo/identity/web/GoogleLoginWebTest.java`

**Interfaces:**
- Consumes: Task 1, Task 2 (`SessionLogin`, `IdentityProperties`), Task 5 (`UserRegistered`).
- Produces:
  - `record GoogleProfile(String subject, String email, boolean emailVerified, String name)`.
  - `AuthUser GoogleAccountService.signIn(GoogleProfile p)` — `emailVerified == false` → `ApiException(403, "GOOGLE_EMAIL_NOT_VERIFIED", "Email Google chưa được xác minh")`.
    Thứ tự: (1) `(google, subject)` đã liên kết → người đó; (2) email chưa có → tạo `User` đã xác minh, không mật
    khẩu, tên = `name` (rỗng → phần trước `@`, cắt 60 ký tự), liên kết, publish `UserRegistered`;
    (3) email có tài khoản **đã xác minh** → liên kết; (4) email có tài khoản **chưa xác minh** → `removePassword`,
    `markEmailVerified`, liên kết, vô hiệu token xác minh cũ.
  - `GoogleOAuthConfig`: chỉ khi `app.google.client-id` không rỗng mới tạo `ClientRegistrationRepository`
    (`CommonOAuth2Provider.GOOGLE`, scope `openid email profile`,
    redirect URI = `app.base-url + "/login/oauth2/code/google"`). SecurityConfig bật `oauth2Login` **chỉ khi** bean
    này tồn tại (`ObjectProvider`), success handler `GoogleLoginSuccessHandler` (gọi `signIn`, rồi
    `SessionLogin.establish`, redirect `app.base-url + "/"`), failure → redirect `app.base-url + "/login?error=google"`.
  - `/api/v1/auth/providers` trả `google: true` khi đã cấu hình.

- [ ] **Step 1: Viết test thất bại**

```java
// GoogleAccountServiceTest
@Test void lan_dau_tao_tai_khoan_da_xac_minh_khong_mat_khau_va_phat_su_kien() { }
@Test void dang_nhap_lai_bang_subject_da_lien_ket() { }
@Test void email_da_xac_minh_thi_lien_ket_giu_mat_khau() { }
@Test void email_chua_xac_minh_bi_xoa_mat_khau_roi_lien_ket() {   // chặn chiếm tài khoản
  // user "nannhan@gmail.com" chưa xác minh, có mật khẩu kẻ xấu đặt → signIn → hasPassword false, verified true,
  // LoginService.login("nannhan@gmail.com", <mật khẩu kẻ xấu>) → 401 INVALID_CREDENTIALS
}
@Test void email_google_chua_xac_minh_bi_tu_choi() { }
@Test void ten_rong_dung_phan_truoc_a_cong() { }

// GoogleLoginWebTest
// (a) không cấu hình: /api/v1/auth/providers → google false; GET /oauth2/authorization/google → 401/404, không 500
// (b) @TestPropertySource(app.google.client-id=test-id, client-secret=test-secret):
//     providers → true; GET /oauth2/authorization/google → 302, Location bắt đầu "https://accounts.google.com/o/oauth2/v2/auth"
//     và chứa "redirect_uri=http%3A%2F%2Flocalhost%3A5173%2Flogin%2Foauth2%2Fcode%2Fgoogle"
// (c) gọi trực tiếp GoogleLoginSuccessHandler với OAuth2AuthenticationToken(DefaultOidcUser claims sub/email/email_verified/name)
//     → redirect "http://localhost:5173/", SecurityContext trong session có principal AuthUser
```

- [ ] **Step 2: Chạy, xác nhận thất bại** — `... test --tests '*Google*'` → FAIL.
- [ ] **Step 3: Cài đặt** theo Interfaces.
- [ ] **Step 4: Chạy, xác nhận pass** — `backend/scripts/gradle-docker.sh test` → tất cả pass.
- [ ] **Step 5: Commit** — `feat(identity): add Google sign-in with safe account linking`

---

### Task 8: Hợp đồng OpenAPI và client API cho frontend

**Files:**
- Create: `backend/src/test/java/app/recallo/OpenApiContractTest.java`, `frontend/src/lib/api/openapi.json`
  (sinh ra), `frontend/src/lib/api/schema.d.ts` (sinh ra), `frontend/src/lib/api/client.ts`,
  `frontend/src/lib/api/errors.ts`, `frontend/src/features/auth/use-me.ts`,
  `frontend/src/features/auth/RequireAuth.tsx`, `frontend/src/test/server.ts` (MSW)
- Modify: `backend/src/main/resources/application.yml` (`springdoc.writer-with-order-by-keys: true`),
  `frontend/package.json` (script `api:gen`), `frontend/vitest.setup.ts`, `frontend/src/app/providers.tsx`,
  `frontend/src/app/router.tsx`, `frontend/src/app/layout/AccountMenu.tsx`, `.github/workflows/ci.yml`
- Test: `frontend/src/lib/api/client.test.ts`, `frontend/src/features/auth/RequireAuth.test.tsx`,
  `frontend/src/app/layout/AppShell.test.tsx` (cập nhật: render khi đã đăng nhập, đăng xuất)

**Interfaces:**
- Consumes: mọi endpoint Task 2, 5, 6, 7.
- Produces:
  - `OpenApiContractTest`: lấy `/api/v1/openapi.json` bằng MockMvc, so với `../frontend/src/lib/api/openapi.json`
    (so JSON đã parse); khi biến môi trường `UPDATE_OPENAPI=1` thì ghi đè file rồi pass.
    Lệnh cập nhật: `UPDATE_OPENAPI=1 backend/scripts/gradle-docker.sh test --tests '*OpenApiContractTest'`
    (script cần truyền biến này vào container: thêm `-e UPDATE_OPENAPI`).
  - `npm run api:gen` = `openapi-typescript src/lib/api/openapi.json -o src/lib/api/schema.d.ts`.
  - `client.ts`: `export const api = createClient<paths>({ baseUrl: '' })` (openapi-fetch) + middleware:
    gắn `X-XSRF-TOKEN` (đọc cookie `XSRF-TOKEN`) cho method khác GET/HEAD; nếu chưa có cookie thì gọi
    `GET /api/v1/auth/csrf` trước; gặp 403 `CSRF_INVALID` → lấy lại token và **thử lại đúng một lần**.
  - `errors.ts`: `class ApiError extends Error { status: number; code: string; fieldErrors: Record<string, string> }`,
    `async function unwrap<T>(res: { data?: T; error?: unknown; response: Response }): Promise<T>` ném `ApiError`.
    Lỗi mạng → `ApiError(status 0, code "NETWORK", "Không kết nối được máy chủ")`.
  - `useMe(): UseQueryResult<Me | null>` — key `['me']`, 401 → `null`, `retry: false`.
  - `<RequireAuth>`: đang tải → khung xương (skeleton) toàn trang; `null` → `<Navigate to={"/login?next=" + encodeURIComponent(path + search)} replace />`.
  - Router: phần `AppShell` bọc trong `RequireAuth`.
  - `AccountMenu`: avatar hiện chữ cái đầu của `displayName`, mục "Đăng xuất" gọi `POST /api/v1/auth/logout`,
    `queryClient.clear()`, chuyển về `/login`.
  - CI job frontend thêm bước: `npm run api:gen && git diff --exit-code src/lib/api` (sau `npm ci`).

- [ ] **Step 1: Viết test thất bại**

```ts
// client.test.ts (MSW)
it('POST gắn header X-XSRF-TOKEN từ cookie', async () => { document.cookie = 'XSRF-TOKEN=abc'; /* handler kiểm tra header === 'abc' */ })
it('chưa có cookie thì gọi /auth/csrf trước', async () => { })
it('403 CSRF_INVALID → lấy token mới và thử lại một lần', async () => { /* handler trả 403 lần đầu, 200 lần sau; gọi đúng 2 lần */ })
it('Problem Details → ApiError có code và fieldErrors', async () => {
  // 400 {code:'VALIDATION_FAILED', errors:[{field:'email', message:'Email không hợp lệ'}]}
  await expect(unwrap(await api.POST('/api/v1/auth/register', { body }))).rejects.toMatchObject({ code: 'VALIDATION_FAILED', fieldErrors: { email: 'Email không hợp lệ' } })
})
it('lỗi mạng → ApiError NETWORK', async () => { })

// RequireAuth.test.tsx
it('chưa đăng nhập → chuyển tới /login?next=%2Fdecks%3Fq%3D1', async () => { })
it('đã đăng nhập → hiện nội dung', async () => { })
// AppShell.test.tsx: thêm handler /api/v1/me trả user; thêm test 'đăng xuất → gọi API và về /login'
```

- [ ] **Step 2: Chạy, xác nhận thất bại** — `cd frontend && npx vitest run` và
  `backend/scripts/gradle-docker.sh test --tests '*OpenApiContractTest'` → FAIL.
- [ ] **Step 3: Cài đặt** — `npm install openapi-fetch` và `npm install -D openapi-typescript msw`; sinh
  `openapi.json` bằng lệnh cập nhật ở trên, rồi `npm run api:gen`; viết code theo Interfaces.
- [ ] **Step 4: Chạy, xác nhận pass** — `backend/scripts/gradle-docker.sh test` và
  `cd frontend && npm run api:gen && git diff --exit-code src/lib/api && npm test && npm run typecheck && npm run lint` → pass.
- [ ] **Step 5: Commit** — `feat(frontend): add typed API client with CSRF handling and route guard`

---

### Task 9: Trang đăng nhập, đăng ký, xác minh email

**Files:**
- Create: `frontend/src/features/auth/AuthLayout.tsx`, `LoginPage.tsx`, `RegisterPage.tsx`,
  `VerifyEmailSentPage.tsx`, `VerifyEmailPage.tsx`, `GoogleButton.tsx`, `use-cooldown.ts`, `schemas.ts`
  (tất cả trong `frontend/src/features/auth/`), shadcn `input`, `label`, `card`, `alert`, `separator`
- Modify: `frontend/src/app/router.tsx`
- Test: `frontend/src/features/auth/LoginPage.test.tsx`, `RegisterPage.test.tsx`, `VerifyEmailPage.test.tsx`

**Interfaces:**
- Consumes: Task 8 (`api`, `unwrap`, `ApiError`, `useMe`).
- Produces:
  - Route công khai (ngoài `RequireAuth`, bọc `AuthLayout` — thẻ giữa trang, logo Recallo, khẩu hiệu
    "Gõ để nhớ, nhớ để dùng"): `/login`, `/register`, `/verify-email/sent?email=`, `/verify-email?token=`.
    Đã đăng nhập mà mở `/login` hoặc `/register` → chuyển về `/`.
  - `schemas.ts` (zod, thông báo giống backend): `loginSchema`, `registerSchema`, `emailSchema`, `passwordSchema`.
  - `useCooldown(seconds: number): { remaining: number; start(): void }`.
  - LoginPage (bố cục §11 spec): nút Google (chỉ khi `GET /auth/providers` → `google`), dấu phân cách "hoặc",
    Email, Mật khẩu (nút hiện / ẩn có `aria-label` "Hiện mật khẩu" / "Ẩn mật khẩu"), liên kết "Quên mật khẩu?",
    nút "Đăng nhập", "Chưa có tài khoản? Đăng ký". Thành công → `setQueryData(['me'])`, chuyển tới `next`
    (chỉ chấp nhận đường dẫn bắt đầu bằng `/` và không bắt đầu bằng `//`, ngược lại `/`).
    `EMAIL_NOT_VERIFIED` → khung cảnh báo "Email chưa được xác minh" + nút "Gửi lại email" (đếm ngược 60 giây).
    `INVALID_CREDENTIALS` / `RATE_LIMITED` → hiện `detail`. `?error=google` → "Đăng nhập Google không thành công. Vui lòng thử lại."
  - RegisterPage: Tên hiển thị, Email, Mật khẩu (gợi ý "Ít nhất 8 ký tự"); lỗi field từ server hiện dưới ô;
    thành công → `/verify-email/sent?email=…`.
  - VerifyEmailSentPage: "Kiểm tra hộp thư của bạn", "Chúng tôi đã gửi liên kết xác minh tới <email>",
    nút "Gửi lại email" (đếm ngược 60 giây, hiển thị "Gửi lại email (45s)"), "Sai email? Đăng ký lại".
  - VerifyEmailPage: tự gọi `POST /auth/verify-email` một lần khi mở (chặn gọi đôi trong StrictMode bằng `useRef`);
    thành công → `setQueryData(['me'])`, toast "Email đã được xác minh", về `/`; `TOKEN_INVALID` → thẻ
    "Liên kết không hợp lệ hoặc đã hết hạn" + ô email và nút "Gửi liên kết mới"; nếu đang đăng nhập rồi thì thêm
    nút "Vào ứng dụng".

- [ ] **Step 1: Viết test thất bại** (MSW, `userEvent`)

```tsx
it('đăng nhập thành công chuyển tới next', async () => { /* /login?next=%2Fdecks → submit → ở /decks */ })
it('next là URL ngoài (//evil.com) thì về /', async () => { })
it('sai thông tin hiện "Email hoặc mật khẩu không đúng"', async () => { })
it('chưa xác minh hiện nút Gửi lại email, bấm xong bị khóa 60 giây', async () => { })
it('nút Google ẩn khi providers.google = false, hiện và trỏ tới /oauth2/authorization/google khi true', async () => { })
it('?error=google hiện thông báo lỗi Google', async () => { })
it('kiểm tra phía client: email sai định dạng hiện lỗi dưới ô, không gọi API', async () => { })
it('đăng ký: lỗi EMAIL_TAKEN hiện dưới ô email; thành công chuyển tới /verify-email/sent?email=…', async () => { })
it('xác minh: gọi API đúng một lần, thành công về /', async () => { })
it('xác minh: token hỏng hiện "Liên kết không hợp lệ hoặc đã hết hạn" và form gửi liên kết mới', async () => { })
it('ô nhập có nhãn hiển thị (getByLabelText) và nút hiện/ẩn mật khẩu có aria-label', async () => { })
```

- [ ] **Step 2: Chạy, xác nhận thất bại** — `cd frontend && npx vitest run src/features/auth` → FAIL.
- [ ] **Step 3: Cài đặt** — `npm install react-hook-form zod @hookform/resolvers`,
  `npx shadcn@latest add input label card alert separator`; trang theo Interfaces, dùng token màu (không mã màu).
- [ ] **Step 4: Chạy, xác nhận pass** — `npm test && npm run typecheck && npm run lint && npm run build` → pass.
- [ ] **Step 5: Commit** — `feat(frontend): add login, registration and email verification pages`

---

### Task 10: Trang quên / đặt lại mật khẩu

**Files:**
- Create: `frontend/src/features/auth/ForgotPasswordPage.tsx`, `ResetPasswordPage.tsx`
- Modify: `frontend/src/app/router.tsx`
- Test: `frontend/src/features/auth/PasswordPages.test.tsx`

**Interfaces:**
- Consumes: Task 8, Task 9 (`AuthLayout`, `schemas`, `useCooldown`).
- Produces:
  - `/forgot-password`: ô Email, nút "Gửi liên kết đặt lại"; sau khi gửi (202) luôn hiện "Nếu email tồn tại,
    chúng tôi đã gửi liên kết đặt lại mật khẩu." + đếm ngược 60 giây trước khi gửi lại; "Quay lại đăng nhập".
  - `/reset-password?token=`: ô "Mật khẩu mới", "Nhập lại mật khẩu" (không khớp → "Mật khẩu nhập lại không khớp"),
    nút "Đặt lại mật khẩu"; thành công → `setQueryData(['me'])`, toast "Đã đặt lại mật khẩu", về `/`;
    `TOKEN_INVALID` → thông báo + liên kết "Gửi liên kết mới" (`/forgot-password`). Thiếu `token` trong URL → như
    `TOKEN_INVALID`, không gọi API.

- [ ] **Step 1: Viết test thất bại**

```tsx
it('quên mật khẩu: luôn hiện thông báo trung lập và khóa nút 60 giây', async () => { })
it('đặt lại: hai mật khẩu không khớp hiện lỗi, không gọi API', async () => { })
it('đặt lại thành công về / và có toast', async () => { })
it('đặt lại: token hỏng hoặc thiếu hiện liên kết Gửi liên kết mới', async () => { })
```

- [ ] **Step 2: Chạy, xác nhận thất bại** — `npx vitest run src/features/auth/PasswordPages.test.tsx` → FAIL.
- [ ] **Step 3: Cài đặt** theo Interfaces.
- [ ] **Step 4: Chạy, xác nhận pass** — `npm test && npm run typecheck && npm run lint && npm run build` → pass.
- [ ] **Step 5: Commit** — `feat(frontend): add forgot and reset password pages`

---

### Task 11: Kiểm tra toàn luồng trên Docker và tài liệu

**Files:**
- Modify: `.env.example` (thêm `COOKIE_SECURE=false`, `MAIL_FROM=Recallo <no-reply@recallo.local>`),
  `docker-compose.yml` (truyền `COOKIE_SECURE`, `MAIL_FROM` cho backend), `README.md` (mục "Tài khoản dev":
  đăng ký → mở Mailpit `http://localhost:8125` → bấm liên kết), `CLAUDE.md` (module identity, `IdentityTestSupport`,
  mã lỗi auth), `docs/superpowers/plans/2026-12-19-recallo-roadmap.md` (ghi: `UserDeleted` chuyển sang kế hoạch 07;
  `AuthUser` implements `Principal`; `IdentityTestSupport`; `PasswordResetService.revokeOtherSessions`)

**Interfaces:**
- Consumes: tất cả task trước.
- Produces: tài liệu cập nhật; xác nhận luồng thật chạy được.

- [ ] **Step 1: Chạy stack** — `docker compose up -d --wait --force-recreate backend frontend` → 4 service healthy.
- [ ] **Step 2: Kiểm tra luồng bằng curl + Mailpit API** (script trong scratchpad, không commit):
  `GET /api/v1/auth/csrf` → `POST /api/v1/auth/register` → `GET http://localhost:8125/api/v1/messages` thấy email
  "Xác minh email của bạn — Recallo" → lấy token từ nội dung → `POST /api/v1/auth/verify-email` → `GET /api/v1/me` 200
  → `POST /api/v1/auth/logout` → `GET /api/v1/me` 401 → `POST /api/v1/auth/password/forgot` → email đặt lại → `POST
  /api/v1/auth/password/reset` → `POST /api/v1/auth/login` bằng mật khẩu mới 200.
  Expected: mọi bước đúng mã HTTP nêu trên.
- [ ] **Step 3: Kiểm tra Google** (chỉ khi người dùng xác nhận `.env` đã có `GOOGLE_CLIENT_ID`):
  `GET /api/v1/auth/providers` → `{"google":true}`; `curl -s -o /dev/null -w '%{redirect_url}' localhost:5173/oauth2/authorization/google`
  bắt đầu bằng `https://accounts.google.com/`. Đăng nhập Google thật do người dùng tự bấm trên trình duyệt.
- [ ] **Step 4: Chạy toàn bộ test** — `backend/scripts/gradle-docker.sh test` và
  `cd frontend && npm test && npm run typecheck && npm run lint && npm run build` → pass.
- [ ] **Step 5: Commit** — `docs: document dev account flow and identity module`

---

## Hoàn thành kế hoạch 02 khi

- Toàn bộ test backend + frontend pass; CI xanh trên PR `feat/plan-02-identity`.
- Trên `docker compose`: đăng ký → email trong Mailpit → bấm liên kết → vào app; đăng xuất; quên / đặt lại mật khẩu;
  mở `/decks` khi chưa đăng nhập → chuyển tới `/login?next=%2Fdecks` rồi quay lại sau khi đăng nhập.
- Nút Google hiện khi `.env` có `GOOGLE_CLIENT_ID`, ẩn khi không có; đăng nhập Google thật thành công (người dùng tự thử).
