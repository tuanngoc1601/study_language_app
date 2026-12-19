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
- Chữ trên giao diện, comment, tên test bằng **tiếng Việt**; tên biến / hàm / class bằng tiếng Anh.
- Quy tắc chi tiết theo vùng code: `.claude/rules/backend.md`, `frontend.md`, `database.md`.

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
