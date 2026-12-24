# Recallo 07 — Cài đặt: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Trang Cài đặt (`/settings`): đổi tên hiển thị, xem email, đổi / đặt mật khẩu, chọn giao diện sáng / tối /
theo hệ thống, xóa tài khoản (vùng nguy hiểm, xác nhận bằng cách gõ email).

**Architecture:** Backend thêm ba endpoint vào `identity` (`PATCH /me`, `PUT /me/password`, `DELETE /me`) trong
`MeController`. Logic ở `ProfileService.rename` và `AccountService` mới (`changePassword`, `delete`). Đổi mật khẩu hủy
các phiên khác bằng `PasswordResetService.revokeOtherSessions`. Xóa tài khoản xóa hàng `users` (mọi bảng dữ liệu đã
`on delete cascade`) và mọi phiên Spring Session của người đó. Frontend: `features/settings` gồm bốn khối (hồ sơ, mật
khẩu, giao diện, vùng nguy hiểm). Giao diện dùng `useTheme()` có sẵn từ kế hoạch 01. Không migration.

**Tech Stack:** Spring Boot 4.2, Spring Security, Spring Session JDBC (`FindByIndexNameSessionRepository`), Bucket4j
(`RateLimiter`); React 19, TanStack Query 5, react-hook-form + zod, shadcn/ui (`alert-dialog`, `radio-group`), MSW v3,
Vitest.

**Spec:** `docs/superpowers/specs/2026-12-19-recallo-design.md` (§6 "Bảo mật", "Xác minh email, quên mật khẩu, Google"
— tài khoản chỉ có Google đặt được mật khẩu trong Cài đặt; §7 ghi chú "Xóa tài khoản"; §9 `PATCH /me`,
`PUT /me/password`, `DELETE /me`; §11 "Design tokens" chế độ sáng / tối / hệ thống, "Cài đặt", "Quy tắc UX chung") ·
**Lộ trình:** `docs/superpowers/plans/2026-12-19-recallo-roadmap.md` (02 → 07)

## Global Constraints

- Nhánh `feat/plan-07-settings` từ `main` mới nhất. Commit tiếng Anh, Conventional Commits, scope `identity`,
  `frontend`, `docs` (`.claude/rules/git.md`), kết thúc bằng dòng `Co-Authored-By` của phiên.
- **Mọi định danh bằng tiếng Anh**, kể cả tên method test; tiếng Việt chỉ trong chuỗi hiển thị, `detail` lỗi,
  comment, `it('…')`, `@DisplayName` (`.claude/rules/naming.md`).
- Mã trong `identity.application` / `identity.web` không dùng từ module khác. Không thêm phụ thuộc mới giữa các module.
  `ModularityTests` xanh.
- Không migration mới. Xóa người dùng dựa vào `on delete cascade` sẵn có (`user_identities`, `auth_tokens`, `decks`,
  `entries`, `practice_sessions` → `practice_questions`).
- Tên hiển thị: `strip()` rồi 1–60 ký tự, lỗi "Tên hiển thị cần 1–60 ký tự" (giống đăng ký).
- Mật khẩu mới: `@ValidPassword` (8–128 ký tự, ≤ 72 byte UTF-8; "Mật khẩu cần 8–128 ký tự" / "Mật khẩu quá dài").
  Frontend dùng `passwordSchema` của `features/auth/schemas.ts`.
- Kiểm tra mật khẩu hiện tại (đổi mật khẩu, xóa tài khoản) giới hạn **10 lần / 15 phút / người dùng**, khóa
  `password-check:<userId>`, dùng chung cho cả hai endpoint, trừ lượt **trước** khi so mật khẩu (giống `LOGIN_LIMIT`).
  Hết lượt → `429 RATE_LIMITED`.
- API dưới `/api/v1`, mỗi endpoint có `@Operation(operationId = "...")` cố định. Đổi API thì cập nhật hợp đồng:
  `UPDATE_OPENAPI=1 backend/scripts/gradle-docker.sh test --tests '*OpenApiContractTest'` rồi
  `cd frontend && npm run api:gen`, commit `frontend/src/lib/api/openapi.json` và `schema.d.ts` trong cùng task.
