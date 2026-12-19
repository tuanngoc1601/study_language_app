# Recallo 01 — Nền móng: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Thay app PWA cũ bằng monorepo mới (`backend/` Spring Boot + `frontend/` React) chạy đầy đủ bằng
`docker compose up`, có khung giao diện Recallo với design tokens, và CI xanh.

**Architecture:** Backend Spring Boot modular monolith (mới có module `shared`), bảo mật mặc định từ chối
mọi request trừ health check. Frontend Vite SPA với Tailwind v4 + shadcn/ui, layout thanh bên (máy tính) /
thanh dưới (điện thoại). Vite dev server proxy `/api`, `/oauth2`, `/login/oauth2` sang backend để cùng origin.

**Tech Stack:** Java 25, Spring Boot (bản ổn định mới nhất từ start.spring.io), Gradle Kotlin DSL, PostgreSQL 18,
Flyway, Spring Modulith, Testcontainers; React 19, Vite, TypeScript, Tailwind CSS v4, shadcn/ui, React Router,
TanStack Query, Vitest + Testing Library; Docker Compose, Mailpit, GitHub Actions.

**Spec:** `docs/superpowers/specs/2026-12-19-recallo-design.md` · **Lộ trình:** `docs/superpowers/plans/2026-12-19-recallo-roadmap.md`

## Global Constraints

- Java **25**; Spring Boot lấy bản ổn định mới nhất do start.spring.io trả về (phải ≥ 4.0). Không dùng bản SNAPSHOT / M / RC.
- Package gốc `app.recallo`, groupId `app`, artifactId `recallo`.
- Node ≥ 22.12 (máy hiện có Node 26); image Node trong Docker: `node:24-alpine`.
- Postgres image `postgres:18`; Mailpit image `axllent/mailpit`.
- Thư viện npm: chọn bản ổn định đã phát hành ≥ 2 tuần.
- API dưới `/api/v1`; lỗi là `application/problem+json` có thuộc tính `code`.
- Mọi chữ trên giao diện bằng tiếng Việt. Tên ứng dụng hiển thị: **Recallo**.
- Design tokens đúng giá trị §11 của spec (bảng sáng / tối). Font **Be Vietnam Pro** 400/500/600/700, tự host.
- Không commit bí mật. `.env` đã bị ignore; `.env.example` liệt kê đủ khóa với giá trị rỗng / mặc định dev.
- Mã cũ vẫn tra được bằng `git show 0a4798c:<đường dẫn>` (cần cho kế hoạch 03, 04).

## Review Focus

1. **Nháy màn hình sáng khi người dùng chọn tối** (tải trang lần đầu): class `dark` phải được đặt trên `<html>`
   trước khi React render → script inline trong `index.html`; test ở Task 5.
2. **`localStorage` bị chặn** (Safari riêng tư, cookie bị chặn): đọc / ghi theme ném lỗi không được làm trắng
   trang → bọc try/catch, test ở Task 5.
3. **Backend khởi động trước khi Postgres sẵn sàng** trong compose → crash vòng lặp: `depends_on` với
   `condition: service_healthy` + healthcheck `pg_isready`; kiểm tra ở Task 3.
4. **Thanh điều hướng dưới che nội dung cuối trang / vùng "home indicator" iPhone** → nội dung có
   `padding-bottom` ≥ chiều cao thanh + `env(safe-area-inset-bottom)`; test ở Task 6.
5. **Dấu tiếng Việt hiển thị bằng font dự phòng** (thiếu subset vietnamese) → import đúng file subset
   `vietnamese` của Be Vietnam Pro; kiểm tra ở Task 4.

---

### Task 1: Xóa mã nguồn bản cũ

**Files:**
- Delete: `src/`, `public/`, `index.html`, `package.json`, `package-lock.json`, `tsconfig.json`, `vite.config.ts`, `dist/`, `node_modules/`
- Modify: `README.md`
- Giữ nguyên: `.claude/`, `CLAUDE.md`, `docs/`, `.gitignore`

**Interfaces:**
- Consumes: —
- Produces: repo sạch, chỉ còn `docs/`, `.claude/`, `CLAUDE.md`, `README.md`, `.gitignore`.

- [ ] **Step 1: Xóa các file đã commit và thư mục build**

