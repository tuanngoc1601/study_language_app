# Recallo 03 — Bộ từ & từ (vocabulary): Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Người dùng quản lý bộ từ (tạo, đổi tên, xóa) và từ trong bộ (thêm, sửa, chuyển bộ, xóa có hoàn tác,
tìm kiếm không phân biệt dấu, sắp xếp, dán hàng loạt, cảnh báo trùng); mỗi tài khoản mới có sẵn bộ "Từ của tôi".

**Architecture:** Module Spring Modulith `app.recallo.vocabulary` (web → application → domain ← persistence),
hàm chuẩn hóa chữ dùng chung ở `app.recallo.shared.text.Text` (cùng hành vi với bản TypeScript ở frontend).
Tìm kiếm dùng cột `search_text` đã gập dấu + chỉ mục `pg_trgm`; phát hiện trùng dùng cột `en_keys text[]` + GIN.
Frontend: tính năng `decks` (danh sách bộ từ, trang bộ từ, form từ, trang dán nhiều từ) gọi API qua client OpenAPI.

**Tech Stack:** Spring Boot 4.2, Spring Data JPA (Hibernate 7, `text[]` qua `@JdbcTypeCode(SqlTypes.ARRAY)`),
Flyway, Spring Modulith `@ApplicationModuleListener`; React 19, TanStack Query (`useInfiniteQuery`),
react-hook-form + zod, shadcn/ui, MSW.

**Spec:** `docs/superpowers/specs/2026-12-19-recallo-design.md` (§7 decks, entries; §8 "Nhập từ"; §9 API bộ từ / từ;
§11 màn hình "Bộ từ") · **Lộ trình:** `docs/superpowers/plans/2026-12-19-recallo-roadmap.md`

## Global Constraints

- Nhánh `feat/plan-03-vocabulary`. Commit tiếng Anh, Conventional Commits, scope `vocabulary`, `frontend`, `db`…
  (`.claude/rules/git.md`), kết thúc bằng dòng `Co-Authored-By` của phiên.
- Package `app.recallo.vocabulary`; module khác chỉ dùng kiểu ở package gốc. Module này chỉ dùng từ `identity` các
  kiểu gốc (`AuthUser`, `UserRegistered`).
- Migration duy nhất: `backend/src/main/resources/db/migration/V3__vocabulary.sql`.
- API dưới `/api/v1`; lỗi Problem Details có `code` (`ApiException`, `NotFoundException`).
- **Mọi truy vấn lọc theo `user_id` người đang đăng nhập**; tài nguyên không tồn tại hoặc của người khác → 404.
- Thời gian lấy từ bean `Clock`; ID bằng `Ids.newId()`.
- Bộ từ: tên 1–60 ký tự (sau `strip()`), không trùng tên trong cùng tài khoản (không phân biệt hoa / thường),
  mô tả 0–300 ký tự, tối đa **200 bộ từ** / tài khoản.
- Từ: mỗi bên (tiếng Anh, tiếng Việt) 1–20 đáp án, mỗi đáp án ≤ 200 ký tự, phải có ít nhất một đáp án "chấm được"
  (`Text.hasAnswer`); ghi chú ≤ 1000 ký tự. Dán hàng loạt ≤ **500** dòng / lần.
- Danh sách từ phân trang, mặc định 50 / trang, tối đa 100.
- Đáp án lưu đã làm sạch: NFC, `;` → `,`, gộp khoảng trắng, `strip()`, bỏ rỗng, bỏ trùng (theo `Text.normalize`).
- Mọi chữ hiển thị (UI, `detail` lỗi, thông báo validation) bằng tiếng Việt. Không đọc / in `.env`.
- **Mọi định danh bằng tiếng Anh**, kể cả tên method test Java (camelCase mô tả hành vi); tiếng Việt chỉ trong chuỗi,
  comment và mô tả test dạng chuỗi (`it('…')`, `@DisplayName`) — `.claude/rules/naming.md`.
- Frontend: chỉ dùng token màu, thành phần shadcn, nhãn luôn hiện, lỗi dưới ô, vùng chạm ≥ 44px, mobile-first
  (`.claude/rules/frontend.md`).

### Mã lỗi mới

| HTTP | `code` | `detail` |
|---|---|---|
| 404 | `DECK_NOT_FOUND` | Không tìm thấy |
| 404 | `ENTRY_NOT_FOUND` | Không tìm thấy |
| 409 | `DECK_NAME_TAKEN` | Bạn đã có bộ từ tên này |
| 409 | `DECK_LIMIT_REACHED` | Bạn đã có tối đa 200 bộ từ |
| 409 | `ENTRY_EXISTS` | Từ này đã được khôi phục |

Thông báo validation theo field: tên bộ "Tên bộ từ cần 1–60 ký tự", mô tả "Mô tả tối đa 300 ký tự",
`en` "Cần ít nhất một đáp án tiếng Anh", `vi` "Cần ít nhất một nghĩa tiếng Việt", đáp án dài
"Mỗi đáp án tối đa 200 ký tự", nhiều đáp án "Tối đa 20 đáp án mỗi bên", ghi chú "Ghi chú tối đa 1000 ký tự",
hàng loạt "Mỗi lần thêm tối đa 500 từ" (field `items`), lỗi từng dòng hàng loạt dùng field `items[<i>].en` /
`items[<i>].vi`.

## Review Focus

1. **Tìm kiếm có / không dấu, hoa / thường, ký tự đặc biệt**: "qua tao", "TÁO" đều tìm thấy "quả táo"; truy vấn
   chứa `%` hoặc `_` không khớp tất cả. Test ở Task 6.
