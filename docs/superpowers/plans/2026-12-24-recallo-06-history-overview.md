# Recallo 06 — Lịch sử & Tổng quan: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Trang Lịch sử (danh sách phiên theo ngày, chi tiết từng câu) và trang Tổng quan (lời chào, nút luyện nhanh
theo thiết lập lần trước, tổng số từ, số từ hay sai, số ngày học liên tiếp, điểm 7 phiên gần nhất, bộ từ).

**Architecture:** Lịch sử là dữ liệu của `practice`: thêm `GET /api/v1/practice-sessions?page=&size=` vào
`PracticeController`, còn chi tiết dùng lại `GET /api/v1/practice-sessions/{id}` (đã trả `results` khi phiên kết thúc,
thêm `startedAt` / `finishedAt` / `deckIds`). Module mới `app.recallo.stats` chỉ làm Tổng quan: gom số liệu qua hai API
công khai `practice.PracticeApi` (mới) và `vocabulary.VocabularyApi` (thêm `countEntries`), tính chuỗi ngày bằng hàm
thuần, mở `GET /api/v1/stats/overview?timeZone=`. Frontend: `features/history` (`/history`, `/history/:sessionId`) và
`features/overview` (`/`). Không có migration (index `practice_sessions (user_id, started_at desc)` đã có từ V4).

**Tech Stack:** Spring Boot 4.2, Spring Data JPA, Spring Modulith; React 19, TanStack Query 5 (`useInfiniteQuery`),
React Router 8, shadcn/ui, lucide-react, MSW v3, Vitest.

**Spec:** `docs/superpowers/specs/2026-12-19-recallo-design.md` (§6 module `stats`, §7 `practice_sessions`, §9
`GET /practice-sessions?page=`, `GET /stats/overview`, §11 "Tổng quan", "Lịch sử", "Quy tắc UX chung") ·
**Lộ trình:** `docs/superpowers/plans/2026-12-19-recallo-roadmap.md` (05 → 06)

## Global Constraints

- Nhánh `feat/plan-06-history-overview` từ `main` mới nhất. Commit tiếng Anh, Conventional Commits, scope `practice`,
  `vocabulary`, `stats`, `frontend`, `docs` (`.claude/rules/git.md`), kết thúc bằng dòng `Co-Authored-By` của phiên.
- **Mọi định danh bằng tiếng Anh**, kể cả tên method test; tiếng Việt chỉ trong chuỗi hiển thị, `detail` lỗi,
  comment, `it('…')`, `@DisplayName` (`.claude/rules/naming.md`).
- Ranh giới module: `stats` chỉ dùng `identity.AuthUser`, `practice.PracticeApi` (+ record lồng),
  `vocabulary.VocabularyApi` (+ record lồng), `shared.*`. `practice` không phụ thuộc `stats`. `ModularityTests` xanh.
- Không migration mới, không sửa V1–V4.
- **Phiên được tính** (trong lịch sử, điểm gần đây, chuỗi ngày) = `status = 'finished'` **và** `answered_count > 0`.
  Phiên đang làm và phiên dừng khi chưa trả lời câu nào không xuất hiện ở đâu cả.
- Ngày của một phiên = ngày của `started_at` theo múi giờ người dùng (không dùng `finished_at`: job đóng phiên cũ kết
  thúc phiên sau tới 24 giờ). Frontend gửi IANA timezone (`Intl.DateTimeFormat().resolvedOptions().timeZone`).
- Chuỗi ngày học liên tiếp: số ngày liền nhau có phiên được tính, đếm lùi từ **hôm nay**; nếu hôm nay chưa học thì đếm
  từ **hôm qua** (chuỗi chưa đứt cho tới hết ngày); không có hôm nay lẫn hôm qua → 0.
- "Từ hay sai" = `wrong_count ≥ 1` **và** `wrong_count ≥ correct_count` (giống phạm vi `hard` của kế hoạch 05).
- Phân trang lịch sử: `page` ≥ 0 (mặc định 0), `size` 1–100 (mặc định 20), thông báo lỗi giống `GET /entries`
  ("Trang không hợp lệ", "Kích thước trang cần 1–100"). Sắp xếp `started_at desc, id desc` (ổn định khi trùng giờ).
- Mọi truy vấn lọc theo `user_id` người đang đăng nhập; phiên của người khác → 404 `SESSION_NOT_FOUND`.
- API dưới `/api/v1`, mỗi endpoint có `@Operation(operationId = "...")` cố định. Đổi API thì cập nhật hợp đồng:
  `UPDATE_OPENAPI=1 backend/scripts/gradle-docker.sh test --tests '*OpenApiContractTest'` rồi
  `cd frontend && npm run api:gen`, commit `frontend/src/lib/api/openapi.json` và `schema.d.ts` trong cùng task.
- Frontend: chỉ token màu, thành phần shadcn trong `src/components/ui`, icon lucide, vùng chạm ≥ 44px, mobile-first
  (không cuộn ngang ở 375px), icon-only button / link có `aria-label`, `PageHeader` cho mỗi trang, skeleton khi tải
  (không spinner toàn trang), kết quả chấm luôn icon + chữ (dùng `GradeBadge`) (`.claude/rules/frontend.md`).
