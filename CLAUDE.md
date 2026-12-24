# Recallo

Webapp giúp người Việt tự học từ vựng / câu tiếng Anh bằng cách **gõ đáp án** (khẩu hiệu "Gõ để nhớ, nhớ để
dùng"). Mỗi người có tài khoản riêng; dữ liệu lưu trên máy chủ.

- Thiết kế (nguồn chân lý): `docs/superpowers/specs/2026-12-19-recallo-design.md`
- Lộ trình 8 kế hoạch + giao diện giữa các giai đoạn: `docs/superpowers/plans/2026-12-19-recallo-roadmap.md`
- Mã PWA cũ (tham khảo khi chuyển logic chấm điểm): `git show 0a4798c:src/lib/<file>`

## Stack

- `backend/`: Java 25, Spring Boot 4.2, Gradle (Kotlin DSL), PostgreSQL 18, Flyway, Spring Security,
  Spring Modulith, Testcontainers.
- `frontend/`: React 19, Vite, TypeScript strict, Tailwind CSS v4, shadcn/ui (Radix), React Router,
  TanStack Query, Vitest + Testing Library, oxlint.
- `docker-compose.yml`: Postgres, Mailpit, backend, frontend cho môi trường dev.

## Lệnh

```bash
cp .env.example .env                 # lần đầu
docker compose up -d --wait          # app: http://localhost:5173 · Mailpit: http://localhost:8125 · API: :8081

backend/scripts/gradle-docker.sh test    # test backend không cần JDK (hoặc: cd backend && ./gradlew test)
cd frontend && npm test              # test frontend
cd frontend && npm run typecheck && npm run lint && npm run build
```

Trước khi báo xong: test backend + test, typecheck, lint, build frontend đều phải xanh.

## Cấu trúc

- `backend/src/main/java/app/recallo/<module>/` — modular monolith: `identity`, `vocabulary`, `practice`,
  `stats`, và `shared` (module mở: `Ids`, `web.ApiException`, `web.ApiProblem`, `SecurityConfig`).
- `backend/src/main/resources/db/migration/` — migration Flyway.
- `frontend/src/app/` — router (`appRoutes`), providers, theme, layout (`AppShell`, thanh bên, thanh dưới).
- `frontend/src/features/<tính năng>/` — trang và logic theo tính năng.
- `frontend/src/components/ui/` — thành phần shadcn. `frontend/src/styles/globals.css` — design tokens.

## Quy ước

- API dưới `/api/v1`; lỗi là Problem Details (`application/problem+json`) có thuộc tính `code`.
- Frontend gọi backend cùng origin (Vite proxy `/api`, `/oauth2`, `/login/oauth2`) — không cấu hình CORS.
- **Mọi định danh bằng tiếng Anh** (class, hàm, method test, biến, file, cột DB, API). Tiếng Việt chỉ trong chuỗi
  hiển thị, comment và mô tả test dạng chuỗi (`it('…')`, `@DisplayName`). Chi tiết: `.claude/rules/naming.md`.
- Đổi API thì cập nhật hợp đồng OpenAPI (dùng chung mọi module):
  `UPDATE_OPENAPI=1 backend/scripts/gradle-docker.sh test --tests '*OpenApiContractTest'` rồi
  `cd frontend && npm run api:gen` (commit cả `openapi.json` và `schema.d.ts`).
- Quy tắc chi tiết theo vùng code: `.claude/rules/backend.md`, `frontend.md`, `database.md`.

## Module identity (tài khoản)

- `app.recallo.identity`: gói gốc chỉ có `AuthUser` (principal, implements `Principal`), `UserRegistered`,
  `IdentityProperties`; phần còn lại nằm trong `application`, `domain`, `persistence`, `web` (không dùng từ module khác).
- Phiên là cookie `SESSION` (Spring Session JDBC, 30 ngày), CSRF dạng SPA (`GET /api/v1/auth/csrf` → header
  `X-XSRF-TOKEN`). Email gửi sau commit; `UserRegistered` chỉ nên được nghe bằng listener transactional / after-commit.
- Mã lỗi auth: `VALIDATION_FAILED` 400, `TOKEN_INVALID` 400, `UNAUTHENTICATED` 401, `INVALID_CREDENTIALS` 401,
  `EMAIL_NOT_VERIFIED` 403, `CSRF_INVALID` 403, `WRONG_PASSWORD` 403, `EMAIL_TAKEN` 409, `RATE_LIMITED` 429.
- Cài đặt: `PATCH /me` (đổi tên), `PUT /me/password` (đổi / đặt mật khẩu lần đầu cho tài khoản Google; giữ phiên hiện tại, hủy
  phiên khác), `DELETE /me` (gõ email xác nhận + mật khẩu nếu có; DB cascade, hủy mọi phiên). Kiểm tra mật khẩu hiện tại
  dùng chung giới hạn `password-check:<userId>` 10 lần / 15 phút (`AccountService.PASSWORD_CHECK_LIMIT`).
- Test: `IdentityTestSupport` (`verifiedUser`, `as(user)` cho MockMvc, `CookieClient` cho request thật qua cổng) và
  `RecordingMailSender` (bắt email gửi ra). **Không trộn `as()` và `CookieClient` trong một lớp test**: `csrf()` đổi
  kho token CSRF của filter nên làm hỏng request thật.

## Module vocabulary (bộ từ và từ)

- Backend `app.recallo.vocabulary` (gói `application`, `domain`, `persistence`, `web`) quản lý hai bảng: `decks`
  (bộ từ, tối đa 200 / người, tên duy nhất theo người, chuẩn NFC) và `entries` (từ: `en[]`, `vi[]`, `note`). Frontend
  nằm ở `frontend/src/features/decks`. Bộ mặc định "Từ của tôi" được tạo bất đồng bộ sau khi đăng ký (listener
  Modulith nghe `UserRegistered`).
- Bộ / từ không thuộc người dùng hoặc không tồn tại đều trả 404 (`DECK_NOT_FOUND`, `ENTRY_NOT_FOUND`), không lộ tồn tại.
- Mã lỗi: `DECK_NOT_FOUND` 404, `ENTRY_NOT_FOUND` 404, `DECK_NAME_TAKEN` 409, `DECK_LIMIT_REACHED` 409,
  `ENTRY_EXISTS` 409 (khôi phục từ đã có lại).
- `entries.en_keys` (đáp án tiếng Anh đã chuẩn hóa, GIN) dùng phát hiện trùng; `entries.search_text` (chữ đã gập dấu,
  GIN `gin_trgm_ops` nhờ extension `pg_trgm`) dùng tìm kiếm không dấu ("qua tao" thấy "quả táo").
- **`app.recallo.shared.text.Text` (backend) và `frontend/src/lib/text.ts` phải giữ giống hệt nhau** (normalize,
  stripDiacritics, splitAnswers, hasAnswer); đổi một bên phải đổi bên kia cùng test.
- Giới hạn: bulk tối đa 500 từ, phân trang `size` tối đa 100, `duplicates` nhận tối đa 200 đáp án và trả tối đa 10 kết quả.
- Mỗi endpoint có `@Operation(operationId = "...")` cố định (vd. `listDecks`, `bulkCreateEntries`); thêm endpoint thì
  đặt tên rồi cập nhật hợp đồng OpenAPI (mục Quy ước).

## Module practice (chấm điểm)

- `app.recallo.practice.domain.grading` là Java thuần, không phụ thuộc Spring, không trạng thái: `Grader` (`grade`,
  `typoLimit`, `sessionScore`), `RetryQueue.askAgain`, `CharDiff` (Levenshtein + diff), `EnglishForms` (khai triển
  viết tắt, tối đa 64 dạng). Chuyển nguyên hành vi từ `git show 0a4798c:src/lib/grading.ts`.
- `Grade` / `Lang` nằm ở `app.recallo.shared` để module khác dùng được. "Ký tự" luôn là code point Unicode.
- Tiếng Anh dùng Levenshtein có ngưỡng nên chi phí chấm tỉ lệ với độ dài: kế hoạch 05 phải giới hạn độ dài câu gõ.
- Phiên luyện tập (`practice_sessions` / `practice_questions`, kế hoạch 05): mỗi câu lưu **ảnh chụp** `prompt` + `answers`
  lúc tạo phiên nên chấm được cả khi từ bị sửa / xóa giữa chừng (bộ đếm bỏ qua từ đã mất). `queue_order` là hàng đợi hỏi
  lại (null = xong), `awaiting_next` = đang hiện phản hồi (tải lại trang dựng lại đúng màn hình).
- Mọi thao tác ghi trên phiên (`answer`, `accept`, `next`, `finish`) khóa hàng phiên `PESSIMISTIC_WRITE`; câu hỏi chỉ đọc
  sau khi giữ khóa. `practice` chỉ vào `vocabulary` qua `VocabularyApi` (`findForPractice`, `countForPractice`,
  `findByIds`, `recordFirstGrade`, `acceptAnswer`), không đụng repository của module khác.
- Mã lỗi luyện tập: `SESSION_NOT_FOUND` 404, `QUESTION_NOT_FOUND` 404, `NO_ENTRIES` 409, `SESSION_FINISHED` 409,
  `NOT_CURRENT_QUESTION` 409, `ALREADY_ANSWERED` 409, `NOT_ANSWERED` 409, `NOTHING_TO_ACCEPT` 409.
- Gửi câu trả lời và "Tính là đúng": 120 lần / phút / người dùng (`RateLimiter`, khóa `practice:<userId>`); câu gõ tối đa 200 ký tự.
- `StaleSessionCloser` (`@Scheduled` mỗi giờ) đóng phiên `in_progress` quá 24 giờ bằng cùng logic `finish`
  (`PracticeService.closeIfStale` khóa hàng rồi kiểm tra lại, mỗi phiên một transaction).

## Module stats (tổng quan)

- `app.recallo.stats` chỉ đọc qua `practice.PracticeApi` (`recentFinished`, `practiceDays`) và
  `vocabulary.VocabularyApi.countEntries`; `GET /api/v1/stats/overview?timeZone=` (`getOverview`), timeZone sai / thiếu → 400 `VALIDATION_FAILED`.
- "Phiên được tính" = `finished` và `answered_count > 0` (dùng cho lịch sử, điểm gần đây, chuỗi ngày). Ngày của phiên =
  ngày của `started_at` theo múi giờ người dùng (đổi sang `LocalDate` trong Java).
- Chuỗi ngày (`Streak.days`): đếm lùi các ngày liền nhau từ hôm nay, hoặc từ hôm qua nếu hôm nay chưa học; không có → 0.
  `recentScores` tối đa 7, cũ nhất trước.
- Lịch sử nằm ở `practice` (`GET /practice-sessions?page=&size=`), không ở `stats`.

## Quy trình

Dùng plugin **Superpowers**: brainstorming → writing-plans → TDD → verification-before-completion →
requesting-code-review. Kế hoạch 01 chạy inline; từ kế hoạch 02 chạy subagent-driven. Việc nhỏ (sửa chữ,
chỉnh style) không cần brainstorm / plan. UI dùng thêm skill `ui-ux-pro-max`, giữ đúng tokens trong spec.

## Cẩn thận

- **Không đọc / in nội dung `.env`** (chứa Google OAuth secret).
- Không sửa migration Flyway đã commit.
- Mọi truy vấn dữ liệu người dùng phải lọc theo `user_id`; không thuộc người dùng → 404.
- Máy dev có container dự án khác chiếm cổng 8080 / 1025 / 8025 — Recallo dùng 8081 / 8125 (đổi trong `.env`).

## Git

- Remote `git@github-personal:tuanngoc1601/study_language_app.git` (SSH alias tài khoản cá nhân).
- Tên nhánh **tiếng Anh**, dạng `<type>/<short-description>` (`feat`, `fix`, `refactor`, `chore`, `docs`,
  `test`); nhánh kế hoạch: `feat/plan-<NN>-<topic>`.
- Commit message **tiếng Anh**, theo Conventional Commits: `<type>(<scope>): <subject>`
  (ví dụ `feat(identity): add email verification endpoint`). Chi tiết: `.claude/rules/git.md`.
- Mỗi kế hoạch làm trên nhánh riêng, mở PR vào `main`; chỉ commit / push / merge khi được yêu cầu.