2. **Văn bản dán từ Word / Windows** (CRLF, khoảng trắng thừa, Unicode NFD) → tách đúng dòng, lưu ở dạng NFC; dòng
   chỉ có dấu câu báo lỗi. Test ở Task 2 (parse) và Task 7 (lưu).
3. **Người dùng B đoán id bộ từ / từ của A** → 404 ở mọi endpoint, kể cả chuyển từ sang bộ của A và lọc danh sách
   theo `deckId` của A. Test ở Task 4, 5, 6.
4. **Bộ từ bị xóa trong lúc đang mở** (tab khác, bấm xóa hai lần) → 404 được xử lý: frontend quay về `/decks` kèm
   thông báo, không màn hình trắng. Test ở Task 9 và 10.
5. **Danh sách dài, nhiều từ tạo cùng thời điểm** (dán hàng loạt) → phân trang ổn định (sắp theo thời gian rồi theo
   id), "Xem thêm" không lặp / mất dòng. Test ở Task 6 và Task 10.

---

### Task 1: Hàm chuẩn hóa chữ dùng chung (Java)

**Files:**
- Create: `backend/src/main/java/app/recallo/shared/text/Text.java`
- Test: `backend/src/test/java/app/recallo/shared/text/TextTest.java`

**Interfaces:**
- Consumes: —
- Produces (`public final class Text`, hàm tĩnh thuần, chuyển **nguyên hành vi** từ
  `git show 0a4798c:src/lib/grading.ts` và `…:src/lib/entries.ts`):
  - `String normalize(String text)` — NFC, chữ thường (`Locale.ROOT`), nháy cong `‘’‛ʼ′\`´` → `'`, `..`+ → khoảng
    trắng, bỏ `.`, bỏ nháy không nằm giữa chữ / số, mọi dấu câu Unicode khác → khoảng trắng, gộp khoảng trắng, `strip`.
  - `String stripDiacritics(String text)` — NFD, bỏ dấu kết hợp (`\p{M}`), `đ`→`d`, `Đ`→`D`.
  - `String fold(String text)` — `stripDiacritics(text.toLowerCase(Locale.ROOT))` (dùng cho tìm kiếm).
  - `List<String> splitAnswers(String text)` — NFC, tách theo `;`, gộp khoảng trắng, `strip`, bỏ rỗng.
  - `boolean hasAnswer(List<String> answers)` — có ít nhất một phần tử `normalize(x)` khác rỗng.
  - `List<String> cleanAnswers(List<String> raw)` — mỗi phần tử: NFC, `;`→`,`, gộp khoảng trắng, `strip`; bỏ rỗng;
    bỏ trùng theo `normalize` (giữ lần xuất hiện đầu).
- `null` vào → coi như `""` / danh sách rỗng.

- [ ] **Step 1: Viết test thất bại** — chép nguyên các case từ `git show 0a4798c:src/lib/grading.test.ts`
  (khối `describe('chuẩn hóa')`) và `…:src/lib/entries.test.ts`, thêm:

```java
@Test void ignoresCasePunctuationAndExtraSpaces() {
  assertThat(Text.normalize("  Hello,   World!? ")).isEqualTo("hello world");
  assertThat(Text.normalize("well-known")).isEqualTo("well known");
  assertThat(Text.normalize("9 a.m.")).isEqualTo("9 am");
}
@Test void keepsInnerApostrophesDropsOuterQuotesAndStraightensCurlyOnes() {
  assertThat(Text.normalize("‘It’s’ o’clock")).isEqualTo("it's o'clock");
  assertThat(Text.normalize("“dogs’”")).isEqualTo("dogs");
}
@Test void normalizesUnicodeToNfc() { assertThat(Text.normalize(nfd("quả táo"))).isEqualTo(nfc("quả táo")); }
@Test void stripsVietnameseDiacriticsIncludingD() { assertThat(Text.stripDiacritics("Đường đi khó")).isEqualTo("Duong di kho"); }
@Test void foldsTextForSearch() { assertThat(Text.fold("QUẢ Táo")).isEqualTo("qua tao"); }
@Test void splitsAnswersOnSemicolons() { assertThat(Text.splitAnswers(" big;  large ;; ")).containsExactly("big", "large"); }
@Test void punctuationOnlyIsNotAnAnswer() { assertThat(Text.hasAnswer(List.of("?!", " "))).isFalse(); assertThat(Text.hasAnswer(List.of("?!", "ok"))).isTrue(); }
@Test void cleansAnswers() {
  assertThat(Text.cleanAnswers(List.of(" Big  dog ", "big dog!", nfd("quả;táo"), ""))).containsExactly("Big dog", nfc("quả,táo"));
}
@Test void handlesNullSafely() { assertThat(Text.normalize(null)).isEmpty(); assertThat(Text.cleanAnswers(null)).isEmpty(); }
```

- [ ] **Step 2: Chạy, xác nhận thất bại** — `backend/scripts/gradle-docker.sh test --tests '*TextTest'` → FAIL (thiếu lớp).
- [ ] **Step 3: Cài đặt** `Text` theo Interfaces (regex Java tương đương regex JS có cờ `u`; dùng `\p{L}\p{N}`,
  `\p{P}` với `Pattern.UNICODE_CHARACTER_CLASS` nếu cần).
- [ ] **Step 4: Chạy, xác nhận pass** — cùng lệnh → PASS; `backend/scripts/gradle-docker.sh test` → tất cả pass.
- [ ] **Step 5: Commit** — `feat(shared): add text normalization shared with the frontend`

---

### Task 2: Chuẩn hóa chữ và tách dòng hàng loạt (TypeScript)

**Files:**
- Create: `frontend/src/lib/text.ts`, `frontend/src/features/decks/bulk.ts`
- Test: `frontend/src/lib/text.test.ts`, `frontend/src/features/decks/bulk.test.ts`