```bash
git rm -r -q src public index.html package.json package-lock.json tsconfig.json vite.config.ts
rm -rf dist node_modules
```

- [ ] **Step 2: Viết lại `README.md`** — tiêu đề `# Recallo`, một đoạn mô tả (lấy câu đầu §1 spec + khẩu hiệu
  "Gõ để nhớ, nhớ để dùng"), mục "Chạy local" để trống với dòng `Xem hướng dẫn sau khi hoàn thành kế hoạch 01.`

- [ ] **Step 3: Kiểm tra** — `git status --short` chỉ còn các dòng `D` cho file cũ, `M README.md`, và `?? .claude/`, `?? CLAUDE.md`.

- [ ] **Step 4: Commit**

```bash
git add -- README.md
git commit -m "Xóa mã nguồn bản PWA cũ (tra lại tại 0a4798c)" -- README.md src public index.html package.json package-lock.json tsconfig.json vite.config.ts
```

---

### Task 2: Khung backend Spring Boot

**Files:**
- Create: `backend/` (sinh từ start.spring.io), `backend/src/main/resources/application.yml`,
  `backend/src/main/resources/db/migration/V1__extensions.sql`,
  `backend/src/main/java/app/recallo/shared/Ids.java`,
  `backend/src/main/java/app/recallo/shared/web/ApiProblem.java`,
  `backend/src/main/java/app/recallo/shared/web/ApiException.java`,
  `backend/src/main/java/app/recallo/shared/web/NotFoundException.java`,
  `backend/src/main/java/app/recallo/shared/web/GlobalExceptionHandler.java`,
  `backend/src/main/java/app/recallo/shared/web/SecurityConfig.java`,
  `backend/src/main/java/app/recallo/shared/package-info.java`
- Test: `backend/src/test/java/app/recallo/TestcontainersConfig.java`,
  `backend/src/test/java/app/recallo/ApplicationTests.java`,
  `backend/src/test/java/app/recallo/ModularityTests.java`,
  `backend/src/test/java/app/recallo/shared/IdsTest.java`,
  `backend/src/test/java/app/recallo/shared/web/SecurityBaselineTest.java`

**Interfaces:**
- Consumes: —
- Produces: `Ids.newId(): UUID` (UUIDv7); `ApiProblem.of(HttpStatus, String code, String detail): ProblemDetail`;
  `ApiException(HttpStatus status, String code, String detail)`; `NotFoundException(String code)` (404, detail
  "Không tìm thấy"); `GlobalExceptionHandler` (`@RestControllerAdvice`) đổi `ApiException` và
  `MethodArgumentNotValidException` thành Problem Details (`errors: [{field, message}]`, code `VALIDATION_FAILED`);
  `TestcontainersConfig` (`@TestConfiguration` với `@Bean @ServiceConnection PostgreSQLContainer` image `postgres:18`)
  để mọi test tích hợp sau import.

- [ ] **Step 1: Chuẩn bị JDK để chạy test**

  Kiểm tra `java -version`. Nếu chưa có JDK 25: **hỏi người dùng** trước khi cài, đề xuất
  `brew install --cask temurin@25`. (Testcontainers cần Docker đang chạy.)

- [ ] **Step 2: Sinh project**

```bash
curl -fsSL https://start.spring.io/starter.zip \
  -d type=gradle-project-kotlin -d language=java -d javaVersion=25 \
  -d groupId=app -d artifactId=recallo -d name=recallo -d packageName=app.recallo \
  -d dependencies=web,security,oauth2-client,data-jpa,postgresql,flyway,validation,actuator,session-jdbc,mail,thymeleaf,modulith,devtools,testcontainers \
  -o /tmp/recallo-backend.zip && mkdir backend && unzip -q /tmp/recallo-backend.zip -d backend
```

  Nếu start.spring.io từ chối một id dependency: tra id đúng bằng `curl -s https://start.spring.io/dependencies | jq '.dependencies | keys'`
  và thay. Ghi lại phiên bản Spring Boot trong `backend/build.gradle.kts` vào thông điệp commit.
  Thêm thủ công: `org.springdoc:springdoc-openapi-starter-webmvc-ui` (bản tương thích Spring Boot đã sinh),
  `com.github.f4b6a3:uuid-creator` (UUIDv7).