- Test backend: test qua MockMvc dùng `IdentityTestSupport.as(user)`; test cần phiên thật (cookie `SESSION`, phiên
  khác bị hủy) dùng `CookieClient`. **Không trộn hai kiểu trong một lớp test.**
- Frontend: chỉ token màu, shadcn trong `src/components/ui` (thêm bằng `npx shadcn@latest add radio-group`), icon
  lucide, nhãn luôn hiện, lỗi ngay dưới ô, vùng chạm ≥ 44px, ô nhập 16px, mobile-first, `PageHeader` "Cài đặt",
  thao tác phá hủy có dialog nêu rõ hậu quả, toast ngắn sau khi lưu (`.claude/rules/frontend.md`, spec §11).
- Không đọc / in `.env`.

### Mã lỗi mới

| HTTP | `code` | `detail` |
|---|---|---|
| 403 | `WRONG_PASSWORD` | Mật khẩu hiện tại không đúng |

Đã có trong `CLAUDE.md` (mục identity). Validation (`VALIDATION_FAILED`, theo field): `displayName` "Tên hiển thị cần
1–60 ký tự"; `currentPassword` "Vui lòng nhập mật khẩu hiện tại"; `newPassword` theo `@ValidPassword`;
`confirmEmail` "Email không khớp"; `password` "Vui lòng nhập mật khẩu".

### Rulings đã chốt khi viết kế hoạch

1. **Xóa tài khoản luôn phải gõ đúng email** (spec §11). Tài khoản có mật khẩu phải nhập **thêm** mật khẩu (spec §9 cho
   phép "mật khẩu hoặc email"; chọn cả hai cho chắc). So email sau `Emails.normalize` (bỏ khoảng trắng, chữ thường).
2. **Không tạo sự kiện `UserDeleted`**: DB đã cascade toàn bộ dữ liệu, chưa module nào cần nghe. Task 5 cập nhật lộ
   trình (02 → 07) cho khớp.
3. **Đổi mật khẩu giữ phiên hiện tại**, hủy mọi phiên khác (spec §6 làm vậy khi đặt lại mật khẩu). Tài khoản chỉ có
   Google đặt mật khẩu lần đầu không cần `currentPassword`. Field đó có gửi thì cũng bị bỏ qua.
4. **Không gửi email thông báo** khi đổi mật khẩu / xóa tài khoản (spec không yêu cầu).
5. **Đổi tên không cập nhật `AuthUser` trong phiên**: `GET /me` luôn đọc lại DB (`ProfileService.find`), và không mã nào
   đọc `AuthUser.displayName()` để hiển thị.
6. **Giao diện chỉ lưu trên máy** (`localStorage`, như `ThemeProvider` hiện có). Không lưu lên server.

## Review Focus

1. **Tài khoản chỉ có Google đặt mật khẩu**: không có ô "Mật khẩu hiện tại"; đặt xong `hasPassword = true`, form đổi
   sang "Đổi mật khẩu", đăng nhập bằng email + mật khẩu mới được. Task 2 (`setsFirstPasswordForGoogleOnlyUser`),
   Task 4 (`đặt mật khẩu cho tài khoản Google`).
2. **Dò mật khẩu qua Cài đặt**: lần sai thứ 11 trong 15 phút (đổi mật khẩu + xóa tài khoản cộng chung) → 429, kể cả khi
   lần đó đúng. Task 3 (`passwordChecksShareRateLimit`).
3. **Phiên trên thiết bị khác**: đổi mật khẩu → phiên khác bị đăng xuất, phiên hiện tại vẫn dùng được; xóa tài khoản →
   mọi phiên (kể cả hiện tại) hết hiệu lực, cookie cũ gọi `/me` nhận 401. Task 2 (`changePasswordRevokesOtherSessions`),
   Task 3 (`deleteRevokesAllSessions`).