**Interfaces:**
- Consumes: —
- Produces:
  - `text.ts`: `normalize(text: string): string`, `stripDiacritics(text: string): string`,
    `splitAnswers(text: string): string[]`, `hasAnswer(answers: string[]): boolean` — **cùng hành vi** với Task 1
    (chép từ `git show 0a4798c:src/lib/grading.ts` và `…:src/lib/entries.ts`).
  - `bulk.ts`: `interface BulkRow { line: number; raw: string; en: string[]; vi: string[]; error?: string }`,
    `parseBulk(text: string): BulkRow[]` (chép nguyên từ bản cũ: mỗi dòng `tiếng Anh = tiếng Việt`, chỉ bỏ dòng
    trống; lỗi: `Thiếu dấu "="`, `Có nhiều hơn một dấu "="`, `Thiếu phần tiếng Anh`, `Thiếu phần tiếng Việt`),
    `MAX_BULK_ROWS = 500`.

- [ ] **Step 1: Viết test thất bại** — chép nguyên test cũ (`chuẩn hóa` từ `grading.test.ts`, `tách dòng nhập
  hàng loạt` từ `entries.test.ts`), thêm:

```ts
it('CRLF, khoảng trắng thừa và NFD từ Word', () => {
  expect(parseBulk('  apple =  quả táo  \r\n'.normalize('NFD') + 'cat=mèo\r\n')).toEqual([
    { line: 1, raw: 'apple =  quả táo', en: ['apple'], vi: ['quả táo'], error: undefined },
    { line: 2, raw: 'cat=mèo', en: ['cat'], vi: ['mèo'], error: undefined },
  ])
})
it('cùng kết quả normalize với backend cho các case chung', () => { /* bảng case giống TextTest */ })
```

- [ ] **Step 2: Chạy, xác nhận thất bại** — `cd frontend && npx vitest run src/lib/text.test.ts src/features/decks/bulk.test.ts` → FAIL.
- [ ] **Step 3: Cài đặt** theo Interfaces (giá trị `raw` phải là dạng NFC đã `trim`).
- [ ] **Step 4: Chạy, xác nhận pass** → PASS; `npm test && npm run typecheck && npm run lint`.
- [ ] **Step 5: Commit** — `feat(frontend): add text normalization and bulk line parsing`

---

### Task 3: Schema, entity, repository, bộ từ mặc định

**Files:**
- Create: `backend/src/main/resources/db/migration/V3__vocabulary.sql`,
  `backend/src/main/java/app/recallo/vocabulary/package-info.java`,
  `backend/src/main/java/app/recallo/vocabulary/domain/Deck.java`,
  `backend/src/main/java/app/recallo/vocabulary/domain/Entry.java`,
  `backend/src/main/java/app/recallo/vocabulary/persistence/DeckRepository.java`,
  `backend/src/main/java/app/recallo/vocabulary/persistence/EntryRepository.java`,
  `backend/src/main/java/app/recallo/vocabulary/application/DefaultDeckListener.java`
- Test: `backend/src/test/java/app/recallo/vocabulary/persistence/VocabularySchemaTest.java`,
  `backend/src/test/java/app/recallo/vocabulary/application/DefaultDeckListenerTest.java`

**Interfaces:**
- Consumes: `Text` (Task 1), `UserRegistered(UUID userId)` (kế hoạch 02), `Ids`, `Clock`.
- Produces:
  - `V3__vocabulary.sql`: `create extension if not exists pg_trgm;` bảng `decks` và `entries` đúng §7 spec, cộng:
    `entries.en_keys text[] not null` (= `normalize` từng đáp án tiếng Anh, bỏ rỗng),
    `entries.search_text text not null` (= `fold` của en + vi + note nối bằng `\n`);
    chỉ mục: `unique (user_id, lower(name))` trên `decks`; `(user_id, deck_id, created_at desc, id desc)`,
    `gin (en_keys)`, `gin (search_text gin_trgm_ops)` trên `entries`; FK `user_id → users(id) on delete cascade`,
    `deck_id → decks(id) on delete cascade`. **Backfill**: chèn bộ "Từ của tôi" cho mọi người dùng đã có
    (`gen_random_uuid()` được phép trong migration).
  - Entity `Deck`: `id, userId, name, description, createdAt, updatedAt`;
    `static Deck create(UUID userId, String name, String description, Instant now)`, `rename(String, Instant)`,
    `describe(String, Instant)`.
  - Entity `Entry`: `id, userId, deckId, List<String> en, List<String> vi, note, correctCount, wrongCount,
    List<String> enKeys, searchText, createdAt, updatedAt` (`text[]` qua `@JdbcTypeCode(SqlTypes.ARRAY)`);
    `static Entry create(UUID userId, UUID deckId, List<String> en, List<String> vi, String note, Instant now)`,
    `update(List<String> en, List<String> vi, String note, Instant now)`, `moveTo(UUID deckId, Instant now)`,
    `static Entry restore(…tất cả trường…)`; `enKeys` / `searchText` luôn tính lại trong các hàm này.
  - `DeckRepository`: `List<Deck> findByUserIdOrderByCreatedAtAscIdAsc(UUID)`, `Optional<Deck> findByIdAndUserId(UUID, UUID)`,
    `long countByUserId(UUID)`, `boolean existsByUserIdAndNameIgnoreCase(UUID, String)`,
    `List<DeckCount> countEntriesByDeck(UUID userId)` (`record DeckCount(UUID deckId, long count)`).
  - `EntryRepository`: `Optional<Entry> findByIdAndUserId(UUID, UUID)`, `long countByDeckIdAndUserId(UUID, UUID)`
    (truy vấn tìm kiếm / trùng ở Task 6).
  - `DefaultDeckListener`: `@ApplicationModuleListener void on(UserRegistered e)` — tạo "Từ của tôi" nếu người đó
    chưa có bộ từ nào (idempotent).
  - Hằng số `Deck.DEFAULT_NAME = "Từ của tôi"`.