- Định dạng thời gian bằng `Intl.DateTimeFormat('vi-VN', { timeZone })`: giờ "10:00"; ngày đầy đủ
  "Thứ Hai, 21/12/2026" (`weekday: 'long', day: '2-digit', month: '2-digit', year: 'numeric'`); ngày ngắn "21/12"
  ghép từ `formatToParts` (vi-VN với chỉ `day` + `month` cho ra "21-12", không dùng trực tiếp).
- Nhãn chiều hỏi: `vi-en` "Việt → Anh", `en-vi` "Anh → Việt", `mix` "Trộn".
- Test frontend phụ thuộc ngày giờ cố định múi giờ và "bây giờ" như sau:
  `vi.spyOn(Intl.DateTimeFormat.prototype, 'resolvedOptions')` trả `timeZone: 'Asia/Ho_Chi_Minh'` (giữ các field khác)
  và `vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-12-24T03:00:00Z') })`, khôi phục trong `afterEach`.
  Hàm thuần trong `format.ts` nhận `now` / `timeZone` làm tham số nên test không cần mock.
- Không đọc / in `.env`.

### Mã lỗi mới

Không có. `timeZone` sai / thiếu ở `GET /stats/overview` → `400 VALIDATION_FAILED`, field `timeZone`,
"Múi giờ không hợp lệ" (giống kế hoạch 05).

### Rulings đã chốt khi viết kế hoạch

1. **Lịch sử ở `practice`, không ở `stats`** (lệch §6 của spec, khớp §9): danh sách là một truy vấn trên bảng của
   `practice`, chi tiết đã có sẵn ở `GET /practice-sessions/{id}`. Đặt chúng ở `stats` sẽ phải nhân đôi DTO chi tiết.
   Vì vậy `PracticeApi` của lộ trình bỏ `listFinished` / `findDetail`, chỉ còn `recentFinished` + `practiceDays`.
2. **Không tạo sự kiện `PracticeSessionFinished`**: chưa có listener nào (Tổng quan đọc trực tiếp qua `PracticeApi`).
   Kế hoạch sau cần thì thêm. Task 3 cập nhật lộ trình cho khớp (ruling 1 và 2).
3. **Tên bộ từ ghép ở frontend** từ `useDecks()` (đã cache, tối đa 200 bộ). Bộ đã xóa không còn trong danh sách:
   phiên còn ít nhất một bộ thì chỉ hiện các bộ còn lại; không còn bộ nào thì hiện "Bộ từ đã xóa". Phiên `retry`
   (`deckIds` rỗng) hiện "Luyện lại câu sai".
4. **Biểu đồ điểm không dùng Recharts** (lệch §10 của spec): 7 cột điểm 0–100 vẽ bằng `div` + token màu, không thêm
   thư viện (bundle đã vượt cảnh báo 500 kB). Đọc skill `dataviz` trước khi viết component biểu đồ.
5. **Chuỗi ngày tính ở Java**: `practiceDays` lấy `started_at` của các phiên được tính rồi đổi sang `LocalDate` bằng
   `ZoneId` trong Java, không dùng `AT TIME ZONE` của Postgres (tránh lệch dấu múi giờ dạng offset kiểu POSIX).
6. **Nút "Bắt đầu luyện" ở Tổng quan tạo phiên ngay** bằng thiết lập lần trước (`loadSetup`), các bộ đã xóa bị bỏ.
   Không còn bộ nào trong thiết lập thì dùng tất cả bộ (giống trang thiết lập). Logic chọn bộ chuyển sang
   `setup.ts` (`resolveSetup`) để hai trang dùng chung.
7. **Chi tiết phiên trong lịch sử có nút "Luyện lại câu sai"** khi có câu sai / gần đúng (dùng `useCreateSession`
   với `sourceSessionId`, giống `ResultView`).

## Review Focus

1. **Phiên không được tính lọt vào số liệu**: phiên đang làm, phiên dừng khi `answered_count = 0` không xuất hiện trong
   lịch sử, điểm 7 phiên, chuỗi ngày. Task 1 (`listsOnlyFinishedAnsweredSessions`), Task 2 (`ignoresUncountedSessions`).
2. **Ranh giới ngày theo múi giờ**: phiên bắt đầu `2026-12-23T17:30:00Z` là ngày 24/12 ở `Asia/Ho_Chi_Minh` nhưng là
   23/12 ở `UTC`. Cả chuỗi ngày (Task 2 `practiceDaysUseUserZone`) lẫn nhóm ngày ở trang Lịch sử (Task 4
   `groupByDay` test) phải theo múi giờ người dùng.
3. **Bộ từ đã xóa / phiên luyện lại** trong danh sách lịch sử: không vỡ trang, hiện đúng nhãn ở ruling 3. Task 4.
4. **Mở chi tiết phiên của người khác / không tồn tại** bằng URL `/history/:id`: trang hiện "Không tìm thấy phiên luyện
   tập" kèm link về Lịch sử, không thử lại vô hạn. Task 5.