- [ ] **Step 3: Cấu hình `application.yml`** (thay `application.properties`)

  - `spring.datasource.url: ${DB_URL:jdbc:postgresql://localhost:5432/recallo}`, user / password
    `${DB_USER:recallo}` / `${DB_PASSWORD:recallo}`.
  - `spring.jpa.open-in-view: false`, `spring.jpa.hibernate.ddl-auto: validate`.
  - `spring.session.jdbc.initialize-schema: never` (bảng phiên sẽ tạo bằng Flyway ở kế hoạch 02),
    `spring.session.store-type`: để mặc định nhưng **tắt auto-config Spring Session trong 01** bằng
    `spring.autoconfigure.exclude` cho session JDBC (bật lại ở 02).
  - `spring.mail.host: ${MAIL_HOST:localhost}`, `port: ${MAIL_PORT:1025}`.
  - `server.forward-headers-strategy: framework`.
  - `management.endpoints.web.exposure.include: health`, `management.endpoint.health.probes.enabled: true`.
  - `springdoc.api-docs.path: /api/v1/openapi.json`, `springdoc.swagger-ui.enabled: false`.
  - OAuth2 Google: **chưa cấu hình trong 01** (kế hoạch 02).

- [ ] **Step 4: Viết test thất bại**

```java
// IdsTest
@Test void sinh_uuid_version_7() { assertThat(Ids.newId().version()).isEqualTo(7); }
@Test void uuid_tang_dan_theo_thoi_gian() {
  UUID a = Ids.newId(); UUID b = Ids.newId();
  assertThat(a.toString().compareTo(b.toString())).isLessThan(0);
}

// ApplicationTests  (@SpringBootTest @Import(TestcontainersConfig.class))
@Test void context_khoi_dong_va_flyway_chay() { /* context load */ }
@Autowired JdbcTemplate jdbc;
@Test void extension_citext_da_bat() {
  assertThat(jdbc.queryForObject("select count(*) from pg_extension where extname='citext'", Integer.class)).isEqualTo(1);
}

// ModularityTests
@Test void ranh_gioi_module_hop_le() { ApplicationModules.of(RecalloApplication.class).verify(); }

// SecurityBaselineTest (@SpringBootTest(webEnvironment=RANDOM_PORT) @AutoConfigureMockMvc @Import(TestcontainersConfig.class))
@Test void health_mo_cong_khai() throws Exception {
  mvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
}
@Test void api_chua_dang_nhap_tra_401_problem_json() throws Exception {
  mvc.perform(get("/api/v1/me"))
     .andExpect(status().isUnauthorized())
     .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
     .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
}
@Test void actuator_khac_bi_chan() throws Exception {
  mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
}
```

- [ ] **Step 5: Chạy test, xác nhận thất bại** — `cd backend && ./gradlew test` → FAIL (thiếu `Ids`, `TestcontainersConfig`,
  migration, security entry point).

- [ ] **Step 6: Cài đặt**
  - `V1__extensions.sql`: `create extension if not exists citext;`
  - `Ids.newId()`: `UuidCreator.getTimeOrderedEpoch()`.
  - `ApiProblem`, `ApiException`, `NotFoundException`, `GlobalExceptionHandler` theo Interfaces.
  - `SecurityConfig`: `SecurityFilterChain` — `permitAll` cho `/actuator/health/**`, `authenticated` cho mọi thứ
    còn lại; `authenticationEntryPoint` ghi Problem Details 401 `code=UNAUTHENTICATED`,
    `detail="Bạn cần đăng nhập"`; tắt `formLogin`, `httpBasic`. CSRF tạm tắt cho `/api/**` **chỉ trong 01**
    (bật ở 02, ghi chú TODO có số kế hoạch).
  - `shared/package-info.java`: `@ApplicationModule(type = Type.OPEN)` để module khác dùng mọi package của `shared`.

- [ ] **Step 7: Chạy test, xác nhận pass** — `./gradlew test` → BUILD SUCCESSFUL, 8 test pass.

- [ ] **Step 8: Commit**

```bash
git add -- backend
git commit -m "Dựng khung backend Spring Boot <phiên bản> (Java 25, Flyway, Modulith, Testcontainers)" -- backend
```

---

### Task 3: Môi trường dev bằng Docker Compose

**Files:**
- Create: `docker-compose.yml`, `.env.example`, `backend/.dockerignore`
- Modify: `.gitignore` (thêm `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`)

