# Recallo — Lộ trình triển khai

**Spec:** `docs/superpowers/specs/2026-12-19-recallo-design.md` (đã duyệt 2026-12-19)

Spec gồm nhiều phần độc lập nên được chia thành 8 kế hoạch. Mỗi kế hoạch kết thúc bằng phần mềm
chạy được, test được. Kế hoạch chi tiết của từng giai đoạn được viết **khi bắt đầu giai đoạn đó**, dựa
trên code thật đã có; tài liệu này cố định phạm vi và **giao diện giữa các giai đoạn** để chúng ghép
được với nhau.

| # | Kế hoạch | Phụ thuộc | Kết quả chạy được |
|---|---|---|---|
| 01 | Nền móng | — | `docker compose up` chạy Postgres + Mailpit + backend + frontend; khung giao diện 5 màn hình trống; CI xanh |
| 02 | Tài khoản | 01 | Đăng ký → xác minh email (Mailpit) → đăng nhập / đăng xuất; quên mật khẩu; Google; route được bảo vệ |
| 03 | Bộ từ & từ | 02 | CRUD bộ từ, CRUD từ, tìm kiếm, dán hàng loạt, cảnh báo trùng |
| 04 | Chấm điểm | 03 | Thư viện Java thuần: chấm điểm + hàng đợi hỏi lại, 61 case từ bản cũ pass |
| 05 | Luyện tập | 03, 04 | Thiết lập → câu hỏi → phản hồi → hỏi lại → "Tính là đúng" → kết quả → luyện lại câu sai |
| 06 | Lịch sử & Tổng quan | 05 | Trang Lịch sử (danh sách, chi tiết), trang Tổng quan (số liệu, biểu đồ 7 phiên) |
| 07 | Cài đặt | 02 | Đổi tên, đổi / đặt mật khẩu, giao diện sáng / tối, xóa tài khoản |
| 08 | Đóng gói | 01–07 | Image chạy thật, `docker-compose.prod.yml` chạy local, E2E Playwright đủ luồng chính trong CI |

Thứ tự thực hiện: 01 → 02 → 03 → 04 → 05 → 06 → 07 → 08 (07 có thể làm song song sau 02).

## Quy ước dùng chung cho mọi kế hoạch

- Thư mục: `backend/` (Gradle Kotlin DSL, package gốc `app.recallo`), `frontend/` (Vite + React + TS).
- Migration Flyway đánh số theo giai đoạn, **không sửa file đã commit**:
  `V1__extensions.sql` (01), `V2__identity.sql` (02), `V3__vocabulary.sql` (03),
  `V4__practice.sql` (05). Thay đổi sau đó: file số tiếp theo.
- API dưới `/api/v1`. Lỗi trả `application/problem+json` (RFC 9457) với thuộc tính bổ sung
  `code` (chuỗi IN_HOA, ví dụ `DECK_NAME_TAKEN`) và `errors: [{field, message}]` khi lỗi validation.
- ID là UUIDv7, sinh ở ứng dụng bằng `app.recallo.shared.Ids.newId(): UUID` (01).
- Chữ hiển thị cho người dùng bằng tiếng Việt; tên code bằng tiếng Anh.
- Mỗi commit kết thúc bằng dòng `Co-Authored-By` theo cấu hình phiên làm việc.

## Giao diện giữa các giai đoạn

Các tên dưới đây là cam kết: giai đoạn sau dùng đúng tên / kiểu này.

### 01 → mọi giai đoạn
- `app.recallo.shared.Ids.newId(): UUID` — UUIDv7.
- `app.recallo.shared.web.ApiProblem` — factory `ProblemDetail`:
  `static ProblemDetail of(HttpStatus status, String code, String detail)`.
- `app.recallo.shared.web.ApiException extends RuntimeException` — `(HttpStatus status, String code, String detail)`;
  `GlobalExceptionHandler` đổi thành Problem Details. `NotFoundException(String code)` là lớp con 404.
- Frontend: `AppShell` (layout), `navItems` (`src/app/layout/nav-items.ts`), `ThemeProvider` / `useTheme()`
  (`src/app/theme.tsx`), router trong `src/app/router.tsx` — giai đoạn sau thêm route vào mảng `appRoutes`.

### 02 → 03, 05, 06, 07
- `app.recallo.identity.AuthUser` — `record AuthUser(UUID id, String email, String displayName)`, lấy trong
  controller bằng `@AuthenticationPrincipal AuthUser user`. `AuthUser` implements `java.security.Principal`.
- `app.recallo.identity.IdentityTestSupport` (test): `verifiedUser(...)`, `as(user)` (MockMvc), `CookieClient` (request
  thật); không trộn `as()` và `CookieClient` trong một lớp test.
- `PasswordResetService.revokeOtherSessions(UUID userId, String | Collection<String> keepSessionIds)` — hủy các phiên
  khác của người dùng; kế hoạch 07 dùng khi đổi mật khẩu.
- Mật khẩu: 8–128 ký tự **và** ≤ 72 byte UTF-8 (giới hạn bcrypt). Cấu hình `server.forward-headers-strategy: native`.
- Sự kiện (Spring `ApplicationEvent`, phát sau commit):
  `app.recallo.identity.UserRegistered(UUID userId)` — phát khi tài khoản được tạo (email hoặc Google); nơi nghe
  phải là listener transactional / after-commit.
  Không có sự kiện `UserDeleted`: kế hoạch 07 xóa tài khoản bằng `AccountService.delete` (xóa hàng `users`, dữ liệu
  đi theo nhờ DB cascade nên không module nào cần listener).