- [ ] **Step 1: Viết test thất bại**

```java
@Test void savesEntryArraysAndDerivesSearchKeys() { /* create(en ["Big", "large!"], vi ["to"]) → enKeys ["big","large"], searchText chứa "big\nlarge!\nto" đã fold */ }
@Test void databaseRejectsDuplicateDeckNameIgnoringCase() { /* "IELTS" rồi "ielts" cùng user → DataIntegrityViolationException */ }
@Test void deletingDeckDeletesItsEntries() { }
@Test void deletingUserDeletesDecksAndEntries() { }
@Test void backfillCreatesDefaultDeckForExistingUsers() {
  // PostgreSQLContainer riêng (không dùng context Spring): Flyway.configure().target("2").migrate() → chèn 1 user bằng SQL
  // → Flyway (không target).migrate() → user đó có đúng 1 bộ "Từ của tôi"
}
// DefaultDeckListenerTest — dùng Spring Modulith Scenario:
@Test void signUpCreatesDefaultDeck(Scenario scenario) {
  scenario.publish(new UserRegistered(userId)).andWaitForStateChange(() -> decks.findByUserIdOrderByCreatedAtAscIdAsc(userId), l -> !l.isEmpty())
    .andVerify(l -> assertThat(l).extracting(Deck::getName).containsExactly("Từ của tôi"));
}
@Test void repeatedEventDoesNotCreateDuplicateDeck() { }
```

- [ ] **Step 2: Chạy, xác nhận thất bại** — `backend/scripts/gradle-docker.sh test --tests 'app.recallo.vocabulary.*'` → FAIL.
- [ ] **Step 3: Cài đặt** theo Interfaces. Test listener dùng `@ApplicationModuleTest` hoặc `@SpringBootTest` +
  `Scenario` (thêm `spring-modulith-starter-test` đã có).
- [ ] **Step 4: Chạy, xác nhận pass** → PASS; `backend/scripts/gradle-docker.sh test` (gồm `ModularityTests`) → pass.
- [ ] **Step 5: Commit** — `feat(vocabulary): add deck and entry schema with default deck on sign-up`

---

### Task 4: API bộ từ

**Files:**
- Create: `backend/src/main/java/app/recallo/vocabulary/application/DeckService.java`,
  `backend/src/main/java/app/recallo/vocabulary/web/DeckController.java`,
  `backend/src/main/java/app/recallo/vocabulary/web/VocabularyDtos.java`
- Test: `backend/src/test/java/app/recallo/vocabulary/web/DeckApiTest.java`

**Interfaces:**
- Consumes: Task 3; `AuthUser` qua `@AuthenticationPrincipal`; `IdentityTestSupport.verifiedUser` + `as(user)`
  (MockMvc, MOCK env — **không** dùng `CookieClient` trong lớp này).
- Produces:
  - DTO: `DeckRequest(String name, String description)` (tên `strip()`; mô tả `strip()`, `null` → `""`),
    `DeckPatch(String name, String description)` (null = giữ nguyên),
    `DeckResponse(UUID id, String name, String description, long entryCount, Instant createdAt, Instant updatedAt)`.
  - `GET /api/v1/decks` → `List<DeckResponse>` (cũ trước, mới sau).
  - `POST /api/v1/decks` → 201 `DeckResponse`; trùng tên → 409 `DECK_NAME_TAKEN`; đủ 200 → 409 `DECK_LIMIT_REACHED`.
  - `GET /api/v1/decks/{id}` → `DeckResponse` / 404 `DECK_NOT_FOUND`.
  - `PATCH /api/v1/decks/{id}` → `DeckResponse`; trùng tên (với bộ khác) → 409.
  - `DELETE /api/v1/decks/{id}` → 204 (xóa luôn các từ).
  - `DeckService`: `list(UUID userId)`, `get(UUID userId, UUID deckId)`, `create(UUID userId, DeckRequest)`,
    `update(UUID userId, UUID deckId, DeckPatch)`, `delete(UUID userId, UUID deckId)`,
    `Deck requireOwned(UUID userId, UUID deckId)` (dùng lại ở Task 5–7). Trùng tên do race (`DataIntegrityViolation`)
    → 409 `DECK_NAME_TAKEN`.

- [ ] **Step 1: Viết test thất bại**

```java
@Test void createsAndListsDecksWithEntryCounts() { }
@Test void duplicateNameIgnoringCaseReturns409() { }
@Test void blankOrTooLongNameReturns400WithFieldError() { /* field name: "Tên bộ từ cần 1–60 ký tự" */ }
@Test void descriptionOver300CharsReturns400() { }
@Test void updatesNameAndDescription() { }
@Test void renameToOtherDecksNameReturns409ButOwnNameIsAllowed() { }
@Test void deleteRemovesEntriesAndSecondDeleteReturns404() { }
@Test void limitsUsersTo200Decks() { }
@Test void otherUserGets404ForMyDeck() { /* GET/PATCH/DELETE bằng user B → 404 DECK_NOT_FOUND */ }
@Test void unauthenticatedRequestReturns401() { }
```

- [ ] **Step 2: Chạy, xác nhận thất bại** — `... test --tests '*DeckApiTest'` → FAIL.
- [ ] **Step 3: Cài đặt** theo Interfaces.
- [ ] **Step 4: Chạy, xác nhận pass** → PASS; full suite pass.
- [ ] **Step 5: Commit** — `feat(vocabulary): add deck CRUD API`

---

### Task 5: API từ — thêm, sửa, chuyển bộ, xóa, khôi phục