**Interfaces:**
- Consumes: backend Task 2 (`./gradlew bootRun`), frontend Task 4 (`npm run dev`).
- Produces: services `db`, `mail`, `backend`, `frontend`; cổng host 5432, 1025, 8025, 8080, 5173.
  Biến môi trường backend: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `MAIL_HOST`, `MAIL_PORT`, `APP_BASE_URL`,
  `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` (hai biến Google có thể rỗng).

> Task này viết compose cho cả `frontend`; chạy kiểm tra đầy đủ sau Task 4. Nếu làm Task 3 trước Task 4,
> tạm comment service `frontend` rồi bỏ comment ở cuối Task 4.

- [ ] **Step 1: Viết `docker-compose.yml`**
  - `db`: `postgres:18`, env `POSTGRES_DB/USER/PASSWORD` từ `${DB_USER:-recallo}`…, volume `db-data`,
    healthcheck `pg_isready -U recallo -d recallo` (interval 2s, retries 30).
  - `mail`: `axllent/mailpit`, ports `1025:1025`, `8025:8025`.
  - `backend`: image `eclipse-temurin:25-jdk`, `working_dir: /workspace`, volumes `./backend:/workspace`,
    `gradle-cache:/root/.gradle`, command `./gradlew bootRun --no-daemon`, ports `8080:8080`,
    `env_file: { path: .env, required: false }`, environment `DB_URL=jdbc:postgresql://db:5432/recallo`,
    `MAIL_HOST=mail`, `MAIL_PORT=1025`, `APP_BASE_URL=http://localhost:5173`,
    `depends_on: { db: { condition: service_healthy }, mail: { condition: service_started } }`,
    healthcheck `curl -fs localhost:8080/actuator/health` (nếu image không có curl thì dùng `wget -qO- …`; start_period 120s — lần đầu tải dependency).
  - `frontend`: `node:24-alpine`, `working_dir: /app`, volumes `./frontend:/app`, `/app/node_modules`,
    command `sh -c "npm ci && npm run dev -- --host 0.0.0.0"`, environment `API_URL=http://backend:8080`,
    ports `5173:5173`, `depends_on: backend`.
- [ ] **Step 2: Viết `.env.example`** — các khóa trong Interfaces, `GOOGLE_*` để trống, kèm comment tiếng Việt
  trỏ tới `docs/setup/google-oauth.md`.
- [ ] **Step 3: Kiểm tra (sau khi có frontend)**

```bash
docker compose up -d --wait
curl -s localhost:8080/actuator/health                                    # {"status":"UP",...}
curl -s -o /dev/null -w '%{http_code}\n' localhost:5173/api/v1/me         # 401  (proxy Vite → backend)
curl -s -o /dev/null -w '%{http_code}\n' localhost:8025                   # 200  (Mailpit)
docker compose restart db && sleep 5 && curl -s localhost:8080/actuator/health   # backend tự kết nối lại, UP
```

- [ ] **Step 4: Commit**

```bash
git add -- docker-compose.yml .env.example backend/.dockerignore .gitignore
git commit -m "Thêm môi trường dev Docker Compose (Postgres, Mailpit, backend, frontend)" -- docker-compose.yml .env.example backend/.dockerignore .gitignore
```

---

### Task 4: Khung frontend, design tokens và font

**Files:**
- Create: `frontend/` (sinh bằng `npm create vite@latest frontend -- --template react-ts`),
  `frontend/src/styles/globals.css`, `frontend/components.json` (shadcn),
  `frontend/src/components/ui/*` (shadcn: `button`, `dropdown-menu`, `avatar`, `sonner`, `tooltip`),
  `frontend/src/lib/utils.ts` (shadcn `cn`), `frontend/vitest.setup.ts`
- Modify: `frontend/vite.config.ts`, `frontend/tsconfig.app.json` (alias `@/*` → `src/*`),
  `frontend/package.json` (scripts), `frontend/index.html`
- Test: `frontend/src/styles/tokens.test.ts`

**Interfaces:**
- Consumes: —
- Produces: alias `@/`; scripts `dev`, `build`, `preview`, `test` (`vitest run`), `typecheck` (`tsc -b`), `lint`;
  CSS variables theo shadcn (`--background`, `--foreground`, `--card`, `--primary`, `--primary-foreground`,
  `--muted-foreground`, `--border`, `--ring`, `--destructive`) **cộng thêm** `--success`, `--warning`, mỗi biến có
  bản `:root` (sáng) và `.dark` (tối); utility Tailwind tương ứng (`bg-success`, `text-warning`…).

