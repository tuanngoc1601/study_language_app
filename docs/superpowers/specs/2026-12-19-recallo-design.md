# Recallo — Thiết kế hệ thống

- Ngày: 2026-12-19
- Trạng thái: **đã duyệt** (2026-12-19)
- Thay thế: toàn bộ app PWA offline hiện tại (React + Dexie, dữ liệu trong trình duyệt)

---

## 1. Mục đích và lý do

Recallo (khẩu hiệu: "Gõ để nhớ, nhớ để dùng") là webapp giúp người Việt tự học từ vựng / câu tiếng Anh: người dùng tự nhập từ kèm nghĩa,
chia vào các bộ từ theo mục đích riêng, rồi luyện tập bằng cách **gõ đáp án**; app chấm điểm
(đúng / gần đúng / sai), hỏi lại câu sai và lưu lịch sử.

Bản hiện tại lưu dữ liệu trong trình duyệt nên mỗi thiết bị một bản, xóa dữ liệu trình duyệt là
mất hết. Bản làm lại:

- Có **tài khoản**: mỗi người đăng ký, đăng nhập, chỉ thấy và quản lý dữ liệu của chính mình.
- Dữ liệu nằm trên **máy chủ (PostgreSQL)**: đăng nhập ở thiết bị nào cũng thấy cùng dữ liệu.
- Kiến trúc **dễ mở rộng** khi thêm nhiều chức năng / nghiệp vụ sau này (ôn tập ngắt quãng,
  thống kê sâu, phát âm…).
- Giao diện được thiết kế bài bản, chuyên nghiệp, dùng tốt trên cả điện thoại và máy tính.

**Thành công** = một người có thể đăng ký, tạo bộ từ, thêm từ (từng từ hoặc dán hàng loạt),
luyện tập với chấm điểm như bản cũ, xem lịch sử — trên điện thoại và máy tính, dữ liệu đồng bộ.

## 2. Mục tiêu / Không làm / Thất bại nếu

**Mục tiêu (bản đầu — MVP)**
- Đăng ký / đăng nhập bằng email + mật khẩu, và bằng Google.
- **Xác minh email** khi đăng ký và **quên mật khẩu** qua email (người dùng yêu cầu có ngay từ đầu).
- Quản lý bộ từ (deck): tạo, đổi tên, xóa.
- Quản lý từ trong bộ: thêm, sửa, xóa, tìm kiếm, dán hàng loạt, cảnh báo trùng.
- Luyện tập: chọn bộ từ, phạm vi, chiều hỏi, số câu; gõ đáp án; chấm điểm; hỏi lại câu sai;
  "Tính là đúng"; xem kết quả cuối phiên.
- Lịch sử các phiên luyện tập và thống kê cơ bản (số từ, điểm gần đây, từ hay sai).
- Cài đặt tài khoản: tên hiển thị, đổi mật khẩu, xóa tài khoản.

**Không làm (bản đầu)**
- Chạy offline / đồng bộ khi mất mạng. Mọi thao tác cần mạng.
- Chuyển dữ liệu từ bản cũ (chưa có dữ liệu).
- Vai trò giáo viên / quản trị, chia sẻ bộ từ giữa người dùng.
- App di động native, đa ngôn ngữ giao diện (chỉ tiếng Việt).
- Microservices.
- **Triển khai lên máy chủ thật** — để sau. Nhà cung cấp cloud (AWS, Cloudflare hay khác) chưa chốt,
  nên bản đầu chỉ cần chạy đầy đủ bằng Docker trên máy local và **không gắn với cloud nào**.