5. **Thiết lập lần trước trỏ tới bộ đã xóa hoặc chưa có** (localStorage trống / của người dùng khác trên cùng máy): nút
   luyện nhanh không bao giờ gửi `deckIds` rỗng hay toàn bộ lạ; hết từ phù hợp thì hiện "Chọn lại" thay vì nút tạo
   phiên. Task 6.

---

## File Structure

Backend (`backend/src/main/java/app/recallo/`):

| File | Trách nhiệm |
|---|---|
| `practice/web/PracticeDtos.java` | Thêm `SessionSummary`, `SessionSummaryPage`; `SessionState` thêm `deckIds`, `startedAt`, `finishedAt` |
| `practice/web/PracticeController.java` | Thêm `GET /practice-sessions` |
| `practice/application/PracticeService.java` | Thêm `list` |
| `practice/persistence/PracticeSessionRepository.java` | Truy vấn phiên được tính (trang, gần đây, thời điểm bắt đầu) |
| `practice/PracticeApi.java` | Interface công khai cho `stats` + `record FinishedSession` |
| `practice/application/PracticeStats.java` | `@Service` implements `PracticeApi` |
| `vocabulary/VocabularyApi.java`, `vocabulary/application/PracticeEntries.java`, `vocabulary/persistence/EntryRepository.java` | Thêm `countEntries` |
| `stats/package-info.java` | `@ApplicationModule(displayName = "Stats")` |
| `stats/domain/Streak.java` | Hàm thuần tính chuỗi ngày |
| `stats/application/OverviewService.java` | Gom số liệu Tổng quan |
| `stats/web/StatsController.java`, `stats/web/StatsDtos.java` | REST + DTO |

Frontend (`frontend/src/`):

| File | Trách nhiệm |
|---|---|
| `features/history/api.ts` | `useHistory` (infinite) |
| `features/history/format.ts` | `groupByDay`, `formatTime`, `formatShortDate`, `directionLabel`, `deckLabel` |
| `features/history/HistoryPage.tsx` | `/history` |
| `features/history/SessionDetailPage.tsx` | `/history/:sessionId` |
| `features/overview/api.ts` | `useOverview` |
| `features/overview/OverviewPage.tsx` | `/` |
| `features/overview/QuickStartCard.tsx` | "Sẵn sàng ôn N từ?" |
| `features/overview/ScoreChart.tsx` | Điểm 7 phiên gần nhất |
| `features/practice/setup.ts` | Thêm `resolveSetup` (dùng chung với `PracticeSetupPage`) |
| `app/router.tsx` | Route `history/:sessionId` |

Lệnh chung: backend `backend/scripts/gradle-docker.sh test --tests '<pattern>'`; frontend `cd frontend && npx vitest run <file>`.

---

### Task 1: API danh sách lịch sử và mốc thời gian của phiên

**Files:**
- Modify: `practice/web/PracticeDtos.java`, `practice/web/PracticeController.java`,
  `practice/application/PracticeService.java`, `practice/persistence/PracticeSessionRepository.java`
- Modify: `frontend/src/lib/api/openapi.json`, `frontend/src/lib/api/schema.d.ts` (sinh lại)
- Test: `backend/src/test/java/app/recallo/practice/web/PracticeHistoryApiTest.java` (MockMvc + `as(user)`; tạo phiên
  trực tiếp qua `PracticeSessionRepository` / `PracticeQuestionRepository` như `PracticeSessionApiTest`)

**Interfaces:**
- Produces — DTO (JSON camelCase, mã chuỗi như DB):
  - `SessionSummary(UUID id, String direction, String scope, List<UUID> deckIds, int questionCount, int answeredCount,
    int score, Instant startedAt, Instant finishedAt)`.
  - `SessionSummaryPage(List<SessionSummary> items, int page, int size, long totalItems, int totalPages)`.
  - `SessionState` thêm ở cuối: `List<UUID> deckIds, Instant startedAt, Instant finishedAt` (`finishedAt` null khi
    đang làm). Các field cũ giữ nguyên.
- `PracticeService.list(UUID userId, Integer page, Integer size): SessionSummaryPage`.
- `PracticeSessionRepository.findCounted(UUID userId, Pageable pageable): Page<PracticeSession>`: điều kiện "phiên
  được tính" (Global Constraints), sắp xếp `startedAt desc, id desc`.
- Endpoint: `GET /api/v1/practice-sessions?page=&size=` → `SessionSummaryPage`, `operationId = "listPracticeSessions"`.

- [ ] **Step 1: Write the failing test**

```java
@Test void listsOnlyFinishedAnsweredSessions()  // A có 3 phiên: finished answered 2 score 80; finished answered 0;
                                                // in_progress → items có đúng 1 phiên, score 80, answeredCount 2 (Review Focus 1)
@Test void ordersNewestFirstAndPages()          // 3 phiên được tính, started_at khác nhau, size=2 → page 0 có 2 phiên mới nhất,
                                                // totalItems 3, totalPages 2; page=1 có phiên cũ nhất
@Test void rejectsInvalidPaging()               // page=-1 → 400 field page; size=0 và size=101 → 400 field size
@Test void doesNotListOtherUsersSessions()      // phiên được tính của B không có trong danh sách của A
@Test void sessionStateIncludesTimestamps()     // GET /practice-sessions/{id} của phiên đã xong → deckIds, startedAt,
                                                // finishedAt khớp dữ liệu; phiên đang làm → finishedAt null
```