**Files:**
- Create: `backend/src/main/java/app/recallo/vocabulary/application/EntryService.java`,
  `backend/src/main/java/app/recallo/vocabulary/web/EntryController.java`
- Modify: `VocabularyDtos.java`
- Test: `backend/src/test/java/app/recallo/vocabulary/web/EntryApiTest.java`

**Interfaces:**
- Consumes: Task 1 (`Text.cleanAnswers`, `hasAnswer`), Task 3, Task 4 (`DeckService.requireOwned`).
- Produces:
  - DTO: `EntryRequest(UUID deckId, List<String> en, List<String> vi, String note)`,
    `EntryPatch(UUID deckId, List<String> en, List<String> vi, String note)` (null = giữ nguyên),
    `EntryResponse(UUID id, UUID deckId, List<String> en, List<String> vi, String note, int correctCount,
    int wrongCount, Instant createdAt, Instant updatedAt)`,
    `EntryRestoreRequest(UUID id, UUID deckId, List<String> en, List<String> vi, String note, int correctCount,
    int wrongCount, Instant createdAt)`.
  - Validation dùng chung một lớp `EntryValidator` (làm sạch bằng `cleanAnswers` rồi kiểm tra: 1–20 đáp án, ≤ 200
    ký tự, `hasAnswer`, ghi chú ≤ 1000) → lỗi `VALIDATION_FAILED` với field `en` / `vi` / `note` và thông báo ở bảng
    trên; dùng lại ở Task 7 với tiền tố field `items[i].`.
  - `POST /api/v1/entries` → 201 `EntryResponse`; `deckId` không thuộc người dùng → 404 `DECK_NOT_FOUND`.
  - `GET /api/v1/entries/{id}` → `EntryResponse` / 404 `ENTRY_NOT_FOUND`.
  - `PATCH /api/v1/entries/{id}` → `EntryResponse` (đổi `deckId` = chuyển bộ; bộ đích phải thuộc người dùng).
  - `DELETE /api/v1/entries/{id}` → 204.
  - `POST /api/v1/entries/restore` → 201 `EntryResponse` (giữ nguyên id, bộ đếm, `createdAt`; id đã tồn tại → 409
    `ENTRY_EXISTS`; bộ từ đã bị xóa → 404 `DECK_NOT_FOUND`).

- [ ] **Step 1: Viết test thất bại**

```java
@Test void createEntryCleansAnswersAndStoresNfc() { /* en [" Big  dog ", nfd("quả;táo")] → ["Big dog", "quả,táo"] dạng NFC */ }
@Test void punctuationOnlyAnswerReturns400() { /* en ["?!"] → field en "Cần ít nhất một đáp án tiếng Anh" */ }
@Test void tooManyOrTooLongAnswersReturn400() { }
@Test void updatesEntryAndMovesItToAnotherDeck() { }
@Test void movingToAnotherUsersDeckReturns404() { }
@Test void restoreAfterDeleteKeepsIdCountersAndCreatedAt() { }
@Test void restoringTwiceReturns409() { }
@Test void restoringIntoDeletedDeckReturns404() { }
@Test void otherUserGets404ReadingUpdatingOrDeletingMyEntry() { }
```

- [ ] **Step 2: Chạy, xác nhận thất bại** — `... test --tests '*EntryApiTest'` → FAIL.
- [ ] **Step 3: Cài đặt** theo Interfaces.
- [ ] **Step 4: Chạy, xác nhận pass** → PASS; full suite pass.
- [ ] **Step 5: Commit** — `feat(vocabulary): add entry create, update, move, delete and restore`

---

### Task 6: Danh sách từ — tìm kiếm, sắp xếp, phân trang, kiểm tra trùng

**Files:**
- Modify: `EntryRepository.java`, `EntryService.java`, `EntryController.java`, `VocabularyDtos.java`
- Test: `backend/src/test/java/app/recallo/vocabulary/web/EntrySearchApiTest.java`

