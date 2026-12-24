# Recallo 05 — Luyện tập (practice): Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Người dùng chọn bộ từ / phạm vi / chiều hỏi / số câu → luyện gõ đáp án từng câu, server chấm và giữ hàng
đợi hỏi lại (tải lại trang không mất tiến độ), "Tính là đúng", dừng / kết thúc xem điểm, "Luyện lại câu sai".

**Architecture:** Module `app.recallo.practice` (đã có `domain.grading` từ kế hoạch 04) thêm `domain` (entity phiên /
câu hỏi, chọn câu thuần), `persistence`, `application` (`PracticeService`, job đóng phiên cũ), `web`. Module
`vocabulary` mở bean công khai `app.recallo.vocabulary.VocabularyApi` để `practice` lấy từ và cập nhật bộ đếm — không
module nào đụng repository của module khác. Mỗi câu hỏi lưu **ảnh chụp** `prompt` và `answers` lúc tạo phiên nên chấm
được cả khi từ bị sửa / xóa giữa chừng. Frontend: tính năng `practice` gồm trang thiết lập (`/practice`) và trang phiên
(`/practice/:sessionId`, chế độ tập trung, không thanh điều hướng) hiển thị câu hỏi → phản hồi → kết quả.

**Tech Stack:** Spring Boot 4.2, Spring Data JPA (Hibernate 7, mảng `text[]` / `uuid[]`), Flyway, `@Lock(PESSIMISTIC_WRITE)`,
`@Scheduled`; React 19, TanStack Query 5, React Router 8, shadcn/ui, lucide-react, MSW v3, Vitest.