4. **Tên hiển thị chỉ toàn khoảng trắng / 61 ký tự / có dấu**: `"   "` và 61 ký tự → 400; `"  Ngọc  "` lưu thành
   `"Ngọc"`; avatar trong menu tài khoản đổi chữ cái ngay sau khi lưu. Task 1, Task 4.
5. **Gõ email xác nhận khác hoa / thường hoặc thừa khoảng trắng**: `" Ngoc@Gmail.com "` được chấp nhận; sai email thì
   nút xóa bị khóa và backend trả 400 `confirmEmail`. Task 3 (`deleteAcceptsEmailIgnoringCaseAndSpaces`), Task 5.

---

## File Structure

Backend (`backend/src/main/java/app/recallo/identity/`):

| File | Trách nhiệm |
|---|---|
| `web/MeController.java` | Thêm `PATCH /me`, `PUT /me/password`, `DELETE /me` |
| `web/AuthDtos.java` | Thêm `UpdateProfileRequest`, `ChangePasswordRequest`, `DeleteAccountRequest` |
| `application/ProfileService.java` | Thêm `rename` |
| `application/AccountService.java` | `changePassword`, `delete` (kiểm tra mật khẩu, giới hạn tần suất, hủy phiên) |
| `domain/User.java` | Thêm `rename` |

Frontend (`frontend/src/`):

| File | Trách nhiệm |
|---|---|
| `features/settings/api.ts` | `useUpdateProfile`, `useChangePassword`, `useDeleteAccount` |
| `features/settings/schemas.ts` | Schema zod của ba form |
| `features/settings/SettingsPage.tsx` | `/settings`, ghép các khối |
| `features/settings/ProfileSection.tsx` | Tên hiển thị, email (chỉ xem), cách đăng nhập |
| `features/settings/ThemeSection.tsx` | Sáng / Tối / Theo hệ thống |
| `features/settings/PasswordSection.tsx` | Đổi / đặt mật khẩu |
| `features/settings/DeleteAccountDialog.tsx` | Vùng nguy hiểm + dialog xác nhận |
| `components/ui/radio-group.tsx` | shadcn (sinh bằng CLI) |

Lệnh chung: backend `backend/scripts/gradle-docker.sh test --tests '<pattern>'`; frontend `cd frontend && npx vitest run <file>`.

---

### Task 1: Đổi tên hiển thị (`PATCH /me`)

**Files:**
- Modify: `identity/domain/User.java`, `identity/application/ProfileService.java`, `identity/web/AuthDtos.java`,
  `identity/web/MeController.java`
- Modify: `frontend/src/lib/api/openapi.json`, `frontend/src/lib/api/schema.d.ts` (sinh lại)
- Test: `backend/src/test/java/app/recallo/identity/web/MeControllerTest.java` (thêm case, dùng `as(user)` như hiện có)

**Interfaces:**
- Produces:
  - `User.rename(String displayName, Instant now)` (cập nhật `updatedAt`).
  - `ProfileService.rename(UUID userId, String displayName): Profile` (`@Transactional`; người dùng không còn → 401
    `UNAUTHENTICATED` như `GET /me`).
  - `AuthDtos.UpdateProfileRequest(@Size(min = 1, max = 60, message = "Tên hiển thị cần 1–60 ký tự") String
    displayName)`, compact constructor `strip()` (null → ""), giống `RegisterRequest`.
  - `PATCH /api/v1/me` body `UpdateProfileRequest` → 200 `MeResponse`, `operationId = "updateMe"`.

- [ ] **Step 1: Write the failing test**

```java
@Test void renamesAndReturnsProfile()          // PATCH {"displayName":"  Ngọc  "} → 200, displayName "Ngọc"; GET /me trả "Ngọc"
@Test void rejectsBlankOrTooLongName()         // "   " → 400 field displayName "Tên hiển thị cần 1–60 ký tự"; 61 ký tự → 400; 60 ký tự → 200
@Test void renameRequiresLogin()               // không đăng nhập → 401 UNAUTHENTICATED
```