- [ ] **Step 2: Run test to verify it fails**

Run: `backend/scripts/gradle-docker.sh test --tests 'app.recallo.practice.web.PracticeHistoryApiTest'`
Expected: FAIL — `GET /practice-sessions` trả 405 / biên dịch lỗi (chưa có `SessionSummary`).

- [ ] **Step 3: Implement `PracticeService.list`, `findCounted`, endpoint, các field mới của `SessionState`**

Validation giống `EntryService.list` (gom `FieldError`, ném `ValidationException`).

- [ ] **Step 4: Run test, cập nhật hợp đồng OpenAPI**

Run: lệnh Step 2 → PASS; `backend/scripts/gradle-docker.sh test --tests 'app.recallo.practice.*'` → PASS (test cũ
của kế hoạch 05 không vỡ); rồi `UPDATE_OPENAPI=1 backend/scripts/gradle-docker.sh test --tests '*OpenApiContractTest'`,
`cd frontend && npm run api:gen && npm run typecheck`.
Expected: PASS; `schema.d.ts` có `listPracticeSessions`, `SessionSummaryPage`, `SessionState.startedAt`.

- [ ] **Step 5: Commit**

```bash
git add backend/src frontend/src/lib/api
git commit -m "feat(practice): list finished practice sessions for history"
```

---

### Task 2: `PracticeApi` và đếm từ cho Tổng quan

**Files:**
- Create: `practice/PracticeApi.java`, `practice/application/PracticeStats.java`
- Modify: `practice/persistence/PracticeSessionRepository.java`, `vocabulary/VocabularyApi.java`,
  `vocabulary/application/PracticeEntries.java`, `vocabulary/persistence/EntryRepository.java`
- Test: `backend/src/test/java/app/recallo/practice/application/PracticeStatsTest.java`,
  `backend/src/test/java/app/recallo/vocabulary/application/PracticeEntriesTest.java` (thêm case)

**Interfaces:**
- Consumes: `findCounted` / điều kiện "phiên được tính" (Task 1).
- Produces:
  - `app.recallo.practice.PracticeApi`:
    - `record FinishedSession(UUID id, int score, Instant startedAt)`
    - `List<FinishedSession> recentFinished(UUID userId, int limit)`: phiên được tính, mới nhất trước, tối đa `limit`.
    - `List<LocalDate> practiceDays(UUID userId, ZoneId zone)`: ngày (theo `zone`) của `started_at` các phiên được
      tính, không trùng, giảm dần. Đổi ngày trong Java (ruling 5).
  - `PracticeStats`: `@Service @Transactional(readOnly = true)` implements `PracticeApi`.
  - `VocabularyApi` thêm `record EntryCounts(long total, long hard)` và `EntryCounts countEntries(UUID userId)`.
    `hard` theo định nghĩa "Từ hay sai" (Global Constraints). Một truy vấn đếm có điều kiện; không có từ → `(0, 0)`.

- [ ] **Step 1: Write the failing tests**