- [ ] **Step 1: Sinh project và cài thư viện**

```bash
npm create vite@latest frontend -- --template react-ts
cd frontend && npm install
npm install react-router @tanstack/react-query lucide-react @fontsource/be-vietnam-pro
npm install -D tailwindcss @tailwindcss/vite vitest jsdom @testing-library/react @testing-library/jest-dom @testing-library/user-event
npx shadcn@latest init          # chọn base color Slate, CSS variables
npx shadcn@latest add button dropdown-menu avatar sonner tooltip
```

- [ ] **Step 2: Viết test thất bại `tokens.test.ts`** — đọc `globals.css` dạng chuỗi (`?raw`) và kiểm tra giá trị đúng spec:

```ts
import css from './globals.css?raw'
const light = css.slice(css.indexOf(':root'), css.indexOf('.dark'))
const dark = css.slice(css.indexOf('.dark'))
it.each([
  ['--primary', '#4F46E5', '#818CF8'], ['--background', '#F8FAFC', '#0B1120'],
  ['--card', '#FFFFFF', '#111827'], ['--foreground', '#0F172A', '#E2E8F0'],
  ['--muted-foreground', '#475569', '#94A3B8'], ['--border', '#E2E8F0', '#1F2937'],
  ['--success', '#15803D', '#4ADE80'], ['--warning', '#B45309', '#FBBF24'],
  ['--destructive', '#B91C1C', '#F87171'], ['--primary-foreground', '#FFFFFF', '#1E1B4B'],
])('token %s đúng giá trị sáng / tối', (name, l, d) => {
  expect(light).toMatch(new RegExp(`${name}:\\s*${l}`, 'i'))
  expect(dark).toMatch(new RegExp(`${name}:\\s*${d}`, 'i'))
})
it('font Be Vietnam Pro có subset tiếng Việt', () => {
  expect(css).toMatch(/be-vietnam-pro\/vietnamese-400\.css/)
  expect(css).toMatch(/--font-sans:\s*['"]Be Vietnam Pro['"]/)
})
```

- [ ] **Step 3: Chạy test, xác nhận thất bại** — `npm test` → FAIL.

- [ ] **Step 4: Cài đặt**
  - `globals.css`: `@import 'tailwindcss'`; import `@fontsource/be-vietnam-pro/{latin,vietnamese}-{400,500,600,700}.css`;
    thay khối màu shadcn sinh ra bằng giá trị hex của spec (giữ tên biến shadcn, thêm `--success`, `--warning`);
    `@theme inline` ánh xạ `--color-success: var(--success)`, `--color-warning: var(--warning)`,
    `--font-sans: 'Be Vietnam Pro', ui-sans-serif, system-ui, sans-serif`; `--radius: 0.5rem`;
    `body` cỡ 16px, line-height 1.5; `@media (prefers-reduced-motion: reduce)` tắt transition.
  - `vite.config.ts`: plugin react + tailwind; `resolve.alias['@']`; `server.proxy` cho `/api`, `/oauth2`,
    `/login/oauth2` → `process.env.API_URL ?? 'http://localhost:8080'` với `xfwd: true` (giữ host gốc để
    redirect OAuth về `localhost:5173`); `test: { environment: 'jsdom', setupFiles: './vitest.setup.ts' }`.
  - `index.html`: `lang="vi"`, `<title>Recallo</title>`, viewport `width=device-width, initial-scale=1, viewport-fit=cover`.
  - Xóa file mẫu của Vite (`App.css`, `assets/react.svg`, nội dung demo).

- [ ] **Step 5: Chạy test, xác nhận pass** — `npm test` → 11 test pass; `npm run typecheck && npm run build` thành công.

- [ ] **Step 6: Commit**

```bash
git add -- frontend
git commit -m "Dựng khung frontend Vite + React + Tailwind v4 + shadcn, design tokens Recallo" -- frontend
```

---

### Task 5: Chế độ sáng / tối

**Files:**
- Create: `frontend/src/app/theme.tsx`
- Modify: `frontend/index.html` (script inline trong `<head>`)
- Test: `frontend/src/app/theme.test.tsx`