- [ ] **Step 2: Run test to verify it fails**

Run: `backend/scripts/gradle-docker.sh test --tests 'app.recallo.identity.web.MeControllerTest'`
Expected: FAIL — `PATCH /api/v1/me` trả 405.

- [ ] **Step 3: Implement `User.rename`, `ProfileService.rename`, `UpdateProfileRequest`, endpoint**

- [ ] **Step 4: Run test, cập nhật hợp đồng OpenAPI**

Run: lệnh Step 2 → PASS; rồi `UPDATE_OPENAPI=1 backend/scripts/gradle-docker.sh test --tests '*OpenApiContractTest'`,
`cd frontend && npm run api:gen && npm run typecheck`.
Expected: PASS; `schema.d.ts` có `updateMe`, `UpdateProfileRequest`.

- [ ] **Step 5: Commit**

```bash
git add backend/src frontend/src/lib/api
git commit -m "feat(identity): rename display name"
```

---

### Task 2: Đổi / đặt mật khẩu (`PUT /me/password`)

**Files:**
- Create: `identity/application/AccountService.java`
- Modify: `identity/web/AuthDtos.java`, `identity/web/MeController.java`
- Modify: `frontend/src/lib/api/openapi.json`, `frontend/src/lib/api/schema.d.ts` (sinh lại)
- Test: `backend/src/test/java/app/recallo/identity/web/ChangePasswordApiTest.java` (MockMvc + `as(user)`),
  `backend/src/test/java/app/recallo/identity/web/ChangePasswordSessionTest.java` (`CookieClient`)

**Interfaces:**
- Consumes: `PasswordResetService.revokeOtherSessions(UUID userId, String keepSessionId)`, `RateLimiter.check`,
  `PasswordEncoder`, `User.changePassword(String hash, Instant now)`.
- Produces:
  - `AccountService` (`@Service`): `void changePassword(UUID userId, String currentPassword, String newPassword,
    String keepSessionId)` (`@Transactional`). Có mật khẩu: kiểm tra lượt (`password-check:<userId>`, 10 / 15 phút)
    → `currentPassword` rỗng → 400 field `currentPassword`; sai → 403 `WRONG_PASSWORD`. Không có mật khẩu: bỏ qua
    `currentPassword`, không trừ lượt. Rồi `changePassword(encode(newPassword))` và `revokeOtherSessions`.
  - Hằng `AccountService.PASSWORD_CHECK_LIMIT` (`Bandwidth` 10 / 15 phút, `refillIntervally`). Task 3 dùng lại hằng này.
  - `AuthDtos.ChangePasswordRequest(String currentPassword, @ValidPassword String newPassword)`.
  - `PUT /api/v1/me/password` → 204, `operationId = "changePassword"`; `keepSessionId` = `request.getSession(false)`
    id (không có phiên → `null`, không giữ phiên nào).

- [ ] **Step 1: Write the failing tests**