```java
// PracticeStatsTest (@SpringBootTest + TestcontainersConfig, Clock thật; ghi phiên qua repository)
@Test void recentFinishedIsNewestFirstAndLimited()  // 9 phiên được tính → recentFinished(user, 7) có 7 phiên, mới nhất trước
@Test void ignoresUncountedSessions()               // phiên in_progress và finished answered 0 không có trong recentFinished
                                                    // lẫn practiceDays (Review Focus 1)
@Test void practiceDaysUseUserZone()                // phiên started 2026-12-23T17:30:00Z → practiceDays(user, Asia/Ho_Chi_Minh)
                                                    // == [2026-12-24]; practiceDays(user, UTC) == [2026-12-23] (Review Focus 2)
@Test void practiceDaysAreDistinctAndDescending()   // 2 phiên cùng ngày + 1 phiên hôm trước → 2 ngày, mới trước
@Test void doesNotSeeOtherUsersSessions()           // phiên của B không ảnh hưởng kết quả của A

// PracticeEntriesTest
@Test void countsEntriesAndHardEntries()            // từ (correct, wrong): (0,0), (3,1), (1,1), (0,2) → total 4, hard 2;
                                                    // từ của người khác không tính; người không có từ → (0, 0)
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `backend/scripts/gradle-docker.sh test --tests 'app.recallo.practice.application.PracticeStatsTest' --tests 'app.recallo.vocabulary.application.PracticeEntriesTest'`
Expected: FAIL — biên dịch lỗi (`PracticeApi`, `countEntries` chưa có).

- [ ] **Step 3: Implement `PracticeApi`, `PracticeStats`, truy vấn repository, `countEntries`**

- [ ] **Step 4: Run tests to verify they pass**

Run: lệnh Step 2, rồi `backend/scripts/gradle-docker.sh test --tests 'app.recallo.ModularityTests'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend/src
git commit -m "feat(practice): expose recent scores and practice days to other modules"
```

---

### Task 3: Module `stats` — chuỗi ngày và `GET /stats/overview`, tài liệu

**Files:**
- Create: `stats/package-info.java`, `stats/domain/Streak.java`, `stats/application/OverviewService.java`,
  `stats/web/StatsController.java`, `stats/web/StatsDtos.java`
- Modify: `frontend/src/lib/api/openapi.json`, `frontend/src/lib/api/schema.d.ts` (sinh lại), `CLAUDE.md`,
  `docs/superpowers/plans/2026-12-19-recallo-roadmap.md`
- Test: `backend/src/test/java/app/recallo/stats/domain/StreakTest.java` (JUnit thuần),
  `backend/src/test/java/app/recallo/stats/web/OverviewApiTest.java` (MockMvc + `as(user)`)

**Interfaces:**
- Consumes: `PracticeApi.recentFinished` / `practiceDays`, `VocabularyApi.countEntries` (Task 2).
- Produces:
  - `Streak.days(List<LocalDate> practiceDays, LocalDate today): int` (thuần; `practiceDays` không trùng, thứ tự bất kỳ).
  - DTO: `RecentScore(UUID sessionId, int score, Instant startedAt)`,
    `Overview(long entryCount, long hardCount, int streakDays, List<RecentScore> recentScores)`.
    `recentScores` tối đa 7, **cũ nhất trước** (thứ tự vẽ biểu đồ từ trái sang phải).
  - `OverviewService.overview(UUID userId, String timeZone): Overview`. "Hôm nay" = `LocalDate.now(clock.withZone(zone))`.
  - Endpoint: `GET /api/v1/stats/overview?timeZone=` → `Overview`, `operationId = "getOverview"`.

- [ ] **Step 1: Write the failing tests**

```java
// StreakTest — today = 2026-12-24
@Test void noDaysIsZero()                    // [] → 0
@Test void countsBackFromToday()             // [24, 23, 22] → 3
@Test void countsFromYesterdayWhenNotYetToday() // [23, 22] → 2
@Test void stopsAtFirstGap()                 // [24, 23, 21, 20] → 2
@Test void oldDaysOnlyIsZero()               // [22, 21] → 0
@Test void ignoresOrder()                    // [22, 24, 23] → 3

// OverviewApiTest — Clock cố định 2026-12-24T03:00:00Z (10:00 giờ VN), như các test API dùng Clock khác
@Test void returnsTotalsStreakAndRecentScores() // 4 từ (2 hay sai); phiên được tính ngày 24 và 23 (giờ VN), score 60 rồi 90
                                                // → entryCount 4, hardCount 2, streakDays 2, recentScores [60, 90] (cũ trước)
@Test void newUserHasEmptyOverview()         // không từ, không phiên → 0, 0, 0, []
@Test void rejectsInvalidTimeZone()          // timeZone "Mars/Olympus" và thiếu timeZone → 400 field timeZone
@Test void isolatesUsers()                   // số liệu của B không có trong overview của A
@Test void requiresLogin()                   // không đăng nhập → 401 UNAUTHENTICATED
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `backend/scripts/gradle-docker.sh test --tests 'app.recallo.stats.*'`
Expected: FAIL — biên dịch lỗi (module `stats` chưa có).

- [ ] **Step 3: Implement `Streak`, `OverviewService`, controller, DTO**

Kiểm tra `timeZone` như `PracticeService.parseZone` (thiếu / rỗng / `DateTimeException` → `FieldError("timeZone",
"Múi giờ không hợp lệ")`).

- [ ] **Step 4: Run tests, cập nhật hợp đồng OpenAPI**

Run: lệnh Step 2 và `--tests 'app.recallo.ModularityTests'` → PASS; rồi
`UPDATE_OPENAPI=1 backend/scripts/gradle-docker.sh test --tests '*OpenApiContractTest'`,
`cd frontend && npm run api:gen && npm run typecheck`.
Expected: PASS; `schema.d.ts` có `getOverview`, `Overview`.

- [ ] **Step 5: Cập nhật tài liệu**

- `CLAUDE.md`: thêm mục "Module stats (tổng quan)". Nội dung: `stats` chỉ đọc qua `PracticeApi`
  (`recentFinished`, `practiceDays`) và `VocabularyApi.countEntries`; định nghĩa "phiên được tính"; ngày theo
  `started_at` ở múi giờ người dùng; quy tắc chuỗi ngày; lịch sử nằm ở `practice` (`GET /practice-sessions`).
- Lộ trình, mục "05 → 06": thay bằng `PracticeApi` thực tế của Task 2, ghi ruling 1 và 2 (bỏ `listFinished`,
  `findDetail`, `PracticeSessionFinished`).

- [ ] **Step 6: Run backend suite**

Run: `backend/scripts/gradle-docker.sh test`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 7: Commit**

```bash
git add backend/src frontend/src/lib/api CLAUDE.md docs/superpowers/plans/2026-12-19-recallo-roadmap.md
git commit -m "feat(stats): add overview with totals, streak and recent scores"
```