**Spec:** `docs/superpowers/specs/2026-12-19-recallo-design.md` (§7 `practice_sessions` / `practice_questions`, §8 "Phạm
vi chọn từ" + "Luồng phiên", §9 API luyện tập, §11 "Luyện tập — thiết lập / câu hỏi", "Kết quả phiên") ·
**Lộ trình:** `docs/superpowers/plans/2026-12-19-recallo-roadmap.md` (03 → 05, 04 → 05, 05 → 06)

## Global Constraints

- Nhánh `feat/plan-05-practice` từ `main` mới nhất. Commit tiếng Anh, Conventional Commits, scope `practice`,
  `vocabulary`, `db`, `frontend` (`.claude/rules/git.md`), kết thúc bằng dòng `Co-Authored-By` của phiên.
- **Mọi định danh bằng tiếng Anh**, kể cả tên method test (camelCase mô tả hành vi); tiếng Việt chỉ trong chuỗi hiển thị,
  `detail` lỗi, comment, `it('…')`, `@DisplayName` (`.claude/rules/naming.md`).
- `practice` chỉ dùng từ module khác: `identity.AuthUser`, `vocabulary.VocabularyApi` (+ record lồng), `shared.*`.
  `ModularityTests` phải xanh.
- Migration duy nhất: `backend/src/main/resources/db/migration/V4__practice.sql`. Không sửa V1–V3.
- Mọi truy vấn lọc theo `user_id` người đang đăng nhập; phiên / câu hỏi không tồn tại hoặc của người khác → 404.
- Thời gian lấy từ bean `Clock`; ID bằng `Ids.newId()`.
- Chiều hỏi: `vi-en` (hỏi `vi`, đáp `en`, chấm `Lang.EN`), `en-vi` (hỏi `en`, đáp `vi`, chấm `Lang.VI`), `mix` (mỗi câu
  ngẫu nhiên một trong hai, xác suất 1/2). Số câu: 5 / 10 / 20 / tất cả (`limit = null`, tối đa **500**).
- Phạm vi (§8): `today` — `created_at` ≥ 0h hôm nay theo múi giờ người dùng; `week` — ≥ 0h của 6 ngày trước; `all`;
  `hard` — `wrong_count ≥ 1` **và** `wrong_count ≥ correct_count`. Frontend gửi IANA timezone (`Intl` của trình duyệt).
- Chấm: `Grader.grade(typed, answers, lang)`; điểm `Grader.sessionScore(first grades của câu đã trả lời)`; hỏi lại
  `RetryQueue.askAgain(attempts == 1, lastGrade)`. Câu gõ tối đa **200** code point.
- Bộ đếm (§7): lần trả lời **đầu**: đúng → `correct_count + 1`, sai → `wrong_count + 1`, gần đúng → không đổi; cùng
  transaction với việc ghi `first_*`. "Tính là đúng" ở lần đầu: sai → `wrong − 1, correct + 1`; gần đúng → `correct + 1`.
- "Tính là đúng" thêm câu gõ (qua `Text.cleanAnswers`, `;` → `,`) vào đáp án của câu hỏi **và** của từ, chỉ khi chưa có
  (so theo `Text.normalize`) và bên đó còn < **20** đáp án; điểm / bộ đếm vẫn đổi kể cả khi không thêm được.
- Gửi câu trả lời và "Tính là đúng": giới hạn **120 lần / phút / người dùng** (`RateLimiter`, khóa `practice:<userId>`).
- API dưới `/api/v1`, mỗi endpoint có `@Operation(operationId = "...")` cố định. Đổi API thì cập nhật hợp đồng:
  `UPDATE_OPENAPI=1 backend/scripts/gradle-docker.sh test --tests '*OpenApiContractTest'` rồi
  `cd frontend && npm run api:gen`, commit `frontend/src/lib/api/openapi.json` và `schema.d.ts` trong cùng task.
- Frontend: chỉ token màu, thành phần shadcn trong `src/components/ui`, nhãn luôn hiện, vùng chạm ≥ 44px (`h-11`),
  ô nhập 16px, mobile-first, icon-only button có `aria-label` (`.claude/rules/frontend.md`). Kết quả chấm **không chỉ
  dựa vào màu**: icon (`Check` / `Waves` / `X` của lucide) + chữ "Đúng" / "Gần đúng" / "Sai", màu `success` / `warning`
  / `destructive`.
- Không đọc / in `.env`.

### Mã lỗi mới

| HTTP | `code` | `detail` |
|---|---|---|
| 404 | `SESSION_NOT_FOUND` | Không tìm thấy phiên luyện tập |
| 404 | `QUESTION_NOT_FOUND` | Không tìm thấy câu hỏi |
| 409 | `NO_ENTRIES` | Không có từ phù hợp với lựa chọn này |
| 409 | `SESSION_FINISHED` | Phiên luyện tập đã kết thúc |
| 409 | `NOT_CURRENT_QUESTION` | Đây không phải câu đang hỏi |
| 409 | `ALREADY_ANSWERED` | Câu này đã được trả lời |
| 409 | `NOT_ANSWERED` | Hãy trả lời câu hiện tại trước |
| 409 | `NOTHING_TO_ACCEPT` | Không có câu trả lời để tính là đúng |

Validation (`VALIDATION_FAILED`, theo field): `deckIds` "Chọn ít nhất một bộ từ" (rỗng) / "Tối đa 200 bộ từ";
`scope` "Phạm vi không hợp lệ"; `direction` "Chiều hỏi không hợp lệ"; `limit` "Số câu không hợp lệ";
`timeZone` "Múi giờ không hợp lệ"; `typed` "Câu trả lời tối đa 200 ký tự".

### Rulings đã chốt khi viết kế hoạch

1. **Ảnh chụp đáp án**: thêm cột `practice_questions.answers text[]` (spec chỉ có `prompt`) — chấm không phụ thuộc từ
   còn tồn tại; vì vậy `VocabularyApi.findEntry` của lộ trình được thay bằng `findByIds` (dùng cho "Luyện lại câu sai").
2. **Trạng thái "đang hiện phản hồi"**: thêm cột `practice_questions.awaiting_next boolean` (true sau khi trả lời,
   false sau `next`) để `GET` dựng lại đúng màn hình sau khi tải lại trang.
3. **Đếm từ phù hợp** cho màn hình thiết lập ("Có 64 từ phù hợp"): thêm `GET /practice-sessions/candidates` (spec §11
   cần nhưng §9 không liệt kê).
4. **Hết hàng đợi thì `next` tự kết thúc phiên**; `finish` gọi lại trên phiên đã xong trả trạng thái hiện tại (idempotent).
   Phiên dừng khi chưa trả lời câu nào vẫn được lưu (`answered_count = 0`, `score = 0`); kế hoạch 06 ẩn chúng khỏi lịch sử.
5. **`PracticeApi`, sự kiện `PracticeSessionFinished` và `GET /practice-sessions?page=` chuyển sang kế hoạch 06** (người
   dùng đầu tiên của chúng); kế hoạch này cập nhật lộ trình cho khớp.
6. Câu "Luyện lại câu sai" cũng được xáo trộn như phiên thường; giữ chiều hỏi của từng câu ở phiên nguồn.

## Review Focus

1. **Gửi hai lần** (Enter hai lần nhanh, hai tab): hai request trả lời cùng một câu đồng thời → đúng một lần được tính,
   lần kia `409 ALREADY_ANSWERED`; bộ đếm của từ chỉ tăng 1. Frontend không gửi lần hai khi request đầu đang chờ.
   Task 5 (khóa hàng phiên) và Task 7 (nút / Enter bị khóa khi đang chờ).
2. **Tải lại trang giữa chừng**: sau khi trả lời mà chưa bấm "Câu tiếp", `GET` trả đúng câu hiện tại **kèm phản hồi**;
   sau `next` phản hồi là `null`. Task 4 / Task 5 (API) và Task 7 (trang dựng lại từ trạng thái có `feedback`).
3. **Từ bị sửa / xóa trong lúc đang luyện**: câu vẫn chấm được theo ảnh chụp; "Tính là đúng" không lỗi; bộ đếm bỏ qua
   khi từ đã mất. Task 5.
4. **Ranh giới ngày theo múi giờ**: người dùng ở `Asia/Ho_Chi_Minh` lúc 06:00 sáng (23:00 UTC hôm trước) — từ tạo lúc
   00:30 giờ VN là "hôm nay", từ tạo 23:30 giờ VN hôm trước thì không. Task 1.
5. **ID của người khác**: phiên / câu hỏi của người khác → 404; `deckIds` chứa bộ của người khác thì bộ đó bị bỏ qua
   (không lộ tồn tại; chỉ toàn bộ của người khác → `409 NO_ENTRIES`). Task 3, Task 4, Task 5.

---

## File Structure

Backend (`backend/src/main/java/app/recallo/`):

| File | Trách nhiệm |
|---|---|
| `shared/Scope.java` | `enum Scope { TODAY, WEEK, ALL, HARD }` |
| `vocabulary/VocabularyApi.java` | Interface công khai + `record PracticeEntry` |
| `vocabulary/application/PracticeEntries.java` | `@Service` implements `VocabularyApi` |
| `vocabulary/persistence/EntryRepository.java` | Thêm truy vấn theo phạm vi / id |
| `resources/db/migration/V4__practice.sql` | Bảng `practice_sessions`, `practice_questions` |
| `practice/domain/Direction.java`, `SessionScope.java`, `SessionStatus.java` | Enum có mã chuỗi DB / JSON |
| `practice/domain/PracticeSession.java`, `PracticeQuestion.java` | Entity JPA |
| `practice/domain/QuestionPicker.java` | Xáo trộn, giới hạn, resolve `mix` (thuần) |
| `practice/persistence/PracticeSessionRepository.java`, `PracticeQuestionRepository.java` | Repository |
| `practice/application/PracticeService.java` | Tạo phiên, trạng thái, trả lời, tính là đúng, câu tiếp, kết thúc |
| `practice/application/StaleSessionCloser.java` | Job đóng phiên > 24 giờ |
| `practice/application/PracticeConfig.java` | `@EnableScheduling`, bean `RandomGenerator` |
| `practice/web/PracticeController.java`, `PracticeDtos.java` | REST + DTO |

Frontend (`frontend/src/`):

| File | Trách nhiệm |
|---|---|
| `features/practice/api.ts` | Kiểu + hook TanStack Query |
| `features/practice/setup.ts` | Đọc / ghi lựa chọn lần trước (`localStorage`) |
| `features/practice/PracticeSetupPage.tsx` | `/practice` |
| `features/practice/PracticeSessionPage.tsx` | `/practice/:sessionId` — chọn giữa câu hỏi và kết quả |
| `features/practice/QuestionView.tsx`, `FeedbackCard.tsx`, `DiffText.tsx`, `GradeBadge.tsx` | Màn hình câu hỏi |
| `features/practice/ResultView.tsx` | Kết quả phiên |
| `app/router.tsx` | Route phiên ngoài `AppShell` |

Lệnh chung: backend `backend/scripts/gradle-docker.sh test --tests '<pattern>'`; frontend `cd frontend && npx vitest run <file>`.

---

### Task 1: `Scope` và `VocabularyApi`

**Files:**
- Create: `backend/src/main/java/app/recallo/shared/Scope.java`, `backend/src/main/java/app/recallo/vocabulary/VocabularyApi.java`,
  `backend/src/main/java/app/recallo/vocabulary/application/PracticeEntries.java`
- Modify: `backend/src/main/java/app/recallo/vocabulary/persistence/EntryRepository.java`,
  `backend/src/main/java/app/recallo/vocabulary/domain/Entry.java`
- Test: `backend/src/test/java/app/recallo/vocabulary/application/PracticeEntriesTest.java` (`@SpringBootTest` +
  `@Import(TestcontainersConfig.class)`, dữ liệu tạo trực tiếp qua `DeckRepository` / `EntryRepository`, người dùng qua
  `IdentityTestSupport.verifiedUser`)

**Interfaces:**
- Consumes: `Grade`, `Lang` (`app.recallo.shared`), `Text.cleanAnswers`, `Text.normalize`.
- Produces (`app.recallo.vocabulary.VocabularyApi`):
  - `record PracticeEntry(UUID id, List<String> en, List<String> vi)`
  - `List<PracticeEntry> findForPractice(UUID userId, Set<UUID> deckIds, Scope scope, ZoneId zone, Instant now)` — chỉ
    từ của `userId` trong các bộ thuộc `userId`; thứ tự không cam kết.
  - `long countForPractice(UUID userId, Set<UUID> deckIds, Scope scope, ZoneId zone, Instant now)`
  - `List<PracticeEntry> findByIds(UUID userId, Collection<UUID> entryIds)` — bỏ qua id không có / của người khác.
  - `void recordFirstGrade(UUID userId, UUID entryId, Grade grade)` — từ không có → không làm gì.
  - `void acceptAnswer(UUID userId, UUID entryId, Lang lang, String typed, Optional<Grade> previousFirstGrade)` — thêm
    đáp án theo Global Constraints; `previousFirstGrade` = `WRONG` → wrong−1 (không xuống dưới 0), correct+1; `NEAR` →
    correct+1; rỗng → không đổi bộ đếm. Từ không có → không làm gì.
  - Các method chạy trong transaction của người gọi (`@Transactional` mặc định `REQUIRED`).
- `Entry` thêm: `void recordGrade(Grade grade, Instant now)`, `void acceptAnswer(Lang lang, String typed, Optional<Grade>
  previousFirstGrade, Instant now)`.

- [ ] **Step 1: Write the failing test**

```java
// Phạm vi — chuyển case "phạm vi luyện tập" của session.test.ts; zone = Asia/Ho_Chi_Minh, now = 2026-01-10T09:00 giờ VN
@Test void todayScopeStartsAtLocalMidnight()   // tạo lúc 2026-01-10T00:00 VN → có; 2026-01-09T23:00 VN → không
@Test void weekScopeCoversSixPreviousDays()    // 2026-01-04T00:00 VN → có; 2026-01-03T23:59 VN → không
@Test void hardScopeNeedsWrongAtLeastCorrect() // (correct,wrong) = (0,0) không, (1,1) có, (2,1) không, (0,1) có
@Test void todayScopeUsesUserTimeZoneNotUtc()  // now = 2026-01-09T23:00Z (06:00 VN ngày 10): tạo 2026-01-10T00:30 VN có,
                                               // tạo 2026-01-09T23:30 VN không (Review Focus 4)
@Test void countMatchesFindForPractice()       // countForPractice == findForPractice(...).size() cho cả 4 phạm vi
@Test void ignoresOtherUsersDecksAndEntries()  // deckIds gồm bộ của người B → chỉ trả từ của A; findByIds với id của B → rỗng
// Bộ đếm
@Test void firstGradeUpdatesCounters()         // CORRECT → correct 1; WRONG → wrong 1; NEAR → không đổi
@Test void acceptAfterWrongMovesCountToCorrect() // wrong 1 → acceptAnswer(EN,"red; fruit",Optional.of(WRONG)) → wrong 0, correct 1,
                                               // en == [..., "red, fruit"]
@Test void acceptAfterNearAddsCorrect()        // previous NEAR → correct +1, wrong giữ nguyên
@Test void acceptOnRetryKeepsCounters()        // previous empty → bộ đếm không đổi, đáp án vẫn được thêm
@Test void acceptDoesNotDuplicateOrExceedTwentyAnswers() // "Apple" khi đã có "apple" → không thêm; bên đã đủ 20 → không thêm
@Test void missingEntryIsIgnored()             // recordFirstGrade / acceptAnswer với id không tồn tại → không ném lỗi
```

- [ ] **Step 2: Run test to verify it fails**

Run: `backend/scripts/gradle-docker.sh test --tests 'app.recallo.vocabulary.application.PracticeEntriesTest'`
Expected: FAIL — biên dịch lỗi, `VocabularyApi` / `Scope` chưa tồn tại.

- [ ] **Step 3: Implement**

`Scope` trong `shared`; `VocabularyApi` ở **gói gốc** `app.recallo.vocabulary` (API công khai của module);
`PracticeEntries` trong `application` dùng `EntryRepository`. Mốc thời gian: `today` =
`now.atZone(zone).toLocalDate().atStartOfDay(zone).toInstant()`, `week` = mốc đó `.minusDays(6)`. Truy vấn
`EntryRepository` lọc `user_id`, `deck_id in :deckIds` **và** bộ thuộc người dùng (join `decks` theo `user_id`), cộng
điều kiện phạm vi; viết một method cho danh sách và một cho đếm (JPQL hoặc native, tham số `from` có thể `null` khi
không giới hạn ngày). `deckIds` rỗng → danh sách rỗng / 0.

- [ ] **Step 4: Run test to verify it passes**

Run: lệnh Step 2, rồi `backend/scripts/gradle-docker.sh test --tests 'app.recallo.ModularityTests'`
Expected: PASS cả hai.

- [ ] **Step 5: Commit**

```bash
git add backend/src
git commit -m "feat(vocabulary): expose vocabulary api for practice"
```

---

### Task 2: Migration V4, entity phiên / câu hỏi, chọn câu

**Files:**
- Create: `backend/src/main/resources/db/migration/V4__practice.sql`
- Create: `practice/domain/Direction.java`, `SessionScope.java`, `SessionStatus.java`, `PracticeSession.java`,
  `PracticeQuestion.java`, `QuestionPicker.java`; `practice/persistence/PracticeSessionRepository.java`,
  `PracticeQuestionRepository.java`
- Test: `backend/src/test/java/app/recallo/practice/domain/QuestionPickerTest.java` (thuần),
  `backend/src/test/java/app/recallo/practice/persistence/PracticeSchemaTest.java` (Testcontainers)

**Interfaces:**
- Consumes: `VocabularyApi.PracticeEntry`.
- Produces:
  - `enum Direction { VI_EN("vi-en"), EN_VI("en-vi"), MIX("mix") }` với `String code()`, `static Direction fromCode(String)`
    (không hợp lệ → `IllegalArgumentException`), `Lang answerLang()` (VI_EN → EN, EN_VI → VI).
  - `enum SessionScope { TODAY, WEEK, ALL, HARD, RETRY }` với `code()` (chữ thường), `fromCode`, `Scope toScope()`
    (RETRY → `IllegalStateException`).
  - `enum SessionStatus { IN_PROGRESS("in_progress"), FINISHED("finished") }`.
  - `record PickedQuestion(PracticeEntry entry, Direction direction)` (direction đã resolve, không bao giờ `MIX`).
  - `static <T> List<T> QuestionPicker.shuffle(List<T> items, RandomGenerator random)` — Fisher–Yates như bản cũ:
    `for i = n−1 … 1: j = (int) Math.floor(random.nextDouble() * (i + 1))`, đổi chỗ; không sửa danh sách gốc.
  - `static List<PickedQuestion> QuestionPicker.pick(List<PracticeEntry> entries, Direction direction, Integer limit,
    RandomGenerator random)` — xáo, cắt `min(limit ?? 500, 500)`, `MIX` → `random.nextDouble() < 0.5 ? VI_EN : EN_VI`
    cho từng câu; `static final int MAX_QUESTIONS = 500`.
  - `PracticeSession` (bảng `practice_sessions`): `static create(UUID userId, Direction direction, SessionScope scope,
    List<UUID> deckIds, UUID sourceSessionId, int questionCount, Instant now)`; getters; `void recordAnswered()`
    (`answered_count + 1`); `void finish(int score, Instant now)`; `boolean isFinished()`.
  - `PracticeQuestion` (bảng `practice_questions`): `static create(UUID sessionId, UUID entryId, int position,
    Direction direction, List<String> prompt, List<String> answers)` — `queue_order = position`; getters;
    `GradeResult answer(String typed)` (chấm `Grader.grade(typed, answers, direction.answerLang())`, `attempts + 1`,
    ghi `last_*`, ghi `first_*` nếu `attempts == 1`, `awaiting_next = true`); `boolean isFirstAttempt()`
    (`attempts == 1`); `Optional<Grade> accept(String cleanedTyped)` (đổi `last_grade` thành CORRECT, nếu là lần đầu
    đổi `first_grade` và trả grade lần đầu trước đó, thêm đáp án theo quy tắc 20 / không trùng); `void advance(int
    nextQueueOrder)` / `void complete()` (`queue_order = NULL`), cả hai đặt `awaiting_next = false`.
  - `PracticeSessionRepository`: `Optional<PracticeSession> findByIdAndUserId(UUID, UUID)`;
    `@Lock(PESSIMISTIC_WRITE) @Query(...) Optional<PracticeSession> lockOwned(UUID id, UUID userId)`;
    `List<PracticeSession> findByStatusAndStartedAtBefore(SessionStatus, Instant)`.
  - `PracticeQuestionRepository`: `List<PracticeQuestion> findBySessionIdOrderByPosition(UUID)`;
    `Optional<PracticeQuestion> findFirstBySessionIdAndQueueOrderNotNullOrderByQueueOrder(UUID)`;
    `Optional<PracticeQuestion> findByIdAndSessionId(UUID, UUID)`; `int maxQueueOrder(UUID sessionId)` (`@Query`,
    `coalesce(max(queue_order), -1)`); `long countBySessionIdAndQueueOrderIsNull(UUID)`.

Bảng (V4, theo §7 cộng hai cột của Rulings 1–2):

```sql
create table practice_sessions (
    id uuid primary key,
    user_id uuid not null references users (id) on delete cascade,
    direction text not null check (direction in ('vi-en','en-vi','mix')),
    scope text not null check (scope in ('today','week','all','hard','retry')),
    deck_ids uuid[] not null,
    source_session_id uuid null references practice_sessions (id) on delete set null,
    status text not null check (status in ('in_progress','finished')),
    question_count int not null,
    answered_count int not null default 0,
    score int null check (score between 0 and 100),
    started_at timestamptz not null,
    finished_at timestamptz null
);
create index practice_sessions_user_idx on practice_sessions (user_id, started_at desc);
create index practice_sessions_open_idx on practice_sessions (started_at) where status = 'in_progress';

create table practice_questions (
    id uuid primary key,
    session_id uuid not null references practice_sessions (id) on delete cascade,
    entry_id uuid null references entries (id) on delete set null,
    position int not null,
    direction text not null check (direction in ('vi-en','en-vi')),
    prompt text[] not null,
    answers text[] not null,
    first_typed text null,
    first_grade text null check (first_grade in ('correct','near','wrong')),
    attempts int not null default 0,
    last_typed text null,
    last_grade text null check (last_grade in ('correct','near','wrong')),
    queue_order int null,
    awaiting_next boolean not null default false,
    unique (session_id, position)
);
create index practice_questions_queue_idx on practice_questions (session_id, queue_order) where queue_order is not null;
```

Cột enum lưu chuỗi mã (`vi-en`, `in_progress`, `correct`…) — dùng `AttributeConverter` cho `Direction`, `SessionScope`,
`SessionStatus`, `Grade` (chữ thường).

- [ ] **Step 1: Write the failing tests**

`QuestionPickerTest` (chuyển hai case còn lại của `session.test.ts`):

```java
@Test void shuffleKeepsAllItemsWithoutMutatingInput() // stub nextDouble() == 0.0: shuffle([1,2,3,4]) == [2,3,4,1];
                                                      // shuffle với new Random(7) chứa đủ 1..4; danh sách gốc vẫn [1,2,3,4]
@Test void limitsQuestionCount()                // 12 entry: pick(..., VI_EN, 10, r).size()==10; pick(..., EN_VI, null, r).size()==12
@Test void capsAllAtFiveHundred()               // 600 entry, limit null → 500
@Test void mixResolvesEachQuestion()            // stub nextDouble xen kẽ 0.0 / 0.9 (sau các lần gọi của shuffle): không câu nào MIX;
                                                // với 1 entry và stub 0.2 → VI_EN, stub 0.7 → EN_VI
@Test void fixedDirectionIsKept()               // EN_VI → mọi câu EN_VI
```

`PracticeSchemaTest`:

```java
@Test void savesSessionAndQuestionsWithArrays()   // lưu phiên + 2 câu (prompt/answers nhiều phần tử) rồi đọc lại bằng repository: bằng nhau
@Test void currentQuestionIsLowestQueueOrder()    // queue 0,1 → câu 0; complete() câu 0 → câu 1; maxQueueOrder == 1
@Test void deletingEntryKeepsQuestionSnapshot()   // xóa entry → question.entryId == null, prompt / answers còn nguyên
@Test void rejectsUnknownDirectionCode()          // insert native direction 'xx' → DataIntegrityViolationException
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `backend/scripts/gradle-docker.sh test --tests 'app.recallo.practice.domain.QuestionPickerTest' --tests 'app.recallo.practice.persistence.PracticeSchemaTest'`
Expected: FAIL — biên dịch lỗi.

- [ ] **Step 3: Implement migration, enum, entity, repository, `QuestionPicker`**

- [ ] **Step 4: Run tests to verify they pass**

Run: lệnh Step 2, rồi `backend/scripts/gradle-docker.sh test --tests 'app.recallo.ModularityTests'`. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend/src
git commit -m "feat(practice): add practice session schema and question picker"
```

---

### Task 3: Tạo phiên, trạng thái phiên, đếm từ phù hợp (API)

**Files:**
- Create: `practice/application/PracticeService.java`, `practice/application/PracticeConfig.java`,
  `practice/web/PracticeController.java`, `practice/web/PracticeDtos.java`
- Modify: `frontend/src/lib/api/openapi.json`, `frontend/src/lib/api/schema.d.ts` (sinh lại)
- Test: `backend/src/test/java/app/recallo/practice/web/PracticeSessionApiTest.java` (MockMvc + `as(user)`, như
  `DeckApiTest`)

**Interfaces:**
- Consumes: `VocabularyApi` (Task 1); entity / repository / `QuestionPicker` (Task 2).
- Produces — DTO (`PracticeDtos`, JSON camelCase; mã chuỗi như DB):
  - `CreateSessionRequest(List<UUID> deckIds, String scope, String direction, Integer limit, String timeZone,
    UUID sourceSessionId)` — có `sourceSessionId` thì bỏ qua các field khác.
  - `CandidateCount(long count)`.
  - `QuestionView(UUID id, int position, String direction, List<String> prompt)`.
  - `DiffPartView(String text, boolean changed)`, `DiffView(List<DiffPartView> typed, List<DiffPartView> answer)`.
  - `FeedbackView(UUID questionId, String typed, String grade, DiffView diff /* null khi không gần đúng */,
    List<String> answers, boolean firstAttempt)`.
  - `ResultView(UUID questionId, int position, String direction, List<String> prompt, List<String> answers,
    String firstTyped, String firstGrade)`.
  - `SessionState(UUID id, String status, String direction, String scope, int questionCount, int answeredCount,
    int doneCount, Integer score, QuestionView current, FeedbackView feedback, List<ResultView> results)` —
    `current` = câu có `queue_order` nhỏ nhất (null khi xong); `feedback` có khi `current.awaitingNext`; `doneCount` =
    số câu `queue_order IS NULL`; `results` rỗng khi đang làm, đủ mọi câu theo `position` khi `finished`.
- `PracticeService`: `SessionState create(UUID userId, CreateSessionRequest)`, `SessionState get(UUID userId, UUID
  sessionId)`, `long countCandidates(UUID userId, List<UUID> deckIds, String scope, String timeZone)`.
- `PracticeConfig`: `@Configuration @EnableScheduling`, `@Bean RandomGenerator practiceRandom()` (`new SecureRandom()`).
- Endpoint:
  - `POST /api/v1/practice-sessions` → 201 `SessionState` — `operationId = "createPracticeSession"`
  - `GET /api/v1/practice-sessions/{id}` → `SessionState` — `"getPracticeSession"`
  - `GET /api/v1/practice-sessions/candidates?deckIds=&deckIds=&scope=&timeZone=` → `CandidateCount` —
    `"countPracticeCandidates"`

Tạo phiên thường: validate (mã lỗi ở Global Constraints; `limit` ∈ {5, 10, 20} hoặc null; `ZoneId.of` lỗi → `timeZone`),
`findForPractice` → rỗng thì `409 NO_ENTRIES` → `QuestionPicker.pick` → lưu phiên + câu (`prompt` = bên hỏi, `answers` =
bên đáp của entry). Luyện lại: phiên nguồn của chính người dùng (không có → 404 `SESSION_NOT_FOUND`), lấy câu có
`first_grade` ∈ {wrong, near} và `entry_id` khác null, `findByIds` lấy dữ liệu mới, giữ chiều hỏi từng câu, xáo trộn;
không còn câu → `409 NO_ENTRIES`; phiên mới `scope = retry`, `direction` = của phiên nguồn, `deck_ids = {}`.

- [ ] **Step 1: Write the failing test**

```java
@Test void createsSessionWithoutRevealingAnswers()  // 3 từ, limit 10, vi-en → 201; questionCount 3; current.prompt là vi;
                                                    // body JSON không chứa chuỗi đáp án tiếng Anh nào; feedback null; results []
@Test void limitsQuestionsAndResolvesMix()          // 12 từ, limit 5, mix → questionCount 5; mọi câu direction ∈ {vi-en, en-vi}
@Test void rejectsInvalidSetup()                    // deckIds [] → 400 field deckIds; scope "year" → scope; direction "x" → direction;
                                                    // limit 7 → limit; timeZone "Mars/Olympus" → timeZone
@Test void noMatchingEntriesIsConflict()            // scope hard khi không từ nào hay sai → 409 NO_ENTRIES
@Test void otherUsersDeckIsIgnored()                // A gửi deckIds = [bộ của B] → 409 NO_ENTRIES (Review Focus 5)
@Test void getRestoresCurrentQuestion()             // GET sau khi tạo == body của POST
@Test void otherUsersSessionIsNotFound()            // B GET phiên của A → 404 SESSION_NOT_FOUND
@Test void countsCandidates()                       // 3 từ trong bộ → {count: 3}; scope hard → 0; timeZone sai → 400
@Test void retryUsesWrongAndNearQuestions()         // phiên nguồn có first_grade [correct, near, wrong] (ghi qua repository) →
                                                    // phiên mới scope "retry", questionCount 2, giữ direction từng câu
@Test void retrySkipsDeletedEntriesAndRejectsEmpty() // xóa entry của câu sai còn lại → chỉ còn câu kia; nguồn toàn correct → 409 NO_ENTRIES
```

- [ ] **Step 2: Run test to verify it fails**

Run: `backend/scripts/gradle-docker.sh test --tests 'app.recallo.practice.web.PracticeSessionApiTest'`
Expected: FAIL — 404 / biên dịch lỗi (controller chưa có).

- [ ] **Step 3: Implement `PracticeService.create / get / countCandidates`, `PracticeConfig`, controller, DTO**

- [ ] **Step 4: Run test, cập nhật hợp đồng OpenAPI**

Run: lệnh Step 2 → PASS; rồi `UPDATE_OPENAPI=1 backend/scripts/gradle-docker.sh test --tests '*OpenApiContractTest'`,
`cd frontend && npm run api:gen && npm run typecheck`.
Expected: PASS; `openapi.json` / `schema.d.ts` có ba operationId mới.

- [ ] **Step 5: Commit**

```bash
git add backend/src frontend/src/lib/api
git commit -m "feat(practice): create practice sessions and restore their state"
```

---

### Task 4: Trả lời, "Tính là đúng", câu tiếp, kết thúc (API)

**Files:**
- Modify: `practice/application/PracticeService.java`, `practice/web/PracticeController.java`, `practice/web/PracticeDtos.java`
- Modify: `frontend/src/lib/api/openapi.json`, `frontend/src/lib/api/schema.d.ts` (sinh lại)
- Test: `backend/src/test/java/app/recallo/practice/web/PracticeAnswerApiTest.java`

**Interfaces:**
- Consumes: Task 2 (`PracticeQuestion.answer / accept / advance / complete`, `lockOwned`), Task 3 (`SessionState`,
  `PracticeService.get`), `VocabularyApi.recordFirstGrade / acceptAnswer`, `RetryQueue.askAgain`, `Grader.sessionScore`,
  `RateLimiter.check`.
- Produces: `AnswerRequest(String typed)`; `PracticeService.answer(UUID userId, UUID sessionId, UUID questionId,
  String typed)`, `accept(...)` (không có `typed`), `next(UUID userId, UUID sessionId)`, `finish(UUID userId, UUID
  sessionId)` — đều trả `SessionState`. Endpoint:
  - `POST /api/v1/practice-sessions/{id}/questions/{qid}/answers` `{typed}` → `SessionState` — `"answerPracticeQuestion"`
  - `POST /api/v1/practice-sessions/{id}/questions/{qid}/accept` → `SessionState` — `"acceptPracticeAnswer"`
  - `POST /api/v1/practice-sessions/{id}/next` → `SessionState` — `"nextPracticeQuestion"`
  - `POST /api/v1/practice-sessions/{id}/finish` → `SessionState` — `"finishPracticeSession"`

Mỗi thao tác ghi: `lockOwned` (404 `SESSION_NOT_FOUND`) → phiên `finished` → 409 `SESSION_FINISHED` (trừ `finish`:
trả trạng thái) → kiểm tra theo bảng:

| Thao tác | Điều kiện | Lỗi |
|---|---|---|
| answer | câu thuộc phiên | 404 `QUESTION_NOT_FOUND` |
| answer | câu là `current` | 409 `NOT_CURRENT_QUESTION` |
| answer | câu chưa ở trạng thái `awaiting_next` | 409 `ALREADY_ANSWERED` |
| answer | `typed` ≤ 200 code point (`null` coi như `""`) | 400 `typed` |
| accept | câu là `current`, `awaiting_next`, `last_grade ≠ CORRECT` | 404 / 409 `NOTHING_TO_ACCEPT` |
| next | `current.awaiting_next` | 409 `NOT_ANSWERED` |

Answer: rate limit → `question.answer(typed)`; lần đầu → `session.recordAnswered()` và `recordFirstGrade` (khi `entry_id`
khác null). Accept: rate limit → `previous = question.accept(Text.cleanAnswers(List.of(lastTyped)).getFirst())` (danh sách rỗng →
không thêm đáp án, vẫn đổi điểm) rồi `acceptAnswer(userId, entryId, direction.answerLang(), lastTyped, previous)` khi
`entry_id` khác null. Next: `RetryQueue.askAgain(question.isFirstAttempt(),
lastGrade)` → `advance(maxQueueOrder + 1)` hoặc `complete()`; hết câu → kết thúc. Kết thúc: `score =
Grader.sessionScore(first_grade các câu đã trả lời)`, `finished_at = now`.

- [ ] **Step 1: Write the failing test**

Từ: `apple` = en `["apple"]`, vi `["quả táo"]`; `cat` = `["cat"]` / `["con mèo"]`; phiên `vi-en`. Helper chọn đáp án
theo `current.prompt` (thứ tự bị xáo trộn).

```java
@Test void fullFlowMatchesLegacyRetryRules()   // chuyển case 1 của session.test.ts: sai câu A → next → hỏi B đúng → next →
    // hỏi lại A "vẫn sai" → next → A "aple" (gần đúng ở lượt hỏi lại) → next → vẫn A → "apple" → next → status finished,
    // score 50, answeredCount 2; entry A wrong_count 1, entry B correct_count 1
@Test void nearOnFirstAttemptIsNotRetried()    // 1 từ, "aple" → feedback grade "near", diff khác null, answers ["apple"]
                                               // → next → finished, score 50; bộ đếm không đổi
@Test void feedbackSurvivesReload()            // answer → GET: feedback.grade == "wrong", firstAttempt true, current giữ nguyên
                                               // → next → GET: feedback null (Review Focus 2)
@Test void acceptCountsAsCorrectAndAddsAnswer() // "red; fruit" → wrong → accept → feedback grade "correct", diff null; entry en ==
    // ["apple","red, fruit"], wrong 0, correct 1 → next → finished, score 100
@Test void acceptOnRetryKeepsFirstGrade()      // "x" → next → "fruit" → accept → next → finished, score 0; entry wrong 1, correct 0
@Test void answeringTwiceIsRejected()          // answer hai lần liên tiếp → 409 ALREADY_ANSWERED; attempts 1
@Test void concurrentAnswersCountOnce()        // 2 luồng gọi PracticeService.answer cùng câu (CountDownLatch) → đúng một thành công,
                                               // một ném ApiException ALREADY_ANSWERED; entry wrong_count == 1 (Review Focus 1)
@Test void rejectsOutOfTurnActions()           // next trước khi trả lời → 409 NOT_ANSWERED; answer câu không phải current →
    // 409 NOT_CURRENT_QUESTION; accept khi đúng → 409 NOTHING_TO_ACCEPT; qid lạ → 404 QUESTION_NOT_FOUND
@Test void rejectsTooLongAnswer()              // 201 ký tự → 400 field typed; 200 ký tự → 200
@Test void finishScoresAnsweredQuestionsOnly() // 2 câu, trả lời đúng 1 → finish → score 100, answeredCount 1, results 2 phần tử
    // (câu chưa trả lời firstGrade null); finish lần nữa → cùng trạng thái; answer sau đó → 409 SESSION_FINISHED
@Test void otherUserCannotTouchSession()       // B answer / accept / next / finish phiên của A → 404 SESSION_NOT_FOUND
@Test void answersAreRateLimited()             // 1 từ, luôn trả lời sai rồi next (câu được hỏi lại mãi): lần answer thứ 121 trong
                                               // một phút → 429 RATE_LIMITED
```

- [ ] **Step 2: Run test to verify it fails**

Run: `backend/scripts/gradle-docker.sh test --tests 'app.recallo.practice.web.PracticeAnswerApiTest'`
Expected: FAIL.

- [ ] **Step 3: Implement `answer`, `accept`, `next`, `finish` và endpoint**

- [ ] **Step 4: Run test, cập nhật hợp đồng OpenAPI**

Run: lệnh Step 2 → PASS; `UPDATE_OPENAPI=1 backend/scripts/gradle-docker.sh test --tests '*OpenApiContractTest'`;
`cd frontend && npm run api:gen && npm run typecheck`. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend/src frontend/src/lib/api
git commit -m "feat(practice): grade answers, accept, advance and finish sessions"
```

---

### Task 5: Từ bị sửa / xóa giữa phiên, đóng phiên cũ, tài liệu backend

**Files:**
- Create: `practice/application/StaleSessionCloser.java`
- Modify: `CLAUDE.md`, `docs/superpowers/plans/2026-12-19-recallo-roadmap.md`
- Test: `backend/src/test/java/app/recallo/practice/application/StaleSessionCloserTest.java`,
  thêm vào `PracticeAnswerApiTest.java`

**Interfaces:**
- Consumes: `PracticeService` (Task 4), `PracticeSessionRepository.findByStatusAndStartedAtBefore`.
- Produces: `StaleSessionCloser.closeStale(): int` (số phiên đã đóng), `@Scheduled(fixedDelayString = "PT1H")`;
  `static final Duration MAX_OPEN = Duration.ofHours(24)`. Đóng = cùng logic `finish` (tách
  `PracticeService.finishLocked(PracticeSession)` dùng chung).

- [ ] **Step 1: Write the failing tests**

```java
// PracticeAnswerApiTest (Review Focus 3)
@Test void deletedEntryIsStillGradedFromSnapshot() // tạo phiên → xóa entry qua API DELETE /entries/{id} → answer "apple" → correct
                                                   // → accept/next không lỗi; không có entry nào bị đổi bộ đếm
@Test void editedEntryDoesNotChangeQuestion()      // tạo phiên → PATCH entry en ["pear"] → answer "apple" → correct
// StaleSessionCloserTest (Clock cố định qua @TestConfiguration hoặc gọi trực tiếp với now)
@Test void closesSessionsOlderThanOneDay()        // phiên bắt đầu 25 giờ trước, 1 câu trả lời đúng → closeStale() == 1, status finished, score 100
@Test void keepsRecentAndFinishedSessions()       // phiên 23 giờ trước và phiên đã finished → closeStale() == 0, không đổi
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `backend/scripts/gradle-docker.sh test --tests 'app.recallo.practice.*'`
Expected: FAIL ở `StaleSessionCloserTest` (chưa có class); hai test snapshot có thể đã PASS nhờ Task 2–4 — ghi rõ
trong báo cáo nếu vậy (chúng vẫn là test hồi quy bắt buộc).

- [ ] **Step 3: Implement `StaleSessionCloser`**

- [ ] **Step 4: Cập nhật tài liệu**

- `CLAUDE.md`: mở rộng mục "## Module practice" — phiên / câu hỏi (ảnh chụp `prompt` + `answers`, `awaiting_next`,
  hàng đợi `queue_order`), khóa hàng phiên khi ghi, `VocabularyApi` là cửa duy nhất sang `vocabulary`, mã lỗi luyện
  tập (bảng ở Global Constraints), giới hạn 120 lần / phút, job đóng phiên 24 giờ.
- Lộ trình: mục "03 → 05" sửa `findEntry` thành `findByIds` + `countForPractice`; mục "05 → 06" ghi rõ `PracticeApi`,
  `PracticeSessionFinished`, `GET /practice-sessions?page=` sẽ làm ở kế hoạch 06, lịch sử ẩn phiên `answered_count = 0`.

- [ ] **Step 5: Run backend suite**

Run: `backend/scripts/gradle-docker.sh test`
Expected: BUILD SUCCESSFUL (gồm `ModularityTests`, `OpenApiContractTest`).

- [ ] **Step 6: Commit**

```bash
git add backend/src CLAUDE.md docs/superpowers/plans/2026-12-19-recallo-roadmap.md
git commit -m "feat(practice): close stale sessions and grade from snapshots"
```

---

### Task 6: Frontend — hook API và trang thiết lập

**Files:**
- Create: `frontend/src/features/practice/api.ts`, `frontend/src/features/practice/setup.ts`,
  `frontend/src/features/practice/PracticeSetupPage.tsx`
- Delete: `frontend/src/features/practice/PracticePage.tsx`
- Modify: `frontend/src/app/router.tsx` (route `practice` → `PracticeSetupPage`)
- Test: `frontend/src/features/practice/setup.test.ts`, `frontend/src/features/practice/PracticeSetupPage.test.tsx`
  (MSW + `Providers` + `createMemoryRouter`, như `DecksPage.test.tsx`)

**Interfaces:**
- Consumes: `api` (`@/lib/api/client`), `unwrap` / `ApiError` (`@/lib/api/errors`), `useDecks` (`@/features/decks/api`),
  kiểu sinh từ `schema.d.ts` (Task 3–4).
- Produces (`api.ts`):
  - `type SessionState = components['schemas']['SessionState']` (và `FeedbackView`, `ResultView`, `QuestionView`,
    `DiffView`) — dùng kiểu sinh, không viết tay.
  - `type PracticeScope = 'all' | 'today' | 'week' | 'hard'`, `type PracticeDirection = 'vi-en' | 'en-vi' | 'mix'`,
    `type PracticeLimit = 5 | 10 | 20 | null`.
  - `sessionKey = (id: string) => ['practice-sessions', id] as const`.
  - `useCandidateCount(params: { deckIds: string[]; scope: PracticeScope }): UseQueryResult<number>` — tắt khi
    `deckIds` rỗng; gửi `timeZone = Intl.DateTimeFormat().resolvedOptions().timeZone`.
  - `useCreateSession()` — `mutateAsync(body: { deckIds, scope, direction, limit } | { sourceSessionId })` →
    `SessionState`, ghi cache `sessionKey(id)`.
  - `useSession(id)` — không thử lại khi 404; `useAnswer(id)` (`{questionId, typed}`), `useAccept(id)` (`questionId`),
    `useNext(id)`, `useFinish(id)` — mỗi mutation đặt kết quả vào cache `sessionKey(id)` bằng `setQueryData`.
- Produces (`setup.ts`): `interface PracticeSetup { deckIds: string[]; scope: PracticeScope; direction:
  PracticeDirection; limit: PracticeLimit }`; `DEFAULT_SETUP = { deckIds: [], scope: 'all', direction: 'vi-en', limit: 10 }`;
  `loadSetup(): PracticeSetup` / `saveSetup(setup: PracticeSetup): void` — khóa `localStorage` `recallo.practice.setup`,
  bọc `try/catch`, dữ liệu hỏng → `DEFAULT_SETUP`.

Trang `/practice` theo §11 "Luyện tập — thiết lập": tiêu đề "Luyện tập"; nhóm "Bộ từ" (checkbox gốc dạng chip, nhãn
`<tên> · <n> từ`), "Phạm vi" (radio: Tất cả / Hôm nay / 7 ngày / Hay sai), "Chiều hỏi" (Việt → Anh / Anh → Việt / Trộn),
"Số câu" (5 / 10 / 20 / Tất cả) — mỗi nhóm là `fieldset` + `legend`. `?deck=<id>` → chỉ chọn bộ đó (bỏ `deckIds` đã
nhớ); không có `?deck` → lựa chọn đã nhớ, bỏ id không còn trong danh sách bộ, nếu rỗng thì chọn mọi bộ. Dòng đếm:
"Có N từ phù hợp" (`aria-live="polite"`). Nút "Bắt đầu" (`h-11`, rộng hết) bị khóa kèm lý do bên dưới: "Chọn ít nhất
một bộ từ" / "Không có từ phù hợp với lựa chọn này"; đang tạo → "Đang tạo…". Bấm → `saveSetup` → tạo phiên →
`navigate('/practice/<id>')`. Chưa có bộ từ nào → trạng thái trống với liên kết "Tạo bộ từ" tới `/decks`.

- [ ] **Step 1: Write the failing tests**

```ts
// setup.test.ts
it('trả mặc định khi chưa lưu hoặc dữ liệu hỏng')       // localStorage trống / '{' → DEFAULT_SETUP
it('lưu và đọc lại lựa chọn')                          // saveSetup(x) → loadSetup() toEqual x
// PracticeSetupPage.test.tsx — decks d1 "Động vật" (12 từ), d2 "Đồ ăn" (3 từ); candidates trả {count: 64}
it('chọn sẵn bộ từ theo ?deck và hiện số từ phù hợp')  // /practice?deck=d2 → checkbox "Đồ ăn · 3 từ" checked, "Động vật" không;
                                                       // "Có 64 từ phù hợp"; request candidates có deckIds=d2, scope=all, timeZone
it('khóa nút khi không chọn bộ nào')                   // bỏ chọn hết → "Bắt đầu" disabled + "Chọn ít nhất một bộ từ"
it('khóa nút khi không có từ phù hợp')                 // candidates {count: 0} → disabled + "Không có từ phù hợp với lựa chọn này"
it('tạo phiên, nhớ lựa chọn và chuyển trang')          // chọn "Hay sai", "Trộn", "20" → Bắt đầu → POST body
    // {deckIds:['d2'], scope:'hard', direction:'mix', limit:20}; loadSetup() khớp; điều hướng tới /practice/s1
it('dùng lựa chọn đã nhớ khi không có ?deck')          // saveSetup({deckIds:['d1'], scope:'week', direction:'en-vi', limit:5})
                                                       // → các control tương ứng được chọn
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd frontend && npx vitest run src/features/practice`
Expected: FAIL — module chưa tồn tại.

- [ ] **Step 3: Implement `api.ts`, `setup.ts`, `PracticeSetupPage`, sửa router**

- [ ] **Step 4: Run tests to verify they pass**

Run: `cd frontend && npx vitest run src/features/practice && npm run typecheck && npm run lint`
Expected: PASS, không lỗi kiểu / lint.

- [ ] **Step 5: Commit**

```bash
git add frontend/src
git commit -m "feat(frontend): add practice setup page"
```

---

### Task 7: Frontend — màn hình câu hỏi và phản hồi

**Files:**
- Create: `frontend/src/features/practice/PracticeSessionPage.tsx`, `QuestionView.tsx`, `FeedbackCard.tsx`,
  `DiffText.tsx`, `GradeBadge.tsx`
- Modify: `frontend/src/app/router.tsx` — thêm route `/practice/:sessionId` **ngoài** `AppShell` (chế độ tập trung) nhưng
  trong `<RequireAuth>`: `{ path: '/practice/:sessionId', element: <RequireAuth><PracticeSessionPage /></RequireAuth> }`
- Test: `frontend/src/features/practice/PracticeSessionPage.test.tsx`

**Interfaces:**
- Consumes: `useSession`, `useAnswer`, `useAccept`, `useNext`, `useFinish`, kiểu `SessionState` (Task 6).
- Produces: `PracticeSessionPage` — `status === 'finished'` → render `ResultView` (Task 8; ở task này dùng placeholder
  `<p>Đã kết thúc</p>` để Task 8 thay); `GradeBadge({ grade })` (icon + chữ, dùng lại ở Task 8); `DiffText({ parts })`
  (phần `changed` bọc `<mark>` với nền `warning` nhạt, đọc được bằng trình đọc màn hình).

Bố cục theo §11 "Luyện tập — câu hỏi": thanh trên có nút "Dừng" (icon `X` + chữ, `h-11`) và tiến độ
`<progress>` + chữ "`doneCount` / `questionCount`"; nhãn chiều hỏi "Việt → Anh" / "Anh → Việt"; prompt nối bằng "; ";
form có ô nhập (nhãn ẩn trực quan "Câu trả lời", `autoFocus`, `autoCapitalize="off"`, `autoCorrect="off"`,
`spellCheck={false}`, `autoComplete="off"`, `text-base`) và nút "Kiểm tra". Enter trong ô = gửi. Sau khi có `feedback`:
ô nhập bị khóa, `FeedbackCard` (`aria-live="polite"`) gồm `GradeBadge`, "Bạn gõ: …", "Đáp án: …" (gần đúng: `DiffText`
của `diff.answer`; ngược lại: đáp án đầu tiên), "Đáp án khác: …" nếu còn; nút "Tính là đúng" (chỉ khi grade ≠ correct)
và "Câu tiếp" (focus tự động; Enter = câu tiếp). Mọi nút bị khóa khi một mutation đang chờ (Review Focus 1). "Dừng" mở
`AlertDialog` "Dừng phiên luyện tập?" / "Điểm được tính trên các câu bạn đã trả lời." / "Tiếp tục luyện" / "Dừng" →
`useFinish`. Lỗi 404 khi tải → "Không tìm thấy phiên luyện tập" + liên kết "Về trang luyện tập" (`/practice`).
Lỗi mutation → toast (`sonner`) với `error.message`.

- [ ] **Step 1: Write the failing tests**

MSW giữ một biến `state: SessionState` thay đổi theo handler (answer trả `state` có feedback, next trả câu sau…).

```ts
it('hiện câu hỏi, tiến độ và không có thanh điều hướng') // prompt "quả táo; trái táo", "Việt → Anh", "0 / 2";
                                                       // không có role navigation
it('gửi câu trả lời bằng Enter và hiện phản hồi gần đúng') // gõ "aple{Enter}" → POST body {typed:'aple'}; "Gần đúng";
    // "Bạn gõ: aple"; phần mark chứa "p"; nút "Tính là đúng" và "Câu tiếp" hiện; ô nhập disabled
it('Enter lần nữa sang câu tiếp')                      // sau phản hồi, {Enter} → POST next được gọi một lần; prompt câu 2 hiện
it('không gửi lần hai khi request đang chờ')           // handler answer chờ promise; gõ "x{Enter}{Enter}" → answer được gọi đúng 1 lần
it('dựng lại phản hồi sau khi tải lại trang')          // GET trả state có feedback (grade "wrong") → hiện "Sai" + "Câu tiếp" ngay
it('"Tính là đúng" đổi phản hồi thành đúng')           // bấm → POST accept → "Đúng", nút "Tính là đúng" biến mất
it('dừng phiên sau khi xác nhận')                      // "Dừng" → dialog → "Dừng" → POST finish được gọi
it('báo không tìm thấy phiên')                         // GET 404 SESSION_NOT_FOUND → "Không tìm thấy phiên luyện tập" + link /practice
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd frontend && npx vitest run src/features/practice/PracticeSessionPage.test.tsx`
Expected: FAIL.

- [ ] **Step 3: Implement trang phiên, thành phần con, route**

- [ ] **Step 4: Run tests to verify they pass**

Run: `cd frontend && npx vitest run src/features/practice && npm run typecheck && npm run lint`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add frontend/src
git commit -m "feat(frontend): add practice question and feedback screen"
```

---

### Task 8: Frontend — kết quả phiên, luyện lại câu sai, kiểm tra toàn bộ

**Files:**
- Create: `frontend/src/features/practice/ResultView.tsx`
- Modify: `frontend/src/features/practice/PracticeSessionPage.tsx` (thay placeholder)
- Test: `frontend/src/features/practice/ResultView.test.tsx`

**Interfaces:**
- Consumes: `SessionState.results`, `score`; `useCreateSession` (Task 6); `GradeBadge` (Task 7).
- Produces: `ResultView({ session }: { session: SessionState })`.

Theo §11 "Kết quả phiên": điểm lớn "`score` điểm"; dòng đếm "✓ 7 đúng · ≈ 2 gần đúng · ✕ 1 sai" (icon lucide + chữ,
tính trên `firstGrade`; câu chưa trả lời không tính); "Câu cần xem lại" — các câu `firstGrade` ∈ {near, wrong}:
"`prompt` → `answers[0]`" và "(bạn gõ: `firstTyped`)", kèm `GradeBadge`; không có câu nào → "Bạn không sai câu nào". Nút: "Luyện lại câu sai" (chỉ khi có câu cần xem lại;
`useCreateSession({ sourceSessionId })` → điều hướng tới phiên mới), "Phiên mới" (`/practice`), "Về tổng quan" (`/`).
Phiên không trả lời câu nào → "Bạn chưa trả lời câu nào" và chỉ hai nút sau.

- [ ] **Step 1: Write the failing tests**

```ts
it('hiện điểm và số câu theo kết quả lần đầu')        // results firstGrade [correct, near, wrong, null], score 50 → "50 điểm",
                                                     // "1 đúng", "1 gần đúng", "1 sai"
it('liệt kê câu cần xem lại kèm câu đã gõ')           // "quả táo → apple", "(bạn gõ: aple)"; câu correct không có trong danh sách
it('luyện lại câu sai tạo phiên mới từ phiên nguồn')   // bấm → POST body {sourceSessionId:'s1'} → điều hướng /practice/s2
it('ẩn "Luyện lại câu sai" khi không sai câu nào')     // toàn correct → không có nút đó, có "Bạn không sai câu nào"
it('phiên chưa trả lời câu nào')                     // results toàn firstGrade null → "Bạn chưa trả lời câu nào"
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd frontend && npx vitest run src/features/practice/ResultView.test.tsx`
Expected: FAIL.

- [ ] **Step 3: Implement `ResultView`, nối vào `PracticeSessionPage`**

- [ ] **Step 4: Kiểm tra toàn bộ**

Run: `cd frontend && npm test && npm run typecheck && npm run lint && npm run build`, rồi `backend/scripts/gradle-docker.sh test`
Expected: tất cả xanh.

- [ ] **Step 5: Kiểm tra trên trình duyệt (docker compose)**

`docker compose up -d --wait`, đăng nhập tài khoản đã xác minh, tạo bộ có 3 từ, chạy: thiết lập → phiên 3 câu → một câu
sai (hỏi lại ở cuối), một câu gần đúng, "Tính là đúng" một câu → tải lại trang khi đang hiện phản hồi (vẫn còn phản hồi)
→ hết câu → kết quả → "Luyện lại câu sai". Kiểm ở 375px và 1440px: không cuộn ngang, không thanh điều hướng trong phiên.
Ghi kết quả từng bước vào báo cáo.

- [ ] **Step 6: Commit**

```bash
git add frontend/src
git commit -m "feat(frontend): add practice result screen and retry"
```