```java
// ChangePasswordApiTest
@Test void changesPasswordWithCurrentPassword()      // verifiedUser mật khẩu cũ → PUT {current đúng, new "matkhau-moi-123"} → 204;
                                                     // PasswordEncoder.matches(new, hash trong DB) true
@Test void rejectsWrongCurrentPassword()            // current sai → 403 WRONG_PASSWORD "Mật khẩu hiện tại không đúng"; hash không đổi
@Test void requiresCurrentPasswordWhenUserHasOne()  // current null → 400 field currentPassword
@Test void validatesNewPassword()                   // new "ngan" → 400 field newPassword "Mật khẩu cần 8–128 ký tự";
                                                    // 25 ký tự "ộ" (75 byte) → "Mật khẩu quá dài"
@Test void setsFirstPasswordForGoogleOnlyUser()     // user password_hash null + identity google → PUT {new} (không current) → 204;
                                                    // GET /me hasPassword true (Review Focus 1)

// ChangePasswordSessionTest (CookieClient)
@Test void changePasswordRevokesOtherSessions()     // đăng nhập 2 lần (phiên A, B) → A đổi mật khẩu → A GET /me 200; B GET /me 401;
                                                    // đăng nhập bằng mật khẩu mới 200, mật khẩu cũ 401 INVALID_CREDENTIALS (Review Focus 3)
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `backend/scripts/gradle-docker.sh test --tests 'app.recallo.identity.web.ChangePassword*'`
Expected: FAIL — `PUT /api/v1/me/password` trả 405.

- [ ] **Step 3: Implement `AccountService.changePassword`, `ChangePasswordRequest`, endpoint**

- [ ] **Step 4: Run tests, cập nhật hợp đồng OpenAPI**

Run: lệnh Step 2 → PASS; rồi lệnh OpenAPI như Task 1.
Expected: PASS; `schema.d.ts` có `changePassword`.

- [ ] **Step 5: Commit**

```bash
git add backend/src frontend/src/lib/api
git commit -m "feat(identity): change or set password from settings"
```

---

### Task 3: Xóa tài khoản (`DELETE /me`), tài liệu backend

**Files:**
- Modify: `identity/application/AccountService.java`, `identity/web/AuthDtos.java`, `identity/web/MeController.java`,
  `CLAUDE.md`
- Modify: `frontend/src/lib/api/openapi.json`, `frontend/src/lib/api/schema.d.ts` (sinh lại)
- Test: `backend/src/test/java/app/recallo/identity/web/DeleteAccountApiTest.java` (MockMvc + `as(user)`),
  `backend/src/test/java/app/recallo/identity/web/DeleteAccountSessionTest.java` (`CookieClient`)

**Interfaces:**
- Consumes: `AccountService.PASSWORD_CHECK_LIMIT` (Task 2), `FindByIndexNameSessionRepository` (như
  `PasswordResetService`), `Emails.normalize`, `SecurityContextLogoutHandler` (như `AuthController.logout`).
- Produces:
  - `AccountService.delete(UUID userId, String confirmEmail, String password)` (`@Transactional`). Thứ tự kiểm tra:
    1. `Emails.normalize(confirmEmail)` khác email → 400 field `confirmEmail` "Email không khớp".
    2. Có mật khẩu: kiểm tra lượt → `password` rỗng → 400 field `password` → sai → 403 `WRONG_PASSWORD`.
    3. `users.delete(user)`.
    4. Xóa **mọi** phiên `findByPrincipalName(userId.toString())`.
  - `AuthDtos.DeleteAccountRequest(String confirmEmail, String password)`.
  - `DELETE /api/v1/me` body `DeleteAccountRequest` → 204, `operationId = "deleteMe"`. Sau khi service thành công,
    controller gọi `logoutHandler.logout(...)` để hủy phiên hiện tại và xóa context.

- [ ] **Step 1: Write the failing tests**

```java
// DeleteAccountApiTest
@Test void deletesUserAndAllData()                   // A có deck, entry, practice_session + question, auth_token, user_identity;
                                                     // B có deck → DELETE {confirmEmail đúng, password đúng} → 204; đếm theo user_id của A ở
                                                     // users, decks, entries, practice_sessions, auth_tokens, user_identities = 0;
                                                     // practice_questions của phiên A = 0; deck của B còn
@Test void deleteAcceptsEmailIgnoringCaseAndSpaces() // confirmEmail " " + email.toUpperCase() + " " → 204 (Review Focus 5)
@Test void rejectsWrongConfirmEmail()                // email khác → 400 field confirmEmail "Email không khớp"; user còn
@Test void rejectsWrongPassword()                    // password sai → 403 WRONG_PASSWORD; thiếu → 400 field password; user còn
@Test void googleOnlyUserDeletesWithEmailOnly()      // password_hash null → {confirmEmail} → 204
@Test void passwordChecksShareRateLimit()            // 6 lần đổi mật khẩu sai + 4 lần xóa sai → lần xóa thứ 11 (mật khẩu đúng) → 429 RATE_LIMITED;
                                                     // user còn (Review Focus 2)