---

### Task 4: Frontend — trang Lịch sử

**Files:**
- Create: `features/history/api.ts`, `features/history/format.ts`
- Modify: `features/history/HistoryPage.tsx`, `features/practice/api.ts` (export `browserTimeZone`)
- Test: `features/history/format.test.ts`, `features/history/HistoryPage.test.tsx` (MSW + `Providers` +
  `createMemoryRouter`, như `ResultView.test.tsx`)

**Interfaces:**
- Consumes: `GET /api/v1/practice-sessions` (Task 1); `useDecks`, `type Deck` từ `@/features/decks/api`.
- Produces:
  - `api.ts`: `type SessionSummary = components['schemas']['SessionSummary']`, `HISTORY_KEY = ['practice-history']`,
    `HISTORY_PAGE_SIZE = 20`, `useHistory()` (`useInfiniteQuery`, `getNextPageParam` như `useEntries`).
  - `format.ts`:
    - `interface DayGroup { key: string /* YYYY-MM-DD */; label: string; items: SessionSummary[] }`
    - `groupByDay(items: SessionSummary[], now: Date, timeZone: string): DayGroup[]`: giữ thứ tự đầu vào, nhóm theo
      ngày của `startedAt` ở `timeZone`; nhãn "Hôm nay" / "Hôm qua" / ngày đầy đủ.
    - `formatTime(iso: string, timeZone: string): string` → "10:00".
    - `formatShortDate(iso: string, timeZone: string): string` → "21/12".
    - `directionLabel(code: string | undefined): string` (nhãn ở Global Constraints).
    - `deckLabel(session: Pick<SessionSummary, 'scope' | 'deckIds'>, decks: Deck[]): string` (ruling 3; tên nối bằng ", ").
- `features/practice/api.ts`: `export const browserTimeZone` (đang là hằng nội bộ; không đổi hành vi).
- Trang dùng `browserTimeZone()` và `new Date()` lúc render. Mỗi phiên là một `Link` tới `/history/{id}`, `aria-label`
  dạng "Phiên 10:00, Việt → Anh, IELTS, 82 điểm". Dòng hiển thị: giờ · chiều hỏi · bộ từ · "8/10 câu" (answered /
  questionCount) · "82 điểm".
- Trạng thái: đang tải → `Skeleton`; trống → "Chưa có phiên luyện tập nào" + link "Bắt đầu luyện tập" (`/practice`);
  còn trang → nút "Xem thêm" (khóa khi đang tải); lỗi → `Alert` kèm nút "Thử lại".

- [ ] **Step 1: Write the failing tests**

```ts
// format.test.ts — tz = 'Asia/Ho_Chi_Minh', now = new Date('2026-12-24T03:00:00Z')
it('nhóm phiên theo ngày ở múi giờ người dùng')    // startedAt 2026-12-23T17:30:00Z vào nhóm "Hôm nay" (24/12 giờ VN);
                                                    // 2026-12-23T16:30:00Z vào "Hôm qua"; 2026-12-21T03:00:00Z → "Thứ Hai, 21/12/2026"
                                                    // (Review Focus 2)
it('giữ thứ tự mới nhất trước trong và giữa các nhóm')
it('định dạng giờ và ngày ngắn')                    // formatTime('2026-12-21T03:00:00Z', tz) === '10:00'; formatShortDate(...) === '21/12'
it('ghi nhãn bộ từ, bộ đã xóa và phiên luyện lại')  // deckIds [a, xóa] → "IELTS"; [xóa] → "Bộ từ đã xóa"; scope retry → "Luyện lại câu sai"
                                                    // (Review Focus 3)

// HistoryPage.test.tsx
it('hiện phiên theo nhóm ngày kèm điểm và số câu')  // heading "Hôm nay"; link name chứa "82 điểm"; chữ "8/10 câu"
it('mở chi tiết khi bấm vào phiên')                 // click link → route /history/s1
it('tải thêm trang khi bấm Xem thêm')               // totalPages 2 → nút "Xem thêm"; bấm → phiên trang 2 xuất hiện, nút biến mất
it('hiện trạng thái trống')                         // items [] → "Chưa có phiên luyện tập nào", link "Bắt đầu luyện tập" tới /practice
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd frontend && npx vitest run src/features/history`
Expected: FAIL — không tìm thấy module `./format`.

- [ ] **Step 3: Implement `api.ts`, `format.ts`, `HistoryPage`**

- [ ] **Step 4: Run tests to verify they pass**