**Interfaces:**
- Consumes: biến `.dark` từ Task 4.
- Produces: `type Theme = 'light' | 'dark' | 'system'`; `THEME_STORAGE_KEY = 'recallo-theme'`;
  `<ThemeProvider>{children}</ThemeProvider>`; `useTheme(): { theme: Theme; resolved: 'light' | 'dark'; setTheme(t: Theme): void }`.

- [ ] **Step 1: Viết test thất bại**

```tsx
it('mặc định theo hệ thống: hệ thống tối → html có class dark', () => {
  mockMatchMedia(true); renderWithTheme(); expect(document.documentElement).toHaveClass('dark')
})
it('chọn sáng → bỏ class dark và lưu vào localStorage', async () => {
  mockMatchMedia(true); const { setTheme } = renderWithTheme(); act(() => setTheme('light'))
  expect(document.documentElement).not.toHaveClass('dark')
  expect(localStorage.getItem('recallo-theme')).toBe('light')
})
it('đọc lựa chọn đã lưu khi khởi động', () => {
  localStorage.setItem('recallo-theme', 'dark'); mockMatchMedia(false); renderWithTheme()
  expect(document.documentElement).toHaveClass('dark')
})
it('localStorage ném lỗi → vẫn chạy, dùng theo hệ thống', () => {
  vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => { throw new Error('blocked') })
  vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('blocked') })
  mockMatchMedia(true); const { setTheme } = renderWithTheme()
  expect(document.documentElement).toHaveClass('dark')
  expect(() => act(() => setTheme('light'))).not.toThrow()
})
it('hệ thống đổi sáng/tối khi đang ở chế độ system → cập nhật ngay', () => { /* bắn sự kiện change của matchMedia */ })
it('index.html có script đặt class dark trước khi render', async () => {
  const html = (await import('../../index.html?raw')).default
  expect(html).toMatch(/<head>[\s\S]*recallo-theme[\s\S]*classList[\s\S]*<\/head>/)
})
```

  (`mockMatchMedia`, `renderWithTheme` là helper trong chính file test.)

- [ ] **Step 2: Chạy test, xác nhận thất bại** — `npm test -- theme` → FAIL.
- [ ] **Step 3: Cài đặt `theme.tsx`** theo Interfaces; mọi truy cập `localStorage` bọc try/catch; lắng nghe
  `matchMedia('(prefers-color-scheme: dark)')` khi `theme === 'system'`. Script inline trong `index.html`
  (≤ 10 dòng, cũng bọc try/catch) đặt class `dark` từ cùng khóa và cùng quy tắc.
- [ ] **Step 4: Chạy test, xác nhận pass** — `npm test` → tất cả pass.
- [ ] **Step 5: Commit**

```bash
git add -- frontend/src/app/theme.tsx frontend/src/app/theme.test.tsx frontend/index.html
git commit -m "Thêm chế độ sáng / tối theo hệ thống, không nháy khi tải trang" -- frontend/src/app/theme.tsx frontend/src/app/theme.test.tsx frontend/index.html
```

---

### Task 6: Khung ứng dụng — điều hướng và các trang trống

**Files:**
- Create: `frontend/src/app/router.tsx`, `frontend/src/app/providers.tsx`,
  `frontend/src/app/layout/AppShell.tsx`, `frontend/src/app/layout/SidebarNav.tsx`,
  `frontend/src/app/layout/BottomNav.tsx`, `frontend/src/app/layout/AccountMenu.tsx`,
  `frontend/src/app/layout/nav-items.ts`, `frontend/src/app/NotFoundPage.tsx`,
  `frontend/src/features/overview/OverviewPage.tsx`, `frontend/src/features/practice/PracticePage.tsx`,
  `frontend/src/features/decks/DecksPage.tsx`, `frontend/src/features/history/HistoryPage.tsx`,
  `frontend/src/features/settings/SettingsPage.tsx`
- Modify: `frontend/src/main.tsx`
- Test: `frontend/src/app/layout/AppShell.test.tsx`