// DeleteAccountSessionTest (CookieClient)
@Test void deleteRevokesAllSessions()                // phiên A, B cùng user → A DELETE → 204; A GET /me 401; B GET /me 401; đăng nhập lại 401
                                                     // INVALID_CREDENTIALS (Review Focus 3)
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `backend/scripts/gradle-docker.sh test --tests 'app.recallo.identity.web.DeleteAccount*'`
Expected: FAIL — `DELETE /api/v1/me` trả 405.

- [ ] **Step 3: Implement `AccountService.delete`, `DeleteAccountRequest`, endpoint**

- [ ] **Step 4: Run tests, cập nhật hợp đồng OpenAPI**

Run: lệnh Step 2 → PASS; lệnh OpenAPI như Task 1; rồi `backend/scripts/gradle-docker.sh test` (toàn bộ).
Expected: BUILD SUCCESSFUL; `schema.d.ts` có `deleteMe`.

- [ ] **Step 5: Cập nhật tài liệu**

`CLAUDE.md`, mục "Module identity": một dòng về Cài đặt. Nội dung: `PATCH /me`, `PUT /me/password` (giữ phiên hiện tại,
hủy phiên khác), `DELETE /me` (gõ email + mật khẩu nếu có, cascade, hủy mọi phiên), giới hạn
`password-check:<userId>` 10 / 15 phút dùng chung.

- [ ] **Step 6: Commit**

```bash
git add backend/src frontend/src/lib/api CLAUDE.md
git commit -m "feat(identity): delete account with all data and sessions"
```

---

### Task 4: Frontend — trang Cài đặt: hồ sơ, giao diện, mật khẩu

**Files:**
- Create: `features/settings/api.ts`, `features/settings/schemas.ts`, `features/settings/ProfileSection.tsx`,
  `features/settings/ThemeSection.tsx`, `features/settings/PasswordSection.tsx`, `components/ui/radio-group.tsx`
  (`npx shadcn@latest add radio-group`)
- Modify: `features/settings/SettingsPage.tsx`
- Test: `features/settings/SettingsPage.test.tsx` (MSW + `Providers` + `createMemoryRouter`, như
  `features/overview/OverviewPage.test.tsx`; client `retry: false` cho case lỗi)

**Interfaces:**
- Consumes: `PATCH /me`, `PUT /me/password` (Task 1, 2); `useMe`, `ME_KEY`, `type Me` (`@/features/auth/use-me`);
  `TextField`, `PasswordField` (`@/features/auth/fields`); `passwordSchema` (`@/features/auth/schemas`);
  `useTheme`, `type Theme` (`@/app/theme`); `ApiError` (`fieldErrors`, `code`) (`@/lib/api/errors`).
- Produces:
  - `api.ts`: `useUpdateProfile()` (thành công → `setQueryData(ME_KEY, me)`), `useChangePassword()` (thành công →
    `invalidateQueries(ME_KEY)`), `useDeleteAccount()` (Task 5 dùng; body `{ confirmEmail, password? }`).
  - `schemas.ts`: `profileSchema` (`displayName` trim 1–60, "Tên hiển thị cần 1–60 ký tự");
    `passwordFormSchema(hasPassword: boolean)` gồm các field:
    - `currentPassword`: bắt buộc khi `hasPassword`, "Vui lòng nhập mật khẩu hiện tại".
    - `newPassword`: `passwordSchema`.
    - `confirmPassword`: khác `newPassword` thì báo "Mật khẩu nhập lại không khớp".
  - `SettingsPage`: `PageHeader` "Cài đặt", rồi lần lượt các khối "Hồ sơ", "Mật khẩu", "Giao diện" và vùng nguy hiểm.
    Vùng nguy hiểm là chỗ trống ở task này, Task 5 điền vào. Mỗi khối là `<section aria-labelledby>` có `<h2>`.