Run: lệnh Step 2, rồi `npm run typecheck && npm run lint`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/features/history frontend/src/features/practice/api.ts
git commit -m "feat(frontend): add practice history page grouped by day"
```

---

### Task 5: Frontend — chi tiết phiên

**Files:**
- Create: `features/history/SessionDetailPage.tsx`
- Modify: `app/router.tsx` (thêm `{ path: 'history/:sessionId', element: <SessionDetailPage /> }` trong `appRoutes`)
- Test: `features/history/SessionDetailPage.test.tsx`

**Interfaces:**
- Consumes: `useSession(id)`, `useCreateSession()`, `type SessionState` từ `@/features/practice/api`; `GradeBadge` từ
  `@/features/practice/GradeBadge`; `useDecks`; `format.ts` (Task 4).
- Trang: `PageHeader` tiêu đề "Chi tiết phiên". Có link quay lại "Lịch sử" (`/history`). Phần đầu: ngày đầy đủ + giờ,
  chiều hỏi, bộ từ (`deckLabel`), "{score} điểm", số đúng / gần đúng / sai theo `firstGrade` (icon + chữ như
  `ResultView`). Danh sách mọi câu theo `position`: `prompt` nối "; " → `answers` nối "; ", `GradeBadge`, "Bạn gõ: …".
  Câu chưa trả lời (`firstGrade` không có) hiện "Chưa trả lời". Có câu `near` / `wrong` → nút "Luyện lại câu sai"
  (ruling 7; thành công → `/practice/{id}`, lỗi → `toast.error`).
- Phiên chưa kết thúc (`status !== 'finished'`) → "Phiên này chưa kết thúc" + link "Tiếp tục luyện" tới `/practice/{id}`.
- 404 → "Không tìm thấy phiên luyện tập" + link "Về lịch sử" (`useSession` đã không thử lại khi 404).

- [ ] **Step 1: Write the failing tests**

```ts
it('hiện điểm, thời gian và từng câu của phiên')   // startedAt 2026-12-21T03:00:00Z → "Thứ Hai, 21/12/2026", "10:00"; "82 điểm";
                                                    // "quả táo → apple; an apple"; badge "Gần đúng"; "Bạn gõ: aple"
it('ghi chú câu chưa trả lời')                     // firstGrade undefined → "Chưa trả lời"
it('luyện lại câu sai từ chi tiết')                 // bấm "Luyện lại câu sai" → POST body { sourceSessionId: 's1' } → route /practice/s2
it('ẩn nút luyện lại khi không có câu sai')
it('hiện thông báo khi không tìm thấy phiên')       // GET 404 SESSION_NOT_FOUND → "Không tìm thấy phiên luyện tập", link "Về lịch sử"
                                                    // (Review Focus 4)
it('mời tiếp tục khi phiên chưa kết thúc')          // status in_progress → link "Tiếp tục luyện" tới /practice/s1
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd frontend && npx vitest run src/features/history/SessionDetailPage.test.tsx`
Expected: FAIL — không tìm thấy module `./SessionDetailPage`.

- [ ] **Step 3: Implement `SessionDetailPage`, thêm route**

- [ ] **Step 4: Run tests to verify they pass**

Run: lệnh Step 2, rồi `npm run typecheck && npm run lint`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/features/history frontend/src/app/router.tsx
git commit -m "feat(frontend): add practice session detail page"
```

---

### Task 6: Frontend — trang Tổng quan, kiểm tra toàn bộ

**Files:**
- Create: `features/overview/api.ts`, `features/overview/QuickStartCard.tsx`, `features/overview/ScoreChart.tsx`
- Modify: `features/overview/OverviewPage.tsx`, `features/practice/setup.ts`, `features/practice/PracticeSetupPage.tsx`
- Test: `features/practice/setup.test.ts` (thêm case), `features/overview/OverviewPage.test.tsx`,
  `features/overview/ScoreChart.test.tsx`

**Interfaces:**
- Consumes: `GET /api/v1/stats/overview` (Task 3); `useMe` (`@/features/auth/use-me`); `useDecks`;
  `useCandidateCount`, `useCreateSession` (`@/features/practice/api`); `loadSetup`, `resolveSetup` (`setup.ts`);
  `formatShortDate` (Task 4), `browserTimeZone` (`@/features/practice/api`, export ở Task 4).
- Produces:
  - `setup.ts`: `resolveSetup(saved: PracticeSetup, availableDeckIds: string[], preferredDeckId?: string | null):
    PracticeSetup`. Ưu tiên `preferredDeckId` nếu có trong danh sách; không thì phần giao của `saved.deckIds` với
    danh sách; rỗng thì toàn bộ danh sách. Thay `initialSetup` trong `PracticeSetupPage` bằng hàm này (không đổi hành vi).
  - `overview/api.ts`: `type Overview = components['schemas']['Overview']`,
    `type RecentScore = components['schemas']['RecentScore']`, `OVERVIEW_KEY = ['stats-overview']`,
    `useOverview()` (gửi `timeZone`).
  - `ScoreChart({ scores }: { scores: RecentScore[] })`: mỗi phiên một cột cao `score%`, nhãn điểm trên cột, ngày ngắn
    dưới cột. Là `<ol>` có `aria-label="Điểm 7 phiên gần nhất"`, mỗi `<li>` có chữ cho trình đọc màn hình
    "21/12: 82 điểm". Màu `bg-primary`. Rỗng → "Chưa có phiên nào. Luyện tập để xem điểm ở đây."
  - `QuickStartCard({ decks }: { decks: Deck[] })`: thiết lập = `resolveSetup(loadSetup(), decks ids)`; số từ dùng
    `useCandidateCount`. N = `limit ?? count`, rồi `min(N, count)`. Đang đếm → skeleton. `count > 0` → "Sẵn sàng ôn
    {N} từ?" + nút "Bắt đầu luyện" (tạo phiên, thành công → `/practice/{id}`, lỗi → `toast.error`, khóa khi chờ).
    `count = 0` → "Chưa có từ phù hợp với lựa chọn lần trước" + link "Chọn lại" (`/practice`).