**Thất bại nếu** (dù vẫn "chạy được)
- Người dùng nhìn / sửa được dữ liệu của người khác.
- Chấm điểm kém hơn bản cũ (ví dụ không nhận "quả táo" khi gõ khác tổ hợp Unicode, chấm sai
  "he's" = "he is").
- Luyện tập bị chậm, phải chờ lâu sau mỗi câu trả lời (mục tiêu: phản hồi < 300 ms).
- Thêm một nghiệp vụ mới buộc phải sửa lan khắp codebase.

## 3. Ràng buộc

- Backend: **Java + Spring Boot**. Frontend: **React**. Database: **PostgreSQL**. Chạy bằng **Docker**.
  (Người dùng chọn.)
- Máy phát triển hiện **chưa cài JDK** (có Docker 29, Node 26). Backend phải build / chạy được
  hoàn toàn trong Docker; cài JDK local là tùy chọn để dùng IDE.
- Monorepo, remote `git@github-personal:tuanngoc1601/study_language_app.git`, nhánh `main`.
- Toàn bộ chữ trên giao diện bằng tiếng Việt.
- Chưa có máy chủ, tên miền, dịch vụ gửi email và Google OAuth Client. Code phải chạy được khi chưa
  có các thứ đó (Mailpit thay email thật; nút Google ẩn khi chưa cấu hình `GOOGLE_CLIENT_ID`).

## 4. Các phương án đã cân nhắc

| Phương án | Ưu | Nhược |
|---|---|---|
| A. Next.js full-stack + Postgres | Một codebase, nhanh nhất | Backend TypeScript — người dùng muốn Java Spring |
| B. React + Supabase (BaaS) | Ít code máy chủ nhất | Phụ thuộc nhà cung cấp; nghiệp vụ phức tạp khó viết/test |
| C. React SPA + Spring Boot API + Postgres, Docker | Đúng stack mong muốn, mở rộng tốt, backend độc lập | Khối lượng code lớn nhất, hai phần phải deploy |

**Chọn C**, với hai điều chỉnh (người dùng đồng ý):
1. Backend là **modular monolith** (một ứng dụng, chia module theo nghiệp vụ), không làm microservices
   ngay. Scale bằng cách chạy nhiều bản sao container (backend stateless); tách module thành service
   riêng khi thật sự cần.
2. Frontend dùng **React + Vite** (SPA), không Next.js: mọi màn hình nằm sau đăng nhập, không cần SEO,
   tránh thêm một lớp server thứ hai.

## 5. Kiến trúc tổng thể

```
                 Trình duyệt (React SPA)
                          │  HTTPS, cùng origin
                          ▼
                ┌───────────────────┐
                │   nginx (web)     │  phục vụ file tĩnh của SPA
                │                   │  /api/**, /oauth2/**, /login/oauth2/** → backend
                └─────────┬─────────┘
                          ▼
                ┌───────────────────┐
                │ Spring Boot (api) │  stateless, scale ngang được
                │ modules: identity │
                │  vocabulary       │
                │  practice  stats  │
                └─────────┬─────────┘
                          ▼
                ┌───────────────────┐
                │   PostgreSQL      │  dữ liệu + phiên đăng nhập (Spring Session JDBC)
                └───────────────────┘
```

- **Cùng origin**: nginx đứng trước cả SPA và API, nên không cần CORS, cookie phiên đơn giản và an toàn.
- **Phiên đăng nhập** lưu trong Postgres (Spring Session JDBC) → mọi bản sao backend dùng chung,
  scale ngang không cần sticky session. Khi tải lớn có thể đổi sang Redis mà không đổi code nghiệp vụ.

### Cấu trúc repo

```
/
├── backend/                 Spring Boot (Gradle, Kotlin DSL)
├── frontend/                React + Vite
├── deploy/
│   ├── nginx/               cấu hình nginx
│   └── docker-compose.prod.yml
├── docker-compose.yml       môi trường dev: postgres + backend + frontend
├── .github/workflows/       CI
├── docs/
├── CLAUDE.md
└── .claude/
```

## 6. Backend

### Công nghệ

- **Java 25 (LTS)**, **Spring Boot 4.x** (bản ổn định mới nhất lúc bắt đầu), **Gradle** (Kotlin DSL).
- Spring Web MVC, Spring Security (+ OAuth2 Client), Spring Session JDBC, Spring Data JPA (Hibernate),
  Bean Validation, **Flyway** (migration), **Spring Modulith** (kiểm tra ranh giới module),
  **springdoc-openapi** (sinh tài liệu OpenAPI), Spring Boot Actuator.
- Test: JUnit 5, AssertJ, **Testcontainers** (Postgres thật), Spring Modulith test, MockMvc.

### Module (package `app.recallo`)

| Module | Trách nhiệm |
|---|---|
| `identity` | Người dùng, đăng ký, đăng nhập (email/mật khẩu, Google), phiên, đổi mật khẩu, xóa tài khoản |
| `vocabulary` | Bộ từ (deck), từ (entry), tìm kiếm, nhập hàng loạt, phát hiện trùng |
| `practice` | Tạo phiên luyện tập, chọn câu hỏi, **chấm điểm**, ghi kết quả, "Tính là đúng" |
| `stats` | Lịch sử phiên, số liệu tổng quan |
| `shared` | Kiểu dùng chung: `UserId`, xử lý lỗi, cấu hình, tiện ích thời gian |

Quy tắc:
- Module chỉ gọi nhau qua **API công khai** (interface/service trong package gốc của module) hoặc
  **sự kiện** (Spring `ApplicationEvent`, ví dụ `UserDeleted`, `PracticeSessionFinished`). Không truy cập
  repository / entity của module khác. Test Spring Modulith `verify()` chạy trong CI để chặn vi phạm.
- Trong mỗi module: `web` (controller + DTO) → `application` (service, transaction) → `domain`
  (entity, logic thuần) ← `persistence` (repository).
- **Chấm điểm là code Java thuần** trong `practice.domain.grading`, không phụ thuộc Spring, test được
  độc lập (xem §8).

### Bảo mật và sở hữu dữ liệu

- Mọi bảng dữ liệu người dùng có cột `user_id`. Repository **luôn** truy vấn theo `user_id` của người
  đang đăng nhập (ví dụ `findByIdAndUserId`). Không tìm thấy hoặc không thuộc người đó → **404**
  (không lộ rằng bản ghi tồn tại).
- Có test tích hợp cho từng endpoint: người dùng B gọi tài nguyên của A phải nhận 404.
- Mật khẩu: `DelegatingPasswordEncoder` (mặc định bcrypt). Độ dài 8–128 ký tự.
- Cookie phiên: `HttpOnly`, `Secure` (prod), `SameSite=Lax`, hết hạn sau 30 ngày không hoạt động.
- **CSRF**: bật, `CookieCsrfTokenRepository` (cookie `XSRF-TOKEN`, SPA gửi lại header `X-XSRF-TOKEN`).
- Giới hạn tần suất đăng nhập / đăng ký theo IP + email (Bucket4j, bộ nhớ trong; chuyển sang Redis khi
  chạy nhiều bản sao).
- Thông báo lỗi đăng nhập chung chung ("Email hoặc mật khẩu không đúng").

### Xác minh email, quên mật khẩu, Google

- **Đăng ký** → tạo tài khoản ở trạng thái **chưa xác minh** và gửi email chứa liên kết xác minh
  (hiệu lực 24 giờ). Chưa xác minh thì **không đăng nhập được** bằng mật khẩu; màn hình đăng nhập báo
  "Email chưa được xác minh" kèm nút "Gửi lại email" (tối đa 1 lần / phút, 5 lần / giờ).
- **Quên mật khẩu** → nhập email → luôn trả lời "Nếu email tồn tại, chúng tôi đã gửi liên kết" (không lộ
  email có đăng ký hay không). Liên kết đặt lại mật khẩu hiệu lực 1 giờ, dùng một lần. Đặt lại thành công →
  hủy mọi phiên đăng nhập khác của người đó và coi email là đã xác minh.
- Token: chuỗi ngẫu nhiên 32 byte gửi trong email; DB chỉ lưu **hash SHA-256** của token.
- **Google**: email Google luôn coi là đã xác minh.
  - Email chưa có tài khoản → tạo tài khoản mới (đã xác minh, không có mật khẩu).
  - Email đã có tài khoản **đã xác minh** → liên kết Google vào tài khoản đó.
  - Email đã có tài khoản **chưa xác minh** → tài khoản cũ có thể do người khác đăng ký giả mạo: **xóa mật
    khẩu** của tài khoản đó, liên kết Google, coi là đã xác minh. Chủ email thật có thể đặt mật khẩu mới
    sau trong Cài đặt. (Chặn kiểu chiếm tài khoản: kẻ xấu đăng ký trước bằng email của nạn nhân.)
- Tài khoản chỉ có Google có thể đặt mật khẩu trong Cài đặt (hoặc qua "Quên mật khẩu").
- **Gửi email**: module `identity` gọi interface `MailSender` (Spring Mail, SMTP). Mẫu email HTML + text
  bằng tiếng Việt (Thymeleaf). Gửi bất đồng bộ sau khi transaction commit; lỗi gửi được log và người dùng
  có nút gửi lại.
  - Dev: **Mailpit** trong docker compose (xem email tại `http://localhost:8025`), không gửi ra ngoài.
  - Prod: bất kỳ SMTP nào — chọn khi triển khai (AWS SES nếu lên AWS, hoặc Resend / Brevo…).
    Chỉ đổi biến môi trường, không đổi code.

### Lỗi và validation

- Lỗi trả về dạng **RFC 9457 Problem Details** (`application/problem+json`), có `code` máy đọc được
  (ví dụ `DECK_NAME_TAKEN`) và `errors` theo field khi validation lỗi. Frontend hiển thị lỗi cạnh ô nhập.
- Validation bằng Bean Validation trên DTO; quy tắc nghiệp vụ trong service.

### Cấu hình và vận hành

- Cấu hình qua biến môi trường (`DB_URL`, `DB_USER`, `DB_PASSWORD`, `GOOGLE_CLIENT_ID`,
  `GOOGLE_CLIENT_SECRET`, `APP_BASE_URL`, `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`,
  `MAIL_FROM`…). Không commit bí mật; có `.env.example`.
- Actuator: `/actuator/health` (dùng cho healthcheck Docker), không mở các endpoint khác ra ngoài.
- Log JSON có `requestId`.

## 7. Mô hình dữ liệu

Khóa chính `uuid` (UUIDv7, sinh ở ứng dụng). Thời gian `timestamptz`. Migration Flyway
`V1__init.sql`, mỗi thay đổi sau là một file mới; không sửa migration đã chạy.

```
users
  id uuid PK
  email citext UNIQUE NOT NULL
  password_hash text NULL            -- NULL nếu chỉ đăng nhập Google
  display_name text NOT NULL
  email_verified_at timestamptz NULL -- NULL = chưa xác minh
  created_at, updated_at timestamptz

auth_tokens                          -- xác minh email, đặt lại mật khẩu
  id uuid PK
  user_id uuid FK → users ON DELETE CASCADE
  purpose text NOT NULL              -- 'verify_email' | 'reset_password'
  token_hash bytea UNIQUE NOT NULL   -- SHA-256 của token
  expires_at timestamptz NOT NULL
  used_at timestamptz NULL
  created_at timestamptz
  INDEX (user_id, purpose)

user_identities                      -- đăng nhập bên thứ ba
  id uuid PK
  user_id uuid FK → users ON DELETE CASCADE
  provider text NOT NULL             -- 'google'
  subject text NOT NULL              -- "sub" của Google
  UNIQUE (provider, subject)

decks
  id uuid PK
  user_id uuid FK → users ON DELETE CASCADE
  name text NOT NULL                 -- 1–60 ký tự
  description text NOT NULL DEFAULT ''
  created_at, updated_at
  UNIQUE (user_id, lower(name))

entries
  id uuid PK
  user_id uuid FK → users ON DELETE CASCADE
  deck_id uuid FK → decks ON DELETE CASCADE
  en text[] NOT NULL                 -- các đáp án tiếng Anh, ≥ 1
  vi text[] NOT NULL                 -- các nghĩa tiếng Việt, ≥ 1
  note text NOT NULL DEFAULT ''
  correct_count int NOT NULL DEFAULT 0
  wrong_count int NOT NULL DEFAULT 0
  created_at, updated_at
  INDEX (user_id, deck_id, created_at DESC)

practice_sessions
  id uuid PK
  user_id uuid FK → users ON DELETE CASCADE
  direction text NOT NULL            -- 'vi-en' | 'en-vi' | 'mix'
  scope text NOT NULL                -- 'today' | 'week' | 'all' | 'hard' | 'retry'
  deck_ids uuid[] NOT NULL           -- các bộ từ được chọn (rỗng khi 'retry')
  source_session_id uuid NULL FK → practice_sessions ON DELETE SET NULL  -- khi 'retry'
  status text NOT NULL               -- 'in_progress' | 'finished'
  question_count int NOT NULL
  answered_count int NOT NULL DEFAULT 0
  score int NULL                     -- 0–100, có khi kết thúc
  started_at, finished_at timestamptz
  INDEX (user_id, started_at DESC)

practice_questions
  id uuid PK
  session_id uuid FK → practice_sessions ON DELETE CASCADE
  entry_id uuid NULL FK → entries ON DELETE SET NULL
  position int NOT NULL
  direction text NOT NULL            -- 'vi-en' | 'en-vi' (đã resolve 'mix')
  prompt text[] NOT NULL             -- ảnh chụp câu hỏi lúc tạo phiên
  first_typed text NULL
  first_grade text NULL              -- 'correct' | 'near' | 'wrong'
  attempts int NOT NULL DEFAULT 0
  last_typed text NULL
  last_grade text NULL               -- kết quả lần trả lời gần nhất
  queue_order int NULL               -- thứ tự trong hàng đợi; NULL = đã xong, không hỏi lại
  UNIQUE (session_id, position)

spring_session, spring_session_attributes   -- do Spring Session tạo (migration Flyway)
```

Ghi chú:
- Mỗi người dùng mới được tạo sẵn một bộ từ **"Từ của tôi"**. Mỗi từ thuộc đúng một bộ.
- `correct_count` / `wrong_count` cập nhật trong **cùng transaction** với việc ghi lần trả lời đầu
  (như bản cũ: đúng +1 correct, sai +1 wrong, gần đúng không đổi).
- Xóa bộ từ → xóa các từ trong đó (hỏi xác nhận, hiển thị số từ sẽ mất). Lịch sử phiên vẫn giữ
  (`entry_id` thành NULL, `prompt` vẫn còn).
- Xóa tài khoản → xóa toàn bộ dữ liệu (CASCADE), hủy mọi phiên đăng nhập.

## 8. Nghiệp vụ chấm điểm và luyện tập

Chuyển **nguyên hành vi** từ `src/lib/grading.ts`, `session.ts`, `entries.ts` của bản cũ sang Java,
**kèm toàn bộ 61 test** (dịch sang JUnit, giữ nguyên từng case). Tóm tắt quy tắc:

**Chuẩn hóa** (`normalize`): Unicode NFC, chữ thường, các loại nháy cong → `'`, bỏ dấu chấm (`a.m.` = `am`),
bỏ nháy bao ngoài nhưng giữ nháy trong từ (`it's`), mọi dấu câu khác → khoảng trắng, gộp khoảng trắng.

**Tiếng Anh**: khai triển dạng viết tắt (`can't` = `can not`, `won't`, `n't`, `I'm`, `let's`, `'re`, `'ve`,
`'ll`; `he's` → `he is` / `he has`; `'d` → `had` / `would`), tối đa 64 dạng.

**Kết quả**:
- **Đúng**: một dạng của câu gõ trùng một dạng của bất kỳ đáp án nào.
- **Gần đúng**:
  - tiếng Anh — khoảng cách Levenshtein ≤ ngưỡng theo độ dài đáp án (< 5 ký tự: 0; 5–10: 1; > 10: 2);
  - tiếng Việt — trùng khi bỏ dấu (kể cả `đ` → `d`).
  - Trả kèm **diff từng ký tự** so với đáp án gần nhất để giao diện tô chỗ sai.
- **Sai**: còn lại, hoặc gõ rỗng.
- **Điểm phiên** (0–100) = trung bình (đúng 1, gần đúng 0.5, sai 0) của **lần trả lời đầu** mỗi câu, làm tròn.

**Phạm vi chọn từ**: hôm nay (tạo từ 0h hôm nay), 7 ngày gần đây, tất cả, hay sai
(`wrong ≥ 1` và `wrong ≥ correct`). Ngày tính theo **múi giờ của người dùng** (frontend gửi
IANA timezone, ví dụ `Asia/Ho_Chi_Minh`).

**Luồng phiên**
1. `POST /practice-sessions` với bộ từ, phạm vi, chiều hỏi, số câu (5 / 10 / 20 / tất cả). Server
   xáo trộn (Fisher–Yates), chọn câu, resolve chiều `mix` ngẫu nhiên từng câu, lưu `practice_questions`,
   trả về danh sách câu hỏi **chỉ có `prompt`, không có đáp án**.
2. Với mỗi câu: `POST .../questions/{qid}/answers {typed}` → server chấm, trả `grade`, `diff`, danh sách
   đáp án đúng. Lần trả lời **đầu** của câu được ghi vào `first_*` và cập nhật bộ đếm của từ; các lần sau
   chỉ tăng `attempts`.
3. **Hỏi lại — server giữ hàng đợi** (quyết định của người thiết kế, để tải lại trang không mất
   tiến độ): mỗi câu có `queue_order`. Sau khi trả lời, người dùng bấm "Câu tiếp" →
   `POST .../next`: theo quy tắc bản cũ, câu sai ở lần đầu, hoặc câu hỏi lại mà chưa đúng hẳn
   (`last_grade ≠ correct`), được đưa về cuối hàng (`queue_order = max + 1`); còn lại thì `queue_order = NULL`.
   Logic hàng đợi là code Java thuần, chuyển cùng test từ `session.ts`.
   `GET /practice-sessions/{id}` trả về câu hiện tại, kết quả vừa trả lời (nếu đang hiện phản hồi),
   tiến độ — đủ để dựng lại màn hình sau khi tải lại trang.
4. **"Tính là đúng"** (khi gần đúng / sai): `POST .../questions/{qid}/accept` → thêm câu đã gõ (đổi `;`
   thành `,`) vào đáp án của từ; nếu là lần đầu thì đổi `first_grade` thành đúng và sửa bộ đếm
   (sai → bớt 1 wrong, cộng 1 correct).
5. Hết câu hoặc người dùng dừng: `POST .../finish` → tính điểm trên các câu đã trả lời. Phiên chưa kết thúc
   quá 24 giờ được tự đóng bởi job định kỳ.
6. **"Luyện lại câu sai"** (màn hình kết quả; quyết định của người thiết kế):
   `POST /practice-sessions {sourceSessionId, direction}` → phiên mới `scope = 'retry'` gồm các câu có
   `first_grade` là sai hoặc gần đúng ở phiên nguồn, giữ chiều hỏi của từng câu. Câu có từ đã bị xóa
   (`entry_id` NULL) được bỏ qua.

**Nhập từ**
- Ô "Tiếng Anh" và "Tiếng Việt": nhiều đáp án ngăn bằng `;`. Phải có ít nhất một đáp án không rỗng sau
  chuẩn hóa.
- **Dán hàng loạt**: mỗi dòng `tiếng Anh = tiếng Việt`; báo lỗi theo dòng (thiếu `=`, nhiều `=`, thiếu
  một bên) và xem trước trước khi lưu. Tối đa 500 dòng mỗi lần.
- **Trùng**: cảnh báo (không chặn) khi một đáp án tiếng Anh đã có trong **bất kỳ bộ từ nào** của người dùng.
- **Tìm kiếm**: không phân biệt hoa/thường và dấu, trên tiếng Anh, tiếng Việt, ghi chú.

## 9. API (REST, tiền tố `/api/v1`)

| Phương thức | Đường dẫn | Mô tả |
|---|---|---|
| POST | `/auth/register` | Đăng ký email + mật khẩu + tên → gửi email xác minh (chưa đăng nhập) |
| POST | `/auth/verify-email` | Xác minh bằng token trong liên kết → đăng nhập luôn |
| POST | `/auth/verify-email/resend` | Gửi lại email xác minh |
| POST | `/auth/password/forgot` | Gửi email đặt lại mật khẩu (luôn trả 202) |
| POST | `/auth/password/reset` | Đặt mật khẩu mới bằng token → đăng nhập luôn |
| GET | `/auth/providers` | Các cách đăng nhập đang bật (để ẩn nút Google khi chưa cấu hình) |
| POST | `/auth/login` | Đăng nhập |
| POST | `/auth/logout` | Đăng xuất |
| GET | `/auth/csrf` | Lấy CSRF token khi SPA khởi động |
| GET | `/oauth2/authorization/google` | Bắt đầu đăng nhập Google (redirect) |
| GET | `/me` | Thông tin người dùng hiện tại (401 nếu chưa đăng nhập) |
| PATCH | `/me` | Đổi tên hiển thị |
| PUT | `/me/password` | Đổi / đặt mật khẩu (cần mật khẩu cũ nếu đã có) |
| DELETE | `/me` | Xóa tài khoản (cần nhập lại mật khẩu hoặc gõ email để xác nhận) |
| GET | `/decks` | Danh sách bộ từ kèm số từ |
| POST | `/decks` | Tạo bộ từ |
| PATCH | `/decks/{id}` | Đổi tên / mô tả |
| DELETE | `/decks/{id}` | Xóa bộ từ và các từ trong đó |
| GET | `/entries?deckId=&q=&sort=&page=&size=` | Danh sách từ, phân trang (mặc định 50), tìm kiếm |
| POST | `/entries` | Thêm một từ |
| POST | `/entries/bulk` | Thêm nhiều từ (đã parse ở client, server validate lại) |
| POST | `/entries/duplicates` | Kiểm tra trùng cho danh sách đáp án tiếng Anh |
| PATCH | `/entries/{id}` | Sửa từ (đổi cả bộ từ được) |
| DELETE | `/entries/{id}` | Xóa từ |
| POST | `/practice-sessions` | Tạo phiên |
| GET | `/practice-sessions/{id}` | Trạng thái phiên (để mở lại khi tải lại trang) |
| POST | `/practice-sessions/{id}/next` | Sang câu tiếp, server cập nhật hàng đợi |
| POST | `/practice-sessions/{id}/questions/{qid}/answers` | Gửi câu trả lời, nhận kết quả |
| POST | `/practice-sessions/{id}/questions/{qid}/accept` | "Tính là đúng" |
| POST | `/practice-sessions/{id}/finish` | Kết thúc phiên |
| GET | `/practice-sessions?page=` | Lịch sử phiên |
| GET | `/stats/overview` | Tổng số từ, số từ hay sai, điểm 7 phiên gần nhất, số ngày học liên tiếp |

- Tài liệu OpenAPI sinh tự động tại `/api/v1/openapi.json` (chỉ bật ở dev). Frontend sinh client
  TypeScript từ file này (`openapi-typescript` + `openapi-fetch`) và commit file kiểu đã sinh; CI báo lỗi
  nếu file sinh lại khác bản đã commit.

## 10. Frontend

### Công nghệ

- React 19, TypeScript strict, Vite, **React Router** (data router), **TanStack Query** (gọi API, cache,
  invalidate sau khi ghi), **React Hook Form + Zod** (form, validation), **Tailwind CSS v4 + shadcn/ui**
  (Radix), **Lucide** (icon), Recharts (biểu đồ nhỏ ở Tổng quan).
- Test: Vitest + Testing Library (component), **Playwright** (E2E các luồng chính chạy trên docker compose).

### Cấu trúc

```
frontend/src/
├── app/            router, providers (QueryClient, theme), layout chính
├── features/
│   ├── auth/       đăng nhập, đăng ký, bảo vệ route
│   ├── decks/
│   ├── entries/    danh sách, form, dán hàng loạt
│   ├── practice/   thiết lập, câu hỏi, kết quả
│   ├── history/
│   ├── overview/
│   └── settings/
├── components/ui/  thành phần shadcn
├── lib/api/        client sinh từ OpenAPI + wrapper xử lý lỗi/CSRF
└── styles/         tokens, globals.css
```

- Mỗi feature tự chứa route, query hook, component. Feature không import nội bộ của feature khác
  (dùng qua `index.ts`).
- 401 từ API → chuyển về trang đăng nhập, giữ `?next=` để quay lại.
- Lỗi mạng → toast "Không kết nối được máy chủ" kèm nút Thử lại. Không có chế độ offline.

## 11. Thiết kế UI/UX

### Định hướng

Công cụ học tập cho người trưởng thành: **tối giản, tập trung, đáng tin cậy** (phong cách
Minimalism / Swiss — nhiều khoảng trắng, phân cấp rõ, ít trang trí). Màn hình luyện tập là trung tâm:
mọi thứ khác lùi lại để câu hỏi và ô trả lời nổi bật.

### Design tokens

Định nghĩa trong CSS dạng biến ngữ nghĩa (theo quy ước shadcn), component **không dùng mã màu trực tiếp**.

| Token | Sáng | Tối | Dùng cho |
|---|---|---|---|
| `--primary` | `#4F46E5` (indigo 600) | `#818CF8` (indigo 400) | nút chính, liên kết, tiến độ |
| `--primary-foreground` | `#FFFFFF` | `#1E1B4B` | chữ trên nút chính |
| `--background` | `#F8FAFC` (slate 50) | `#0B1120` | nền trang |
| `--card` | `#FFFFFF` | `#111827` | thẻ, bảng |
| `--foreground` | `#0F172A` (slate 900) | `#E2E8F0` | chữ chính |
| `--muted-foreground` | `#475569` (slate 600) | `#94A3B8` | chữ phụ |
| `--border` | `#E2E8F0` | `#1F2937` | viền |
| `--success` | `#15803D` (green 700) | `#4ADE80` | Đúng |
| `--warning` | `#B45309` (amber 700) | `#FBBF24` | Gần đúng |
| `--destructive` | `#B91C1C` (red 700) | `#F87171` | Sai, xóa |
| `--ring` | = primary | = primary | viền focus |

- Mọi cặp chữ / nền đạt tương phản **≥ 4.5:1** (kiểm tra khi triển khai).
- Kết quả chấm **không chỉ dựa vào màu**: luôn có icon (✓ check / ≈ sóng / ✕) + chữ "Đúng / Gần đúng / Sai".
- Chế độ sáng / tối / theo hệ thống, chọn trong Cài đặt.

**Chữ**: **Be Vietnam Pro** (Google Fonts, có subset tiếng Việt, thiết kế cho dấu tiếng Việt), weight
400 / 500 / 600 / 700, tự host qua `@fontsource` để không phụ thuộc CDN. Cỡ chữ cơ sở 16px, line-height 1.5;
câu hỏi luyện tập 28–36px. Thang: 12 / 14 / 16 / 18 / 20 / 24 / 30 / 36.

**Khoảng cách**: thang 4px (4, 8, 12, 16, 24, 32, 48, 64). Bo góc 8px (nút, ô nhập), 12px (thẻ).
**Chuyển động**: 150–200 ms ease-out, tôn trọng `prefers-reduced-motion`.

### Bố cục và điều hướng

- **Máy tính (≥ 1024px)**: thanh bên trái cố định — logo, Tổng quan, Luyện tập, Bộ từ, Lịch sử;
  dưới cùng là avatar → Cài đặt / Đăng xuất. Nội dung tối đa 1100px.
- **Điện thoại (< 768px)**: thanh điều hướng dưới cùng 4 mục (Tổng quan, Luyện tập, Bộ từ, Lịch sử),
  Cài đặt trong menu avatar ở góc trên. Tôn trọng `safe-area-inset`.
- Vùng chạm ≥ 44×44px, ô nhập chữ 16px (tránh iOS tự phóng to).
- Mỗi màn hình có URL riêng (deep link), nút Back của trình duyệt hoạt động đúng.
- Màn hình **đang luyện tập** ẩn thanh điều hướng (chế độ tập trung), có nút "Dừng" ở góc.

### Màn hình

**Đăng nhập / Đăng ký** (`/login`, `/register`)
```
┌──────────────────────────────┐
│          Recallo             │
│  Học từ vựng theo cách của   │
│  bạn                         │
│                              │
│  [ G  Tiếp tục với Google  ] │
│  ─────────  hoặc  ────────── │
│  Email                       │
│  [                         ] │
│  Mật khẩu                    │
│  [                  (hiện) ] │
│  [       Đăng nhập         ] │
│  Chưa có tài khoản? Đăng ký  │
└──────────────────────────────┘
```
Nhãn luôn hiện (không chỉ placeholder), lỗi hiện ngay dưới ô, nút có trạng thái đang xử lý.
Có liên kết "Quên mật khẩu?" dưới ô mật khẩu. Nút Google chỉ hiện khi máy chủ đã cấu hình Google.

**Các màn hình email** (`/verify-email/sent`, `/verify-email?token=`, `/forgot-password`,
`/reset-password?token=`) — thẻ đơn giản ở giữa trang, cùng bố cục với Đăng nhập:
```
┌──────────────────────────────┐
│   Kiểm tra hộp thư của bạn   │
│ Chúng tôi đã gửi liên kết    │
│ xác minh tới ngoc@gmail.com  │
│ [  Gửi lại email (45s)    ]  │
│ Sai email? Đăng ký lại       │
└──────────────────────────────┘
```
Liên kết hết hạn / đã dùng → thông báo rõ ràng kèm nút gửi liên kết mới.

**Tổng quan** (`/`) — trang chủ sau đăng nhập
```
Chào Ngọc
┌───────────────────────────────────────────────┐
│  Sẵn sàng ôn 10 từ?        [ Bắt đầu luyện ]  │  ← dùng thiết lập lần trước
└───────────────────────────────────────────────┘
┌──────────┐ ┌──────────┐ ┌──────────┐
│ 248 từ   │ │ 12 hay   │ │ 5 ngày   │
│ đã lưu   │ │ sai      │ │ liên tiếp│
└──────────┘ └──────────┘ └──────────┘
Điểm 7 phiên gần nhất   ▁▃▅▆▅▇█
Bộ từ của bạn
  IELTS · 120 từ              Luyện →
  Công việc · 80 từ           Luyện →
```
Người dùng mới (chưa có từ): trạng thái trống với nút "Thêm từ đầu tiên".

**Bộ từ** (`/decks`, `/decks/:id`)
```
Bộ từ                                   [+ Bộ từ mới]
┌───────────────────────────────────────────────┐
│ IELTS                 120 từ   [Luyện] [⋯]    │
│ Công việc              80 từ   [Luyện] [⋯]    │
└───────────────────────────────────────────────┘

IELTS · 120 từ                 [Luyện tập] [+ Thêm từ ▾]
                                             ├ Thêm một từ
                                             └ Dán nhiều từ
[ Tìm trong bộ từ...             ]  Sắp xếp: Mới nhất ▾
┌───────────────────────────────────────────────┐
│ apple; apples       quả táo         ✓4 ✕1  ⋯ │
│ How are you?        Bạn khỏe không? ✓2 ✕0  ⋯ │
└───────────────────────────────────────────────┘
```
Máy tính: bảng; điện thoại: danh sách thẻ. Thêm / sửa từ trong **dialog** (điện thoại: sheet trượt từ dưới).
Dán nhiều từ: ô văn bản lớn + bảng xem trước, dòng lỗi tô đỏ kèm lý do, nút "Lưu 18 từ (bỏ 2 dòng lỗi)".

**Luyện tập — thiết lập** (`/practice`)
```
Luyện tập
Bộ từ     [✓ IELTS] [✓ Công việc] [  Du lịch ]
Phạm vi   ( Tất cả ) ( Hôm nay ) ( 7 ngày ) ( Hay sai )
Chiều hỏi ( Việt → Anh ) ( Anh → Việt ) ( Trộn )
Số câu    ( 5 ) ( 10 ) ( 20 ) ( Tất cả )
                          Có 64 từ phù hợp
[            Bắt đầu            ]
```
Nhớ lựa chọn lần trước (lưu trên máy). Không có từ phù hợp → nút bị khóa kèm lý do.

**Luyện tập — câu hỏi** (`/practice/:sessionId`)
```
[✕ Dừng]                 ███████░░░░  7 / 10
                  Việt → Anh
              quả táo; trái táo
┌───────────────────────────────────────────┐
│ apple                                     │
└───────────────────────────────────────────┘
[             Kiểm tra  (Enter)             ]

— sau khi kiểm tra —
┌───────────────────────────────────────────┐
│ ≈ Gần đúng                                │
│ Bạn gõ:   aple                            │
│ Đáp án:   ap[p]le                          │  ← tô ký tự khác
│ Đáp án khác: apples                        │
└───────────────────────────────────────────┘
[ Tính là đúng ]        [ Câu tiếp (Enter) ]
```
- Ô trả lời tự focus; Enter = kiểm tra, Enter lần nữa = câu tiếp. Tắt tự sửa / tự viết hoa của bàn phím
  điện thoại (`autocapitalize="off"`, `autocorrect="off"`, `spellcheck=false`).
- Kết quả được đọc cho trình đọc màn hình (`aria-live="polite"`).
- Phản hồi hiện ngay khi server trả (mục tiêu < 300 ms); nút có trạng thái chờ nếu chậm hơn.
- Tải lại trang giữa chừng → mở lại đúng phiên (dữ liệu trên server).

**Kết quả phiên**
```
           82 điểm
   ✓ 7 đúng   ≈ 2 gần đúng   ✕ 1 sai
Câu cần xem lại
  quả táo → apple        (bạn gõ: aple)
  ...
[ Luyện lại câu sai ]   [ Phiên mới ]   [ Về tổng quan ]
```

**Lịch sử** (`/history`) — danh sách phiên theo ngày: thời gian, chiều hỏi, bộ từ, số câu, điểm;
bấm vào để xem chi tiết từng câu.

**Cài đặt** (`/settings`) — tên hiển thị, email (chỉ xem), đổi / đặt mật khẩu, giao diện sáng / tối,
xóa tài khoản (vùng nguy hiểm, xác nhận bằng cách gõ email).

### Quy tắc UX chung

- Thao tác phá hủy (xóa từ, xóa bộ từ, xóa tài khoản) luôn có dialog xác nhận nêu rõ hậu quả.
- Sau khi lưu: toast ngắn ("Đã thêm 18 từ"); xóa một từ có nút "Hoàn tác" trong toast 5 giây.
- Trạng thái tải: skeleton cho danh sách, không dùng spinner toàn trang.
- Mọi icon-only button có `aria-label`; điều hướng bằng bàn phím đầy đủ; focus ring luôn hiện.
- Kiểm tra giao diện ở 375 / 768 / 1024 / 1440px, không có cuộn ngang.

## 12. Docker và triển khai

- **Dev** — `docker compose up`: `postgres:18`, `mailpit` (bắt email, UI ở `:8025`), `backend`
  (build bằng Gradle trong image JDK 25, hot reload bằng Spring DevTools + mount source), `frontend`
  (Vite dev server, proxy `/api`, `/oauth2`, `/login/oauth2` → backend). Mở `http://localhost:5173`.
- **Image chạy thật** (làm sẵn trong bản đầu, chạy thử được local bằng `docker-compose.prod.yml`):
  - `web`: nginx chứa bản build SPA + proxy tới `api`.
  - `api`: multi-stage (build với JDK 25 → chạy trên JRE 25 tối giản, user không phải root),
    healthcheck `/actuator/health`, chạy được nhiều bản sao.
  - Mọi cấu hình qua biến môi trường → chạy được trên bất kỳ nơi nào chạy container.
- **Triển khai lên cloud — để sau** (người dùng chưa chốt nhà cung cấp). Ghi chú cho lúc chọn:
  - AWS: ECS Fargate (hoặc một EC2 + docker compose) + RDS PostgreSQL + SES (email); dễ scale nhất.
  - Cloudflare: Pages/Workers **không chạy được Spring Boot (JVM)** trực tiếp; Cloudflare phù hợp làm
    DNS / CDN / TLS đứng trước, còn backend + Postgres vẫn phải chạy ở nơi khác.
  - VPS (Hetzner, DigitalOcean…): rẻ nhất, một máy + docker compose + Caddy (TLS tự động).
- **CI (GitHub Actions)**: mỗi push / PR chạy test backend (có Testcontainers), test frontend, kiểm tra
  client OpenAPI, build image (chưa đẩy lên registry). E2E Playwright chạy trên docker compose.

## 13. Chiến lược test

| Tầng | Công cụ | Bao phủ |
|---|---|---|
| Chấm điểm, chuẩn hóa, parse | JUnit (thuần) | 61 case chuyển từ bản cũ (gồm hàng đợi hỏi lại) + case mới |
| Service / repository | JUnit + Testcontainers | quy tắc nghiệp vụ, transaction, bộ đếm |
| API | MockMvc + Testcontainers | mọi endpoint, validation, **cô lập dữ liệu giữa 2 người dùng** |
| Ranh giới module | Spring Modulith `verify()` | không vi phạm phụ thuộc |
| Component | Vitest + Testing Library | form, màn hình luyện tập, phím tắt Enter |
| Luồng chính | Playwright | đăng ký → mở email xác minh trong Mailpit → tạo bộ → thêm từ → luyện → xem lịch sử; quên mật khẩu |
| Đăng nhập Google | MockMvc + giả lập OIDC | 3 trường hợp liên kết tài khoản ở §6 (không gọi Google thật trong test) |

Viết test trước khi viết code (TDD) cho logic nghiệp vụ.

## 14. Lộ trình

1. **Nền móng** — xóa mã cũ, dựng monorepo, docker compose, Spring Boot rỗng + Flyway, Vite + shadcn,
   design tokens, CI.
2. **Tài khoản** — đăng ký / đăng nhập email, phiên, CSRF, bảo vệ route, xác minh email, quên mật khẩu
   (Mailpit); rồi Google OAuth2 (cần OAuth Client của người dùng, xem hướng dẫn kèm theo).
3. **Bộ từ & từ** — CRUD, tìm kiếm, dán hàng loạt, trùng.
4. **Chấm điểm** — chuyển logic + 61 test sang Java.
5. **Luyện tập** — phiên, câu hỏi, trả lời, hỏi lại, "Tính là đúng", kết quả.
6. **Lịch sử & Tổng quan** — danh sách phiên, chi tiết, số liệu.
7. **Cài đặt** — tên, mật khẩu, giao diện, xóa tài khoản.
8. **Đóng gói** — image chạy thật, `docker-compose.prod.yml` chạy thử local. (Deploy lên cloud: dự án
   riêng sau khi chọn nhà cung cấp.)

Mỗi giai đoạn chạy được và test được độc lập; kế hoạch chi tiết từng bước được viết riêng sau khi
bản thiết kế này được duyệt.

## 15. Để lại cho người triển khai

- Tên package, cách đặt tên class / DTO, cấu trúc thư mục chi tiết trong từng module.
- Phiên bản vá cụ thể của các thư viện (chọn bản ổn định mới nhất, đã phát hành ≥ 2 tuần).
- Chi tiết thiết kế từng component shadcn, icon cụ thể, câu chữ giao diện (giữ giọng thân thiện, ngắn gọn).
- Cách tổ chức query key TanStack Query, cấu hình nginx chi tiết.