- Hồ sơ: ô "Tên hiển thị" (giá trị từ `useMe`), nút "Lưu" (khóa khi chưa đổi hoặc đang gửi), toast "Đã lưu tên hiển
  thị". "Email" hiển thị chỉ xem (không phải ô nhập). Có Google thì thêm dòng "Đã liên kết Google". Lỗi field từ
  server hiện dưới ô.
- Mật khẩu:
  - `hasPassword`: tiêu đề "Đổi mật khẩu", ba ô "Mật khẩu hiện tại", "Mật khẩu mới", "Nhập lại mật khẩu mới".
  - Không có mật khẩu: tiêu đề "Đặt mật khẩu", gợi ý "Tài khoản của bạn đăng nhập bằng Google. Đặt mật khẩu để đăng
    nhập bằng email.", không có ô mật khẩu hiện tại.
  - Ghi chú dưới nút: "Các thiết bị khác sẽ bị đăng xuất."
  - Thành công: toast "Đã đổi mật khẩu" (hoặc "Đã đặt mật khẩu") và xóa trắng form.
  - Lỗi `WRONG_PASSWORD`: hiện dưới ô mật khẩu hiện tại. `RATE_LIMITED`: hiện `Alert` với `detail` từ server.
- Giao diện: `RadioGroup` nhãn "Giao diện", lựa chọn "Sáng" (`light`), "Tối" (`dark`), "Theo hệ thống" (`system`),
  giá trị = `useTheme().theme`, chọn thì `setTheme`.

- [ ] **Step 1: Write the failing tests**

```ts
it('lưu tên hiển thị và cập nhật avatar')        // đổi ô thành "  Lan  " → Lưu → PATCH body { displayName: 'Lan' } (đã trim);
                                                   // toast "Đã lưu tên hiển thị"; useMe trả displayName mới (Review Focus 4)
it('báo lỗi tên rỗng ngay dưới ô')                // "   " → "Tên hiển thị cần 1–60 ký tự", không gửi request
it('hiện email chỉ xem và liên kết Google')       // text email, không có textbox Email; providers ['google'] → "Đã liên kết Google"
it('đổi mật khẩu và báo sai mật khẩu hiện tại')    // PUT trả 403 WRONG_PASSWORD → "Mật khẩu hiện tại không đúng" dưới ô hiện tại;
                                                   // lần sau 204 → toast "Đã đổi mật khẩu", các ô trống
it('kiểm tra nhập lại mật khẩu')                  // khác nhau → "Mật khẩu nhập lại không khớp", không gửi
it('đặt mật khẩu cho tài khoản Google')           // hasPassword false → heading "Đặt mật khẩu", không có ô "Mật khẩu hiện tại";
                                                   // PUT body không có currentPassword → toast "Đã đặt mật khẩu" (Review Focus 1)
it('chọn giao diện tối')                          // chọn radio "Tối" → document.documentElement có class "dark";
                                                   // localStorage 'recallo-theme' = 'dark'
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd frontend && npx vitest run src/features/settings`
Expected: FAIL — trang vẫn là "Đang xây dựng.".

- [ ] **Step 3: Thêm `radio-group`, implement `api.ts`, `schemas.ts`, ba khối, `SettingsPage`**

- [ ] **Step 4: Run tests to verify they pass**