- Kế hoạch 07 thêm `AccountService` (`changePassword`, `delete`) và ba endpoint `PATCH /me` (đổi tên), `PUT /me/password`,
  `DELETE /me`.
- Frontend: `src/lib/api/client.ts` export `api` (openapi-fetch, tự gắn header `X-XSRF-TOKEN`),
  `ApiError` (có `status`, `code`, `fieldErrors`); `useMe()` (TanStack Query, key `['me']`);
  `<RequireAuth>` bảo vệ route, chuyển về `/login?next=...` khi 401.
- Sinh kiểu TypeScript từ OpenAPI: lệnh `npm run api:gen` (định nghĩa ở 02); file sinh ra
  `frontend/src/lib/api/schema.d.ts` được commit; CI kiểm tra không lệch.

### 03 → 04, 05, 06
- `app.recallo.shared.text.Text` — hàm thuần dùng chung:
  `String normalize(String)`, `String stripDiacritics(String)`, `List<String> splitAnswers(String)`,
  `boolean hasAnswer(List<String>)`.
  Đã tạo ở kế hoạch 03 (`app.recallo.shared.text`); bản TypeScript tương ứng: `frontend/src/lib/text.ts` (phải giống hệt).
- Kế hoạch 03 **không** tạo `VocabularyApi`: nó chuyển sang kế hoạch 05 (cùng `Lang`, `Scope`, `Grade` — `Lang`/`Grade`
  tạo ở 04, `Scope` ở 05, đều trong `app.recallo.shared`). Bảng `entries` đã có sẵn cột `correct_count` / `wrong_count`.
- `app.recallo.vocabulary.VocabularyApi` (bean công khai cho module `practice`, tạo ở kế hoạch 05):
  - `List<PracticeEntry> findForPractice(UUID userId, Set<UUID> deckIds, Scope scope, ZoneId zone, Instant now)`
  - `List<PracticeEntry> findByIds(UUID userId, Collection<UUID> entryIds)` (dùng cho "Luyện lại câu sai")
  - `long countForPractice(UUID userId, Set<UUID> deckIds, Scope scope, ZoneId zone, Instant now)`
  - `void recordFirstGrade(UUID userId, UUID entryId, Grade grade)` — đúng: correct+1, sai: wrong+1, gần đúng: không đổi
  - `void acceptAnswer(UUID userId, UUID entryId, Lang lang, String typed, Optional<Grade> previousFirstGrade)`
  - `record PracticeEntry(UUID id, List<String> en, List<String> vi)`
  - `enum Scope { TODAY, WEEK, ALL, HARD }`, `enum Lang { EN, VI }` (trong `app.recallo.shared`).

### 04 → 05 (đã xong ở kế hoạch 04)
- Package `app.recallo.practice.domain.grading`:
  - `enum Grade { CORRECT, NEAR, WRONG }` (đặt trong `app.recallo.shared` để `vocabulary` dùng được)
  - `record DiffPart(String text, boolean changed)`, `record Diff(List<DiffPart> typed, List<DiffPart> answer)`
  - `record GradeResult(Grade grade, Optional<Diff> diff)`
  - `Grader.grade(String typed, List<String> answers, Lang lang): GradeResult`
  - `Grader.sessionScore(List<Grade> firstGrades): int` (0–100)
  - `RetryQueue.askAgain(boolean isFirstAttempt, Grade grade): boolean` — quy tắc hỏi lại
    (lần đầu: hỏi lại nếu WRONG; lần sau: hỏi lại nếu khác CORRECT).
- Nguồn để chuyển: `git show 0a4798c:src/lib/grading.ts`, `...:src/lib/grading.test.ts`,
  `...:src/lib/session.ts`, `...:src/lib/session.test.ts`, `...:src/lib/entries.ts`, `...:src/lib/entries.test.ts`.
- Kế hoạch 05 giới hạn `typed` **≤ 200 ký tự** (bằng giới hạn một đáp án, vì "Tính là đúng" thêm câu gõ vào đáp án).
- "Tính là đúng" phải giữ cả giới hạn **≤ 20 đáp án** mỗi bên (từ chối hoặc không thêm khi đã đủ): chi phí chấm
  tỉ lệ với độ dài câu gõ × số đáp án × số dạng viết tắt (đo trường hợp xấu nhất ~0,25 giây / lần chấm). Cân nhắc
  giới hạn tần suất endpoint trả lời.
  Ba case `session.test.ts` (xáo trộn, giới hạn số câu, phạm vi) chuyển ở kế hoạch 05.

### 05 → 06
- **Phiên được tính** = `status = 'finished'` và `answered_count > 0` (phiên dừng khi chưa trả lời câu nào vẫn được lưu
  nhưng không hiện ở đâu).
- `app.recallo.practice.PracticeApi` (kế hoạch 06): `record FinishedSession(UUID id, int score, Instant startedAt)`,
  `List<FinishedSession> recentFinished(UUID userId, int limit)` (mới nhất trước),
  `List<LocalDate> practiceDays(UUID userId, ZoneId zone)` (không trùng, giảm dần). `stats` còn dùng
  `VocabularyApi.countEntries(userId): EntryCounts(total, hard)`.
- Ruling 1: lịch sử ở `practice` (`GET /practice-sessions?page=&size=`; chi tiết dùng `GET /practice-sessions/{id}`),
  nên `PracticeApi` không có `listFinished` / `findDetail`.
- Ruling 2: không có sự kiện `PracticeSessionFinished` (chưa có listener; Tổng quan đọc trực tiếp qua `PracticeApi`).
- `stats` mở `GET /stats/overview?timeZone=` → `Overview(entryCount, hardCount, streakDays, recentScores)`.