**Interfaces:**
- Consumes: `ThemeProvider` (Task 5), shadcn `dropdown-menu`, `avatar`, `sonner` (Task 4).
- Produces: `navItems: { to: string; label: string; icon: LucideIcon }[]` =
  `[{'/', 'Tổng quan', LayoutDashboard}, {'/practice', 'Luyện tập', PenLine}, {'/decks', 'Bộ từ', Library}, {'/history', 'Lịch sử', History}]`;
  `appRoutes: RouteObject[]` (con của `AppShell`; kế hoạch sau thêm phần tử vào đây);
  `createAppRouter(): Router` (dùng `createBrowserRouter`); `<Providers>` (QueryClient + ThemeProvider + Toaster).
  Mỗi trang trống hiển thị `<h1>` đúng nhãn của nó; trang Cài đặt `<h1>Cài đặt</h1>`.

- [ ] **Step 1: Viết test thất bại** (render bằng `createMemoryRouter(appRoutesWithShell, { initialEntries })`)

```tsx
it('có điều hướng chính với 4 mục đúng nhãn', () => {
  renderAt('/')
  const nav = screen.getAllByRole('navigation', { name: 'Điều hướng chính' })[0]
  expect(within(nav).getAllByRole('link').map((l) => l.textContent)).toEqual(['Tổng quan', 'Luyện tập', 'Bộ từ', 'Lịch sử'])
})
it('đánh dấu mục hiện tại bằng aria-current', () => {
  renderAt('/history')
  for (const nav of screen.getAllByRole('navigation', { name: 'Điều hướng chính' }))
    expect(within(nav).getByRole('link', { name: 'Lịch sử' })).toHaveAttribute('aria-current', 'page')
  expect(screen.getByRole('heading', { level: 1, name: 'Lịch sử' })).toBeInTheDocument()
})
it('vào Cài đặt qua menu tài khoản', async () => {
  renderAt('/'); await user.click(screen.getByRole('button', { name: 'Tài khoản' }))
  await user.click(screen.getByRole('menuitem', { name: 'Cài đặt' }))
  expect(screen.getByRole('heading', { level: 1, name: 'Cài đặt' })).toBeInTheDocument()
})
it('đường dẫn lạ → trang không tìm thấy có nút về Tổng quan', () => {
  renderAt('/khong-co')
  expect(screen.getByRole('heading', { name: 'Không tìm thấy trang' })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Về Tổng quan' })).toHaveAttribute('href', '/')
})
it('nội dung chừa chỗ cho thanh điều hướng dưới và safe-area', () => {
  renderAt('/')
  expect(screen.getByRole('main').className).toMatch(/pb-\[calc\(.*env\(safe-area-inset-bottom\)\)\]/)
})
it('mỗi trang đặt tiêu đề tab dạng "<Trang> · Recallo"', () => {
  renderAt('/decks'); expect(document.title).toBe('Bộ từ · Recallo')
})
```

- [ ] **Step 2: Chạy test, xác nhận thất bại** — `npm test -- AppShell` → FAIL.
- [ ] **Step 3: Cài đặt** theo bố cục §11 spec:
  - `SidebarNav`: `hidden lg:flex`, cố định trái, rộng 240px, logo chữ "Recallo" (font 700, màu primary),
    `nav[aria-label="Điều hướng chính"]` dùng `NavLink`; dưới cùng `AccountMenu`.
  - `BottomNav`: `lg:hidden`, cố định dưới, 4 mục icon + nhãn, mỗi mục ≥ 44×44px,
    `pb-[env(safe-area-inset-bottom)]`, cùng `aria-label="Điều hướng chính"`.
  - Thanh trên điện thoại (`lg:hidden`): logo trái, `AccountMenu` phải.
  - `AccountMenu`: nút avatar `aria-label="Tài khoản"`, menu gồm "Cài đặt" (link `/settings`) và
    "Đăng xuất" (tạm `disabled`, nối ở kế hoạch 02).
  - `main`: `mx-auto max-w-[1100px] px-4 lg:px-8`, `lg:pl-[calc(240px+2rem)]`,
    `pb-[calc(5rem+env(safe-area-inset-bottom))] lg:pb-8`.
  - Tiêu đề tab: hook nhỏ `useDocumentTitle(label)` trong từng trang.
- [ ] **Step 4: Chạy test, xác nhận pass** — `npm test` → tất cả pass; `npm run typecheck && npm run lint && npm run build` thành công.
- [ ] **Step 5: Kiểm tra bằng mắt** — `docker compose up -d --wait`, mở `http://localhost:5173` ở 375px và 1440px, chế độ sáng
  và tối: không cuộn ngang, focus ring hiện khi Tab, dấu tiếng Việt hiển thị bằng Be Vietnam Pro (DevTools → Rendered Fonts).