Run: lệnh Step 2, rồi `npm run typecheck && npm run lint`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/features/settings frontend/src/components/ui/radio-group.tsx frontend/package.json frontend/package-lock.json
git commit -m "feat(frontend): add settings page for profile, password and theme"
```

---

### Task 5: Frontend — xóa tài khoản, kiểm tra toàn bộ, lộ trình

**Files:**
- Create: `features/settings/DeleteAccountDialog.tsx`
- Modify: `features/settings/SettingsPage.tsx`, `docs/superpowers/plans/2026-12-19-recallo-roadmap.md`
- Test: `features/settings/DeleteAccountDialog.test.tsx`

**Interfaces:**
- Consumes: `useDeleteAccount()` (Task 4); `useMe`, `ME_KEY`; `AlertDialog` (`@/components/ui/alert-dialog`).
- Vùng nguy hiểm:
  - Khối `<section>` tiêu đề "Xóa tài khoản", viền `border-destructive`, mô tả "Xóa vĩnh viễn tài khoản cùng toàn bộ bộ
    từ, từ và lịch sử luyện tập.".
  - Nút "Xóa tài khoản" (`variant="destructive"`) mở dialog. Tiêu đề dialog "Xóa tài khoản?", nội dung "Toàn bộ bộ từ,
    từ và lịch sử luyện tập sẽ bị xóa vĩnh viễn. Không thể hoàn tác.".
  - Ô "Gõ {email} để xác nhận". Có mật khẩu thì thêm ô "Mật khẩu".
  - Nút xác nhận "Xóa vĩnh viễn" chỉ mở khi email gõ khớp (trim, không phân biệt hoa thường) và (nếu có mật khẩu) ô
    mật khẩu không rỗng; khóa khi đang gửi. Nút "Hủy" đóng dialog.
  - Thành công: theo đúng thứ tự của `AccountMenu.logout`, tức `setQueryData(ME_KEY, null)`, rồi
    `navigate('/login', { replace: true })`, rồi `queryClient.clear()`. Sau đó toast "Đã xóa tài khoản".
  - Lỗi `WRONG_PASSWORD` hiện dưới ô mật khẩu. Lỗi `confirmEmail` / `RATE_LIMITED` hiện trong dialog. Dialog không
    tự đóng khi lỗi.

- [ ] **Step 1: Write the failing tests**

```ts
it('chỉ cho xóa khi gõ đúng email')               // email "ngoc@gmail.com": gõ "ngoc@gmail" → nút "Xóa vĩnh viễn" disabled;
                                                   // gõ " Ngoc@Gmail.com " + mật khẩu → enabled (Review Focus 5)
it('xóa tài khoản rồi về trang đăng nhập')        // DELETE body { confirmEmail: ' Ngoc@Gmail.com ', password: 'x' } → 204 →
                                                   // route /login hiện; toast "Đã xóa tài khoản"
it('báo sai mật khẩu và giữ dialog mở')           // 403 WRONG_PASSWORD → "Mật khẩu hiện tại không đúng" trong dialog; dialog còn mở
it('tài khoản Google chỉ cần gõ email')           // hasPassword false → không có ô "Mật khẩu"; gõ email → enabled; body không có password
it('hủy đóng dialog mà không gọi API')
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd frontend && npx vitest run src/features/settings/DeleteAccountDialog.test.tsx`
Expected: FAIL — không tìm thấy module `./DeleteAccountDialog`.

- [ ] **Step 3: Implement `DeleteAccountDialog`, nối vào `SettingsPage`**

- [ ] **Step 4: Cập nhật lộ trình**

Mục "02 → 03, 05, 06, 07": thay dòng `UserDeleted` bằng ruling 2 (không có sự kiện, dữ liệu xóa bằng cascade). Thêm
`AccountService` (`changePassword`, `delete`) và ba endpoint `/me`.

- [ ] **Step 5: Kiểm tra toàn bộ**

Run: `backend/scripts/gradle-docker.sh test`;
`cd frontend && npm test && npm run typecheck && npm run lint && npm run build`
Expected: tất cả xanh (lint chỉ còn cảnh báo fast-refresh có sẵn).

- [ ] **Step 6: Kiểm tra trên trình duyệt (docker compose)**

Thao tác này do controller làm. Mở http://localhost:5173/settings ở 375px và 1280px:
- đổi tên → avatar đổi chữ cái;
- chuyển Sáng / Tối / Theo hệ thống;
- đổi mật khẩu → tab ẩn danh đang đăng nhập bị đăng xuất;
- tạo tài khoản thử → xóa → về `/login`, đăng nhập lại báo sai.

Không cuộn ngang.

- [ ] **Step 7: Commit**

```bash
git add frontend/src/features/settings docs/superpowers/plans/2026-12-19-recallo-roadmap.md
git commit -m "feat(frontend): add account deletion to settings"
```