- Trang (`PageHeader` "Tổng quan", tiêu đề tab "Tổng quan · Recallo"): "Chào {displayName}". Chưa có từ
  (`entryCount = 0`) → thẻ trống "Bạn chưa có từ nào" + link "Thêm từ đầu tiên" tới `/decks/{decks[0].id}`
  (hoặc `/decks` khi không có bộ), không hiện thẻ luyện nhanh / biểu đồ. Có từ → `QuickStartCard`, ba ô số
  "{entryCount} từ đã lưu", "{hardCount} từ hay sai", "{streakDays} ngày liên tiếp", rồi `ScoreChart`, rồi
  "Bộ từ của bạn": 5 bộ đầu "{name} · {entryCount} từ" + link "Luyện" (`aria-label="Luyện bộ {name}"`, tới
  `/practice?deck={id}`), hơn 5 bộ thì có link "Xem tất cả bộ từ" (`/decks`). Đang tải → skeleton từng khối.

- [ ] **Step 1: Write the failing tests**

```ts
// setup.test.ts
it('ưu tiên bộ được chỉ định')               // resolveSetup(saved [a], [a, b], 'b').deckIds == ['b']
it('bỏ bộ đã xóa khỏi thiết lập lần trước')   // saved [a, x], available [a, b] → ['a'] (Review Focus 5)
it('dùng tất cả bộ khi không còn bộ nào')     // saved [x] hoặc [] → ['a', 'b']; giữ scope / direction / limit của saved

// ScoreChart.test.tsx
it('vẽ mỗi phiên một cột kèm chữ cho trình đọc màn hình')  // 2 điểm → list "Điểm 7 phiên gần nhất" có 2 listitem, "21/12: 82 điểm"
it('hiện lời nhắc khi chưa có phiên')

// OverviewPage.test.tsx (MSW: /me, /decks, /stats/overview, /practice-sessions/candidates, POST /practice-sessions)
it('chào người dùng và hiện số liệu')         // "Chào Ngọc"; "248 từ đã lưu"; "12 từ hay sai"; "5 ngày liên tiếp"
it('luyện nhanh theo thiết lập lần trước')    // localStorage setup limit 10 + count 64 → "Sẵn sàng ôn 10 từ?"; bấm "Bắt đầu luyện" →
                                              // POST body deckIds chỉ gồm bộ còn tồn tại, scope/direction/limit như đã lưu → /practice/s2
it('không đủ từ thì hỏi ít hơn')              // limit 20, count 3 → "Sẵn sàng ôn 3 từ?"
it('mời chọn lại khi không còn từ phù hợp')   // count 0 → "Chưa có từ phù hợp với lựa chọn lần trước", link "Chọn lại" tới /practice,
                                              // không có nút "Bắt đầu luyện" (Review Focus 5)
it('hiện trạng thái trống cho người dùng mới') // entryCount 0 → "Thêm từ đầu tiên" tới /decks/d1; không có "Sẵn sàng ôn"
it('liệt kê bộ từ với link luyện')            // link "Luyện bộ IELTS" tới /practice?deck=d1; 6 bộ → link "Xem tất cả bộ từ"
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd frontend && npx vitest run src/features/overview src/features/practice/setup.test.ts`
Expected: FAIL — `resolveSetup` chưa có, không tìm thấy module `./ScoreChart`.

- [ ] **Step 3: Implement `resolveSetup` (thay `initialSetup`), `overview/api.ts`, `ScoreChart`, `QuickStartCard`, `OverviewPage`**

Đọc skill `dataviz` trước khi viết `ScoreChart`.

- [ ] **Step 4: Kiểm tra toàn bộ**

Run: `backend/scripts/gradle-docker.sh test`;
`cd frontend && npm test && npm run typecheck && npm run lint && npm run build`
Expected: tất cả xanh (lint chỉ còn cảnh báo fast-refresh có sẵn).

- [ ] **Step 5: Kiểm tra trên trình duyệt (docker compose)**

`docker compose up -d --wait`, mở http://localhost:5173 ở 375px và 1280px: luyện xong 2 phiên → Tổng quan có 2 cột
điểm, "1 ngày liên tiếp"; bấm "Bắt đầu luyện" → vào phiên; Lịch sử nhóm "Hôm nay", mở chi tiết, "Luyện lại câu sai";
xóa một bộ đã luyện → lịch sử vẫn hiện, nhãn đúng ruling 3; không cuộn ngang.

- [ ] **Step 6: Commit**

```bash
git add frontend/src/features/overview frontend/src/features/practice
git commit -m "feat(frontend): add overview page with quick start and score chart"
```