**Interfaces:**
- Consumes: Task 1 (`fold`, `normalize`), Task 3, Task 5.
- Produces:
  - `GET /api/v1/entries?deckId=&q=&sort=&page=&size=` → `EntryPage(List<EntryResponse> items, int page, int size,
    long totalItems, int totalPages)`.
    - `deckId` tùy chọn (không có = mọi bộ); có nhưng không thuộc người dùng → 404 `DECK_NOT_FOUND`.
    - `q`: `fold(q.strip())`; rỗng = không lọc; khớp chuỗi con trên `search_text` (thoát `%`, `_`, `\`).
    - `sort`: `newest` (mặc định: `created_at desc, id desc`), `oldest` (`asc, asc`), `az` (`lower(en[1]) asc, id asc`),
      `hardest` (`wrong_count desc, correct_count asc, created_at desc, id desc`); giá trị khác → 400 field `sort`.
    - `page` ≥ 0 (mặc định 0), `size` 1–100 (mặc định 50).
  - `POST /api/v1/entries/duplicates` `{ en: string[], excludeEntryId?: uuid }` →
    `List<DuplicateResponse(UUID id, UUID deckId, String deckName, List<String> en, List<String> vi)>` — mọi bộ của
    người dùng có chung ít nhất một khóa `normalize(en)` (`en_keys && :keys`), tối đa 10, mới trước.

- [ ] **Step 1: Viết test thất bại**

```java
@Test void searchIgnoresDiacriticsAndCase() { /* "quả táo" tìm bằng "qua tao", "TÁO", "táo" */ }
@Test void searchMatchesEnglishVietnameseAndNote() { }
@Test void percentAndUnderscoreDoNotMatchEverything() { /* q "%" và "_" → 0 kết quả khi không từ nào chứa ký tự đó */ }
@Test void filtersByDeckAndReturns404ForAnotherUsersDeck() { }
@Test void supportsFourSortOrders() { }
@Test void pagingIsStableWhenEntriesShareCreatedAt() { /* 120 từ cùng createdAt (dán hàng loạt), size 50: 3 trang, không trùng / thiếu id, totalItems 120 */ }
@Test void sizeOver100OrUnknownSortReturns400() { }
@Test void findsDuplicatesAcrossDecksIgnoringPunctuation() { /* có "Big; large" ở bộ IELTS → duplicates ["large!"] trả mục đó kèm deckName "IELTS"; excludeEntryId loại chính nó */ }
@Test void neverReturnsOtherUsersEntries() { }
```

- [ ] **Step 2: Chạy, xác nhận thất bại** — `... test --tests '*EntrySearchApiTest'` → FAIL.
- [ ] **Step 3: Cài đặt** — truy vấn JPQL / native với tham số; `az` dùng native `order by lower(en[1])`.
- [ ] **Step 4: Chạy, xác nhận pass** → PASS; full suite pass.
- [ ] **Step 5: Commit** — `feat(vocabulary): add entry search, sorting, paging and duplicate check`

---

### Task 7: Thêm nhiều từ một lần

**Files:**
- Modify: `EntryService.java`, `EntryController.java`, `VocabularyDtos.java`
- Test: `backend/src/test/java/app/recallo/vocabulary/web/BulkEntryApiTest.java`

**Interfaces:**
- Consumes: Task 5 (`EntryValidator`), Task 4 (`requireOwned`).
- Produces:
  - `POST /api/v1/entries/bulk` `{ deckId, items: [{ en: string[], vi: string[], note?: string }] }` →
    201 `{ "created": <n> }`. 1–500 mục; > 500 hoặc rỗng → 400 field `items` "Mỗi lần thêm tối đa 500 từ"
    (rỗng: "Cần ít nhất một từ"). **Tất cả hoặc không**: một mục sai → 400, `errors` liệt kê mọi mục sai với field
    `items[<i>].en` / `items[<i>].vi` / `items[<i>].note`, không lưu gì. Cùng `createdAt` cho cả lô.

- [ ] **Step 1: Viết test thất bại**

```java
@Test void creates500EntriesAtOnce() { }
@Test void over500OrEmptyReturns400() { }
@Test void oneInvalidItemSavesNothingAndReportsItsIndex() { /* items[1].vi, items[3].en */ }
@Test void storesNfcFromNfdInput() { }
@Test void anotherUsersDeckReturns404() { }
```

- [ ] **Step 2: Chạy, xác nhận thất bại** — `... test --tests '*BulkEntryApiTest'` → FAIL.
- [ ] **Step 3: Cài đặt** — một transaction, `saveAll`.
- [ ] **Step 4: Chạy, xác nhận pass** → PASS; full suite pass.
- [ ] **Step 5: Commit** — `feat(vocabulary): add bulk entry creation`

---

### Task 8: Hợp đồng API và hook dữ liệu frontend

**Files:**
- Modify: `frontend/src/lib/api/openapi.json`, `frontend/src/lib/api/schema.d.ts` (sinh lại)
- Create: `frontend/src/features/decks/api.ts`
- Test: `frontend/src/features/decks/api.test.ts`

**Interfaces:**
- Consumes: mọi endpoint Task 4–7; `api`, `unwrap`, `ApiError` (kế hoạch 02).
- Produces (TanStack Query, trong `api.ts`):
  - Kiểu `Deck`, `Entry`, `EntryPage`, `Duplicate`, `EntrySort = 'newest' | 'oldest' | 'az' | 'hardest'`.
  - Khóa: `DECKS_KEY = ['decks']`, `deckKey(id) = ['decks', id]`, `entriesKey(deckId, q, sort) = ['entries', deckId, q, sort]`.
  - `useDecks()`, `useDeck(id)`, `useCreateDeck()`, `useUpdateDeck()`, `useDeleteDeck()`;
    `useEntries({ deckId, q, sort })` (`useInfiniteQuery`, `size` 50, trang kế = `page + 1` khi `page + 1 < totalPages`);
    `useCreateEntry()`, `useUpdateEntry()`, `useDeleteEntry()`, `useRestoreEntry()`, `useBulkCreate()`,
    `checkDuplicates(en: string[], excludeEntryId?: string): Promise<Duplicate[]>`.
  - Sau mỗi thao tác ghi: invalidate `DECKS_KEY` (số từ thay đổi) và `['entries']`.

- [ ] **Step 1: Sinh lại hợp đồng** — `UPDATE_OPENAPI=1 backend/scripts/gradle-docker.sh test --tests '*OpenApiContractTest'`
  rồi `cd frontend && npm run api:gen`.
- [ ] **Step 2: Viết test thất bại** (MSW): tạo bộ từ invalidate `['decks']`; `useEntries` nối trang và dừng ở trang cuối;
  xóa từ invalidate `['entries']` và `['decks']`; lỗi 409 `DECK_NAME_TAKEN` thành `ApiError`.
- [ ] **Step 3: Chạy, xác nhận thất bại** — `npx vitest run src/features/decks/api.test.ts` → FAIL.
- [ ] **Step 4: Cài đặt** theo Interfaces.
- [ ] **Step 5: Chạy, xác nhận pass** — `npm test && npm run typecheck && npm run lint`; `git diff --exit-code src/lib/api`
  sau `npm run api:gen` sạch.
- [ ] **Step 6: Commit** — `feat(frontend): add deck and entry API hooks`

---

### Task 9: Trang danh sách bộ từ

**Files:**
- Create: `frontend/src/features/decks/DecksPage.tsx` (thay trang tạm), `DeckFormDialog.tsx`, `DeleteDeckDialog.tsx`,
  shadcn `dialog`, `alert-dialog`, `textarea`, `skeleton`, `badge`
- Modify: `frontend/src/app/router.tsx` (thêm `decks/:deckId`, `decks/:deckId/import` trỏ tới trang tạm cho Task 10, 11)
- Test: `frontend/src/features/decks/DecksPage.test.tsx`

**Interfaces:**
- Consumes: Task 8 hooks.
- Produces (bố cục §11 spec "Bộ từ"):
  - `/decks`: tiêu đề "Bộ từ", nút "+ Bộ từ mới"; mỗi bộ một hàng / thẻ: tên (liên kết `/decks/:id`), "N từ",
    nút "Luyện" (liên kết `/practice?deck=<id>`), menu ⋯ (`aria-label` "Tùy chọn bộ từ <tên>") gồm "Sửa", "Xóa".
    Đang tải: skeleton. Không có bộ nào: trạng thái trống "Bạn chưa có bộ từ nào" + nút "Tạo bộ từ đầu tiên".
  - `DeckFormDialog` (tạo / sửa): ô "Tên bộ từ", "Mô tả (không bắt buộc)"; lỗi server (`DECK_NAME_TAKEN`) dưới ô tên;
    thành công → toast "Đã tạo bộ từ" / "Đã lưu thay đổi".
  - `DeleteDeckDialog`: "Xóa bộ từ “<tên>”?" + "<N> từ trong bộ cũng sẽ bị xóa. Không thể hoàn tác." + nút
    "Xóa bộ từ" (màu `destructive`); 404 khi xóa (đã bị xóa ở nơi khác) → coi như thành công, toast "Đã xóa bộ từ".

- [ ] **Step 1: Viết test thất bại** — liệt kê bộ từ kèm số từ; tạo bộ mới (validation client "Tên bộ từ cần 1–60 ký tự");
  trùng tên hiện lỗi dưới ô; sửa tên; xóa hiện đúng số từ trong cảnh báo; xóa bị 404 vẫn đóng hộp thoại và cập nhật
  danh sách; trạng thái trống; nút ⋯ có `aria-label`.
- [ ] **Step 2: Chạy, xác nhận thất bại** — `npx vitest run src/features/decks/DecksPage.test.tsx` → FAIL.
- [ ] **Step 3: Cài đặt** — `npx shadcn@latest add -y dialog alert-dialog textarea skeleton badge` (stdin `</dev/null`).
- [ ] **Step 4: Chạy, xác nhận pass** — `npm test && npm run typecheck && npm run lint && npm run build`.
- [ ] **Step 5: Commit** — `feat(frontend): add decks page with create, edit and delete`

---

### Task 10: Trang bộ từ — danh sách từ, tìm kiếm, form từ, xóa có hoàn tác

**Files:**
- Create: `frontend/src/features/decks/DeckDetailPage.tsx`, `EntryList.tsx`, `EntryFormDialog.tsx`,
  `DuplicateWarning.tsx`, `use-debounced-value.ts`, shadcn `select`
- Modify: `frontend/src/app/router.tsx`
- Test: `frontend/src/features/decks/DeckDetailPage.test.tsx`, `EntryFormDialog.test.tsx`

**Interfaces:**
- Consumes: Task 2 (`splitAnswers`, `hasAnswer`), Task 8, Task 9 (`DeckFormDialog`, `DeleteDeckDialog`).
- Produces (bố cục §11 spec):
  - `/decks/:deckId`: tiêu đề "<tên> · <N> từ", nút "Luyện tập" (`/practice?deck=<id>`), nút "+ Thêm từ" kèm menu
    "Thêm một từ" / "Dán nhiều từ" (`/decks/:id/import`), menu ⋯ bộ từ (Sửa / Xóa → về `/decks`).
  - Ô tìm kiếm "Tìm trong bộ từ…" (debounce 300 ms, lưu `?q=` trên URL), chọn sắp xếp "Mới nhất / Cũ nhất / A → Z /
    Hay sai" (lưu `?sort=`).
  - Danh sách: máy tính dạng bảng (Tiếng Anh, Tiếng Việt, "✓ đúng ✕ sai" kèm `aria-label` "Đúng N lần, sai M lần", ⋯),
    điện thoại dạng thẻ; đáp án nối bằng "; ". Nút "Xem thêm" khi còn trang. Tìm không thấy: "Không có từ nào khớp “<q>”".
    Bộ trống: "Bộ từ này chưa có từ nào" + nút "Thêm từ đầu tiên".
  - `EntryFormDialog` (thêm / sửa): ô "Tiếng Anh", "Tiếng Việt" (gợi ý "Nhiều đáp án ngăn bằng dấu ;"), "Ghi chú",
    chọn "Bộ từ" (chỉ khi sửa — để chuyển bộ). Kiểm tra client bằng `splitAnswers` + `hasAnswer` với thông báo như backend.
    Khi gõ tiếng Anh (debounce 400 ms) gọi `checkDuplicates` → `DuplicateWarning` (không chặn lưu): "Đã có trong bộ
    “<deckName>”: <en> = <vi>". Thêm xong: giữ hộp thoại mở, xóa ô, focus "Tiếng Anh", toast "Đã thêm từ" (thêm liên tục);
    sửa xong: đóng, toast "Đã lưu thay đổi".
  - Xóa từ: không hỏi xác nhận; xóa ngay, toast "Đã xóa từ" kèm nút "Hoàn tác" trong 5 giây → `useRestoreEntry` với
    dữ liệu đã giữ; khôi phục 409 / 404 → toast lỗi tương ứng.
  - `GET /decks/:id` 404 (bộ đã bị xóa) → chuyển về `/decks` + toast "Bộ từ không còn tồn tại".

- [ ] **Step 1: Viết test thất bại** — hiện danh sách và "Xem thêm" nối trang không trùng; tìm kiếm cập nhật `?q=` sau
  debounce (fake timers); đổi sắp xếp; thêm từ (thêm liên tục, focus quay lại ô Tiếng Anh); lỗi client "Cần ít nhất một
  đáp án tiếng Anh" khi chỉ nhập dấu câu; cảnh báo trùng hiện tên bộ; sửa và chuyển bộ; xóa rồi "Hoàn tác" gọi restore
  đúng dữ liệu; bộ đã bị xóa → về `/decks` kèm toast; thẻ đúng / sai có `aria-label`.
- [ ] **Step 2: Chạy, xác nhận thất bại** — `npx vitest run src/features/decks` → FAIL.
- [ ] **Step 3: Cài đặt** — `npx shadcn@latest add -y select`; trang theo Interfaces.
- [ ] **Step 4: Chạy, xác nhận pass** — `npm test && npm run typecheck && npm run lint && npm run build`.
- [ ] **Step 5: Commit** — `feat(frontend): add deck detail page with search, entry form and undo delete`

---

### Task 11: Trang dán nhiều từ

**Files:**
- Create: `frontend/src/features/decks/BulkImportPage.tsx`
- Modify: `frontend/src/app/router.tsx`
- Test: `frontend/src/features/decks/BulkImportPage.test.tsx`

**Interfaces:**
- Consumes: Task 2 (`parseBulk`, `MAX_BULK_ROWS`), Task 8 (`useBulkCreate`, `checkDuplicates`).
- Produces:
  - `/decks/:deckId/import`: tiêu đề "Dán nhiều từ vào “<tên bộ>”", ô văn bản lớn có nhãn "Mỗi dòng một từ:
    tiếng Anh = tiếng Việt", gợi ý ví dụ `big; large = to; lớn`.
  - Bảng xem trước (cập nhật khi gõ, debounce 300 ms): Dòng, Tiếng Anh, Tiếng Việt, Trạng thái — dòng lỗi tô màu
    `destructive` kèm lý do; dòng trùng (gọi `checkDuplicates` cho toàn bộ đáp án tiếng Anh một lần khi văn bản dừng
    gõ) gắn nhãn `warning` "Đã có trong “<bộ>”" (vẫn được lưu).
  - Nút "Lưu <n> từ" / "Lưu <n> từ (bỏ <k> dòng lỗi)"; khóa khi `n = 0` hoặc > 500 dòng hợp lệ ("Mỗi lần thêm tối đa
    500 từ"). Thành công → toast "Đã thêm <n> từ", về `/decks/:id`.
  - Rời trang khi đã nhập văn bản: hộp thoại xác nhận của React Router (`useBlocker`) "Bỏ văn bản đang dán?".

- [ ] **Step 1: Viết test thất bại** — xem trước đúng số dòng hợp lệ / lỗi kèm lý do; nhãn nút đếm đúng; dòng trùng có nhãn;
  > 500 dòng khóa nút; lưu gửi đúng `items` (chỉ dòng hợp lệ) rồi chuyển trang; rời trang khi có văn bản hỏi xác nhận.
- [ ] **Step 2: Chạy, xác nhận thất bại** — `npx vitest run src/features/decks/BulkImportPage.test.tsx` → FAIL.
- [ ] **Step 3: Cài đặt** theo Interfaces.
- [ ] **Step 4: Chạy, xác nhận pass** — `npm test && npm run typecheck && npm run lint && npm run build`.
- [ ] **Step 5: Commit** — `feat(frontend): add bulk paste import page`

---

### Task 12: Kiểm tra toàn luồng và tài liệu

**Files:**
- Modify: `CLAUDE.md` (module `vocabulary`, `Text` dùng chung hai phía, mã lỗi mới), `README.md` (nếu cần),
  `docs/superpowers/plans/2026-12-19-recallo-roadmap.md` (ghi: `VocabularyApi` cho luyện tập chuyển sang kế hoạch 05;
  `Text` ở `app.recallo.shared.text`; `Lang`, `Scope`, `Grade` tạo ở kế hoạch 04 / 05)

**Interfaces:**
- Consumes: tất cả task trước.
- Produces: tài liệu cập nhật; xác nhận luồng thật trên Docker.

- [ ] **Step 1: Chạy stack** — `docker compose up -d --wait --force-recreate backend frontend` → healthy.
- [ ] **Step 2: Kiểm tra bằng script** (scratchpad, không commit; qua proxy `http://localhost:5173`, có CSRF + cookie):
  đăng ký → xác minh qua Mailpit → `GET /api/v1/decks` có "Từ của tôi" → tạo bộ "IELTS" → thêm 3 từ → dán 120 từ →
  tìm "qua tao" thấy "quả táo" → phân trang 3 trang đủ 123 từ → kiểm tra trùng → xóa / khôi phục → xóa bộ → 404.
  Expected: đúng mã HTTP từng bước.
- [ ] **Step 3: Chạy toàn bộ test** — `backend/scripts/gradle-docker.sh test` và
  `cd frontend && npm test && npm run typecheck && npm run lint && npm run build` → pass.
- [ ] **Step 4: Commit** — `docs: document vocabulary module`

---

## Hoàn thành kế hoạch 03 khi

- Toàn bộ test backend + frontend pass; CI xanh trên PR `feat/plan-03-vocabulary`.
- Tài khoản mới có "Từ của tôi"; tài khoản cũ cũng có sau migration.
- Trên `docker compose`: tạo / sửa / xóa bộ từ; thêm, sửa, chuyển bộ, xóa (có hoàn tác) từ; tìm không dấu; dán nhiều
  từ có xem trước và cảnh báo trùng; dùng được ở 375px và 1440px.