- [ ] **Step 6: Commit**

```bash
git add -- frontend/src
git commit -m "Thêm khung ứng dụng: thanh bên, thanh dưới, menu tài khoản, các trang trống" -- frontend/src
```

---

### Task 7: CI và tài liệu cho người / Claude

**Files:**
- Create: `.github/workflows/ci.yml`
- Modify: `README.md`, `CLAUDE.md`, `.claude/settings.json`,
  `.claude/rules/lib.md` → xóa, `.claude/rules/components.md` → xóa, `.claude/rules/db.md` → xóa
- Create: `.claude/rules/backend.md`, `.claude/rules/frontend.md`, `.claude/rules/database.md`

**Interfaces:**
- Consumes: lệnh test / build từ Task 2, 4.
- Produces: workflow `CI` với 2 job `backend`, `frontend`, chạy trên `push` và `pull_request` vào `main`.

- [ ] **Step 1: Viết `ci.yml`**
  - `backend`: `ubuntu-latest`, `actions/checkout`, `actions/setup-java` (temurin, 25), `gradle/actions/setup-gradle`,
    `./gradlew test --no-daemon` trong `backend/` (Docker có sẵn trên runner cho Testcontainers).
  - `frontend`: `actions/setup-node` (24, cache npm, `cache-dependency-path: frontend/package-lock.json`),
    `npm ci`, `npm run lint`, `npm run typecheck`, `npm test`, `npm run build` trong `frontend/`.
- [ ] **Step 2: Cập nhật `README.md`** — yêu cầu (Docker; JDK 25 tùy chọn), `cp .env.example .env`,
  `docker compose up`, các địa chỉ (5173 app, 8025 Mailpit), cách chạy test từng phần, link `docs/setup/google-oauth.md`.
- [ ] **Step 3: Viết lại `CLAUDE.md`** cho monorepo mới: mô tả Recallo, stack, lệnh (`docker compose up`,
  `cd backend && ./gradlew test`, `cd frontend && npm test / npm run typecheck / npm run lint`), cấu trúc,
  quy ước (module, Problem Details, `/api/v1`, chữ UI tiếng Việt), quy trình Superpowers, trỏ tới spec + lộ trình.
- [ ] **Step 4: Thay rules** — `backend.md` (paths `backend/**`: ranh giới module, truy vấn luôn theo `user_id`,
  404 khi không thuộc người dùng, TDD), `frontend.md` (paths `frontend/**`: feature-based, tokens không mã màu
  trực tiếp, chữ tiếng Việt, a11y, vùng chạm 44px), `database.md` (paths `backend/src/main/resources/db/**`:
  không sửa migration đã commit, đánh số theo lộ trình).
- [ ] **Step 5: Cập nhật `.claude/settings.json`** — `permissions.allow` thay các lệnh npm cũ bằng:
  `Bash(./gradlew test:*)`, `Bash(./gradlew build:*)`, `Bash(npm test:*)`, `Bash(npm run typecheck)`,
  `Bash(npm run lint)`, `Bash(npm run build)`, `Bash(docker compose ps:*)`, `Bash(docker compose logs:*)`;
  giữ nguyên `deny` và hai plugin.
- [ ] **Step 6: Kiểm tra** — `git push` lên nhánh làm việc (hỏi người dùng trước khi push), xem
  `https://github.com/tuanngoc1601/study_language_app/actions`: cả 2 job xanh.
- [ ] **Step 7: Commit**

```bash
git add -- .github README.md CLAUDE.md .claude
git commit -m "Thêm CI, cập nhật README, CLAUDE.md và rules cho monorepo Recallo" -- .github README.md CLAUDE.md .claude
```

---

## Hoàn thành kế hoạch 01 khi

- `docker compose up -d --wait` từ repo sạch (sau `cp .env.example .env`) chạy đủ 4 service; 3 lệnh `curl` ở Task 3 cho đúng kết quả.
- `./gradlew test` (8 test) và `npm test` (≥ 23 test) pass; CI xanh.
- Mở `localhost:5173` thấy khung Recallo với 5 trang trống, sáng / tối đúng tokens, trên 375px và 1440px.
