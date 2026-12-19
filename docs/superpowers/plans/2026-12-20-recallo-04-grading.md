# Recallo 04 — Chấm điểm (grading): Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Thư viện Java thuần chấm câu trả lời gõ vào (đúng / gần đúng / sai, kèm diff từng ký tự), tính điểm phiên
và quy tắc hỏi lại — chuyển **nguyên hành vi** từ bản PWA cũ, kèm toàn bộ test của bản cũ.

**Architecture:** Module Spring Modulith mới `app.recallo.practice`, lúc này chỉ có package
`practice.domain.grading` gồm class `final` với hàm `static` thuần, **không phụ thuộc Spring**. Chuẩn hóa chữ dùng
lại `app.recallo.shared.text.Text.normalize` / `stripDiacritics` (đã có từ kế hoạch 03, giống hệt bản cũ). Hai enum
dùng chung `Grade`, `Lang` đặt ở `app.recallo.shared` để kế hoạch 05 (`vocabulary.VocabularyApi`) dùng được.
Kế hoạch này **không có** API, migration, hay thay đổi frontend.

**Tech Stack:** Java 25, JUnit 5 (`@Test`, `@ParameterizedTest` + `@CsvSource` / `@ValueSource`), AssertJ,
Spring Modulith `ApplicationModules.verify()`.

**Spec:** `docs/superpowers/specs/2026-12-19-recallo-design.md` (§6 Module, §8 "Nghiệp vụ chấm điểm và luyện tập",
§13 Chiến lược test) · **Lộ trình:** `docs/superpowers/plans/2026-12-19-recallo-roadmap.md` (mục "04 → 05")

**Nguồn chuyển (bản cũ):** `git show 0a4798c:src/lib/grading.ts`, `…:src/lib/grading.test.ts`,
`…:src/lib/session.ts`, `…:src/lib/session.test.ts`. Implementer **đọc trực tiếp các file này**; kế hoạch chỉ ghi
những chỗ dễ chuyển sai giữa JavaScript và Java.

## Global Constraints

- Nhánh `feat/plan-04-grading` tạo từ `main` mới nhất. Commit tiếng Anh, Conventional Commits, scope `practice`
  hoặc `shared` (`.claude/rules/git.md`), kết thúc bằng dòng `Co-Authored-By` của phiên.
- **Mọi định danh bằng tiếng Anh**, kể cả tên method test (camelCase mô tả hành vi); tiếng Việt chỉ trong chuỗi,
  comment, `@DisplayName` (`.claude/rules/naming.md`).
- Code trong `app.recallo.practice.domain.grading` không import `org.springframework.*`, không trạng thái, không I/O.
- Tên / kiểu cam kết với kế hoạch 05 (lộ trình "04 → 05") — dùng **đúng** như sau:
  - `app.recallo.shared.Grade` — `enum Grade { CORRECT, NEAR, WRONG }`
  - `app.recallo.shared.Lang` — `enum Lang { EN, VI }`
  - `record DiffPart(String text, boolean changed)`, `record Diff(List<DiffPart> typed, List<DiffPart> answer)`
  - `record GradeResult(Grade grade, Optional<Diff> diff)`
  - `Grader.grade(String typed, List<String> answers, Lang lang): GradeResult`
  - `Grader.sessionScore(List<Grade> firstGrades): int` (0–100)
  - `RetryQueue.askAgain(boolean isFirstAttempt, Grade grade): boolean`
- Quy tắc §8 spec (chép nguyên):
  - Chuẩn hóa: NFC, chữ thường, nháy cong → `'`, bỏ dấu chấm (`a.m.` = `am`), bỏ nháy bao ngoài nhưng giữ nháy trong
    từ, dấu câu khác → khoảng trắng, gộp khoảng trắng — **dùng `Text.normalize`, không viết lại**.
  - Tiếng Anh: khai triển viết tắt (`can't` = `can not`, `won't`, `n't`, `I'm`, `let's`, `'re`, `'ve`, `'ll`;
    `he's` → `he is` / `he has`; `'d` → `had` / `would`), **tối đa 64 dạng**.
  - Đúng: một dạng của câu gõ trùng một dạng của bất kỳ đáp án nào.
  - Gần đúng: tiếng Anh — Levenshtein ≤ ngưỡng theo độ dài đáp án (**< 5 ký tự: 0; 5–10: 1; > 10: 2**);
    tiếng Việt — trùng khi bỏ dấu (kể cả `đ` → `d`). Kèm diff từng ký tự so với đáp án gần nhất.
  - Sai: còn lại, hoặc gõ rỗng.
  - Điểm phiên = trung bình (đúng 1, gần đúng 0.5, sai 0) của lần trả lời đầu mỗi câu, ×100, làm tròn.
  - Hỏi lại: lần đầu — hỏi lại nếu `WRONG`; lần sau — hỏi lại nếu khác `CORRECT`.
- "Ký tự" (độ dài, Levenshtein, diff) là **code point Unicode**, như `[...s]` của JavaScript — không phải `char`.

### Kế toán test bản cũ (ruling)

Spec ghi "61 case"; đếm thật trong ba file nguồn (mỗi dòng `it.each` tính một case): `grading.test.ts` 39,
`session.test.ts` 8, `entries.test.ts` 4. Phân bổ:

| Nguồn | Case | Ở đâu |
|---|---|---|
| `grading.test.ts` › "chuẩn hóa" | 3 | Đã có trong `TextTest` (kế hoạch 03) — không chép lại |
| `grading.test.ts` còn lại | 36 | Kế hoạch này (Task 1–3) |
| `session.test.ts` › "phiên luyện tập" | 5 | Kế hoạch này (Task 4), qua bộ mô phỏng hàng đợi trong test |
| `session.test.ts` › xáo trộn, giới hạn số câu, phạm vi | 3 | Kế hoạch 05 (`Scope`, chọn câu) |
| `entries.test.ts` | 4 | Đã có ở kế hoạch 03 (`parseBulk` frontend, trùng qua `en_keys`) |

## Review Focus

1. **Chi phí với đầu vào dài**: câu gõ ~200 ký tự đầy viết tắt (`he's`, `I'd` → 64 dạng) so với 20 đáp án dài 200
   ký tự phải chấm xong nhanh (< 1 giây), vì server chấm trong request. Task 3 thêm test có thời hạn.
2. **Emoji / ký tự ngoài BMP** (`café 😀`): độ dài, Levenshtein và diff tính theo code point, không cắt đôi cặp
   surrogate. Task 2 thêm test.
3. **Đầu vào `null` hoặc danh sách đáp án rỗng / toàn đáp án rỗng sau chuẩn hóa** (`["?!"]`): trả `WRONG`, không
   ném lỗi. Task 3 thêm test.
4. **Thứ tự chọn "đáp án gần nhất" khi hòa khoảng cách**: giữ đáp án / dạng gặp **trước** (so sánh `<` chặt) để diff
   giống bản cũ. Task 3 thêm test hai đáp án cùng cách một lỗi.
5. **Làm tròn điểm ở mốc .5** (`[NEAR, WRONG, WRONG, WRONG]` = 12.5 → **13**): tính bằng số nguyên, không lệch do số
   thực. Task 4 thêm test.

---

## File Structure

| File | Trách nhiệm |
|---|---|
| `backend/src/main/java/app/recallo/shared/Grade.java` | `enum Grade { CORRECT, NEAR, WRONG }` |
| `backend/src/main/java/app/recallo/shared/Lang.java` | `enum Lang { EN, VI }` |
| `backend/src/main/java/app/recallo/practice/package-info.java` | `@ApplicationModule(displayName = "Practice")` |
| `…/practice/domain/grading/EnglishForms.java` | Khai triển viết tắt tiếng Anh |
| `…/practice/domain/grading/DiffPart.java`, `Diff.java` | Record diff |
| `…/practice/domain/grading/CharDiff.java` | Levenshtein (đầy đủ + có ngưỡng), diff từng ký tự |
| `…/practice/domain/grading/GradeResult.java` | Kết quả chấm |
| `…/practice/domain/grading/Grader.java` | `grade`, `typoLimit`, `sessionScore` |
| `…/practice/domain/grading/RetryQueue.java` | Quy tắc hỏi lại |
| `backend/src/test/java/app/recallo/practice/domain/grading/*Test.java` | Test tương ứng |
| `CLAUDE.md`, `docs/superpowers/plans/2026-12-19-recallo-roadmap.md` | Ghi chú module (Task 4) |

Lệnh test chung cho kế hoạch (thay `<Class>` theo task):
`backend/scripts/gradle-docker.sh test --tests 'app.recallo.practice.domain.grading.<Class>'`

---

### Task 1: Enum dùng chung, module `practice`, khai triển viết tắt tiếng Anh

**Files:**
- Create: `backend/src/main/java/app/recallo/shared/Grade.java`, `backend/src/main/java/app/recallo/shared/Lang.java`
- Create: `backend/src/main/java/app/recallo/practice/package-info.java` (Javadoc "Luyện tập: phiên, câu hỏi, chấm
  điểm.", cùng dạng `vocabulary/package-info.java`)
- Create: `backend/src/main/java/app/recallo/practice/domain/grading/EnglishForms.java`
- Test: `backend/src/test/java/app/recallo/practice/domain/grading/EnglishFormsTest.java`

**Interfaces:**
- Produces: `Grade`, `Lang` (Global Constraints); `static List<String> EnglishForms.of(String normalized)` —
  danh sách không trùng, **phần tử đầu luôn là `normalized`**, tối đa `EnglishForms.MAX_FORMS = 64` phần tử; đầu vào
  đã qua `Text.normalize`.

- [ ] **Step 1: Write the failing test**

`EnglishFormsTest` kiểm trực tiếp `EnglishForms.of` (các case chấm `correct` cả hai chiều nằm ở Task 3):

```java
@Test void keepsOriginalFormFirst()            // of("he's tall").getFirst() == "he's tall"
@Test void expandsNotContractions()            // of("can't") chứa "can not"; of("cannot") chứa "can not";
                                               // of("won't") chứa "will not"; of("shan't") chứa "shall not";
                                               // of("don't") chứa "do not"
@Test void leavesAintUnexpanded()              // of("ain't") == List.of("ain't")
@Test void expandsSubjectS()                   // of("he's gone") chứa cả "he is gone" và "he has gone"
@Test void doesNotExpandPossessiveS()          // of("my father's car") == List.of("my father's car")
@Test void expandsD()                          // of("i'd go") chứa "i had go" và "i would go"
@Test void capsFormsAtSixtyFour()              // chuỗi 7 lần "he's i'd " (đã normalize) → size() == 64
@Test void returnsSingleFormWithoutContractions() // of("apple") == List.of("apple")
```

- [ ] **Step 2: Run test to verify it fails**

Run: `backend/scripts/gradle-docker.sh test --tests 'app.recallo.practice.domain.grading.EnglishFormsTest'`
Expected: FAIL — biên dịch lỗi, `EnglishForms` chưa tồn tại.

- [ ] **Step 3: Implement `Grade`, `Lang`, `package-info`, `EnglishForms.of`**

Chép `englishForms` của bản cũ, chú ý:
- Chuỗi `replace(/…/g, …)` toàn cục → `Pattern.matcher(s).replaceAll(…)`, cùng thứ tự; giữ mẹo `ain't` → `ain’t`
  (U+2019) rồi đổi lại.
- `S_CONTRACTION` và `D_CONTRACTION` **không có cờ `g`** trong bản cũ → dùng `replaceFirst`, không `replaceAll`.
- Biên `\b`: dùng `Pattern.compile` mặc định (Java 25: `\b` theo `\w` ASCII, giống JavaScript không cờ `u`);
  **không** bật `UNICODE_CHARACTER_CLASS`. Nhóm `$1` giữ nguyên.
- `Set` của JS giữ thứ tự chèn → `LinkedHashSet`; `pending.pop()` là ngăn xếp LIFO → `ArrayDeque` dùng
  `push` / `pop`, đẩy dạng `has`/`had` trước rồi `is`/`would` như bản cũ. Vòng lặp dừng khi hết `pending` hoặc
  `forms.size() >= MAX_FORMS`. Trả `List.copyOf(forms)`.

- [ ] **Step 4: Run test to verify it passes**

Run: lệnh Step 2, rồi `backend/scripts/gradle-docker.sh test --tests 'app.recallo.ModularityTests'`
Expected: PASS cả hai (module `practice` mới không vi phạm ranh giới).

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/app/recallo/shared/Grade.java backend/src/main/java/app/recallo/shared/Lang.java \
  backend/src/main/java/app/recallo/practice backend/src/test/java/app/recallo/practice
git commit -m "feat(practice): add english contraction forms for grading"
```

---

### Task 2: Levenshtein và diff từng ký tự

**Files:**
- Create: `…/practice/domain/grading/DiffPart.java`, `Diff.java`, `CharDiff.java`
- Test: `backend/src/test/java/app/recallo/practice/domain/grading/CharDiffTest.java`

**Interfaces:**
- Produces:
  - `record DiffPart(String text, boolean changed)`
  - `record Diff(List<DiffPart> typed, List<DiffPart> answer)` — compact constructor `List.copyOf` cả hai.
  - `static int CharDiff.levenshtein(String a, String b)` — đầy đủ, theo code point.
  - `static int CharDiff.levenshtein(String a, String b, int max)` — trả khoảng cách đúng nếu `≤ max`, ngược lại
    trả `max + 1` (thuật toán dải băng rộng `2·max + 1`, thoát sớm khi `|len(a) − len(b)| > max`).
  - `static Diff CharDiff.diff(String typed, String answer)` — chép `diffChars` bản cũ.

- [ ] **Step 1: Write the failing test**

```java
@Test void computesLevenshteinDistance()        // levenshtein("kitten","sitting") == 3; levenshtein("","abc") == 3
@Test void countsCodePointsNotChars()           // levenshtein("😀","😁") == 1; levenshtein("a😀","a") == 1
@ParameterizedTest @CsvSource({"kitten,sitting", "apple,aple", "environment,enviromnt", "abc,xyz", "'',abcd"})
void boundedLevenshteinMatchesFullUpToLimit(String a, String b)
    // với max ∈ {0,1,2}: levenshtein(a,b,max) == Math.min(levenshtein(a,b), max + 1)
@Test void marksOnlyChangedVietnameseChar()     // diff("qua táo","quả táo"):
    // typed  = [("qu",false),("a",true),(" táo",false)]
    // answer = [("qu",false),("ả",true),(" táo",false)]
@Test void marksInsertedChar()                  // diff("bananna","banana"): ghép answer.text == "banana";
                                                // các phần changed của typed == ["n"]
@Test void keepsSurrogatePairsWhole()           // diff("cafe 😀","café 😀"): ghép typed == "cafe 😀",
    // ghép answer == "café 😀", phần changed của answer == ["é"], không DiffPart nào chứa nửa cặp surrogate
```

- [ ] **Step 2: Run test to verify it fails**

Run: `backend/scripts/gradle-docker.sh test --tests 'app.recallo.practice.domain.grading.CharDiffTest'`
Expected: FAIL — biên dịch lỗi, `CharDiff` chưa tồn tại.

- [ ] **Step 3: Implement `DiffPart`, `Diff`, `CharDiff`**

Làm việc trên `int[] cps = s.codePoints().toArray()`; tạo chuỗi bằng `new String(cps, i, 1)` / `appendCodePoint`.
`diff` chép đúng thứ tự truy vết của bản cũ — từ cuối bảng, ưu tiên **chéo** (khi
`table[i][j] == table[i-1][j-1] + (same ? 0 : 1)`), rồi **xóa** (ký tự của câu gõ, `changed = true`), cuối cùng
**chèn** (ký tự đáp án, `changed = true`); ký tự được ghép vào đầu phần tử đầu nếu cùng `changed`, ngược lại thêm
phần tử mới ở đầu.

- [ ] **Step 4: Run test to verify it passes**

Run: lệnh Step 2. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/app/recallo/practice/domain/grading backend/src/test/java/app/recallo/practice/domain/grading
git commit -m "feat(practice): add code point levenshtein and char diff"
```

---

### Task 3: `Grader.grade`

**Files:**
- Create: `…/practice/domain/grading/GradeResult.java`, `Grader.java`
- Test: `backend/src/test/java/app/recallo/practice/domain/grading/GraderTest.java`

**Interfaces:**
- Consumes: `Text.normalize`, `Text.stripDiacritics` (shared); `EnglishForms.of` (Task 1);
  `CharDiff.levenshtein(a, b)`, `CharDiff.levenshtein(a, b, max)`, `CharDiff.diff` (Task 2).
- Produces:
  - `record GradeResult(Grade grade, Optional<Diff> diff)` — compact constructor ném `IllegalArgumentException` nếu
    `diff` có giá trị mà `grade != NEAR` hoặc `NEAR` mà thiếu diff; factory `static GradeResult correct()`,
    `wrong()`, `near(Diff diff)`.
  - `static GradeResult Grader.grade(String typed, List<String> answers, Lang lang)` — `typed` / `answers` `null`
    coi như rỗng.
  - `static int Grader.typoLimit(int answerLength)` — `< 5 → 0`, `≤ 10 → 1`, còn lại `2`.

- [ ] **Step 1: Write the failing test**

Helper trong test: `Grade en(String typed, String... answers)` / `vi(...)` = `Grader.grade(typed, List.of(answers),
Lang.EN|VI).grade()`. Chép **từng case** của `grading.test.ts` (trừ "chuẩn hóa" và "điểm phiên"), giá trị y nguyên:

```java
// đúng
@Test void ignoresCaseAndPunctuation()        // en("HOW are you","How are you?")==CORRECT; vi("Bạn khỏe không","bạn khỏe không?")==CORRECT
@Test void acceptsDifferentUnicodeComposition() // vi(NFD("quả táo"),"quả táo")==CORRECT
@Test void matchesAnyAnswer()                 // en("large","big","large"); vi("lớn","to","lớn") → CORRECT
@Test void prefersBestResultAcrossAnswers()   // en("color","colour","color"); vi("ma","má","ma") → CORRECT
// viết tắt: 14 dòng, mỗi dòng kiểm en(short,full), en(full,short), en(short,short) đều CORRECT
@ParameterizedTest @CsvSource(delimiter = '|', value = {
  "I'm happy|I am happy", "I’m happy|I am happy", "don't|do not", "can't|cannot", "won't|will not",
  "they're|they are", "I've|I have", "we'll|we will", "let's go|let us go", "shouldn't've|should not have",
  "he's tall|he is tall", "he's gone|he has gone", "I'd go|I would go", "I'd gone|I had gone"})
void treatsContractionAsEquivalentBothWays(String shortForm, String fullForm)
@Test void doesNotTreatPossessiveAsContraction() // en("my father's car","my father is car") != CORRECT
// tiếng Việt thiếu dấu
@Test void missingOrWrongDiacriticsIsNear()   // vi("qua tao","quả táo")==NEAR; vi("quá tảo","quả táo")==NEAR
@Test void treatsDAsDStroke()                 // vi("di","đi")==NEAR; vi("Duong","đường")==NEAR
@Test void wrongLetterIsWrongEvenIfOneChar()  // vi("qua cao","quả táo")==WRONG; vi("xin chàoo","xin chào")==WRONG
// lỗi chính tả tiếng Anh
@Test void shortAnswerNeedsExactMatch()       // en("boak","book")==WRONG
@Test void midLengthAnswerAllowsOneTypo()     // en("aple","apple")==NEAR; en("aplle","apple")==NEAR;
    // en("appel","apple")==WRONG; en("strawbery","strawberry")==NEAR; en("strawbey","strawberry")==WRONG
@Test void longAnswerAllowsTwoTypos()         // en("enviromnt","environment")==NEAR; en("enviromt","environment")==WRONG
@Test void englishIgnoresVietnameseDiacriticRule() // en("cafe","café")==WRONG
// câu trống
@ParameterizedTest @ValueSource(strings = {"", "   ", "?!", ";"})
void blankInputIsWrong(String typed)          // en(typed,"apple")==WRONG; vi(typed,"táo")==WRONG
// diff
@Test void nearVietnameseCarriesDiff()        // grade("qua táo",["quả táo"],VI).diff() == Optional.of(diff y như CharDiffTest)
@Test void nearEnglishDiffsAgainstClosestAnswer() // grade("bananna",["orange","banana"],EN): ghép answer=="banana", typed changed==["n"]
@Test void correctAndWrongHaveNoDiff()        // grade("apple",["apple"],EN).diff().isEmpty(); grade("zzz",["apple"],EN).diff().isEmpty()
```

Case mới (Review Focus 1, 3, 4):

```java
@Test void nullOrEmptyAnswersAreWrong()       // grade(null,["apple"],EN), grade("apple",List.of(),EN),
                                              // grade("apple",["?!"," "],EN) → WRONG, không ném lỗi
@Test void tieKeepsFirstNearestAnswer()       // grade("house",["houses","mouse"],EN): NEAR, ghép diff.answer=="houses";
                                              // grade("house",["mouse","houses"],EN): ghép diff.answer=="mouse"
@Test void gradesLongContractionHeavyInputQuickly()
    // typed = chuỗi "he's i'd " lặp đến ~200 ký tự; answers = 20 chuỗi cùng dạng, mỗi chuỗi đổi 1 chữ, ~200 ký tự;
    // assertTimeoutPreemptively(Duration.ofSeconds(1), () -> Grader.grade(typed, answers, EN)) với cả EN và VI
```

- [ ] **Step 2: Run test to verify it fails**

Run: `backend/scripts/gradle-docker.sh test --tests 'app.recallo.practice.domain.grading.GraderTest'`
Expected: FAIL — biên dịch lỗi, `Grader` chưa tồn tại.

- [ ] **Step 3: Implement `GradeResult` và `Grader.grade`, `Grader.typoLimit`**

Chép `gradeAnswer` bản cũ: `input = Text.normalize(typed)`, rỗng → `wrong()`; dạng = `EnglishForms.of` cho `EN`,
`List.of(s)` cho `VI`; duyệt đáp án → dạng đáp án → dạng câu gõ, trùng → `correct()` ngay; giữ `nearest` với so
sánh `<` chặt; cuối cùng `near(CharDiff.diff(nearest.input, nearest.answer))` hoặc `wrong()`. Hai chỗ khác bản cũ
nhưng **không đổi kết quả** (để đạt Review Focus 1):
- `EN`: `d = CharDiff.levenshtein(inputForm, answerForm, typoLimit(len(answerForm)))`; gần đúng khi `d ≤ limit`.
- `VI`: chỉ khi `stripDiacritics(inputForm).equals(stripDiacritics(answerForm))` mới tính
  `CharDiff.levenshtein(inputForm, answerForm)` (đầy đủ) để so `nearest`.
- Tính `EnglishForms.of(input)` một lần ngoài vòng lặp.

- [ ] **Step 4: Run test to verify it passes**

Run: lệnh Step 2. Expected: PASS (36 case cũ + 3 case mới).

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/app/recallo/practice/domain/grading backend/src/test/java/app/recallo/practice/domain/grading
git commit -m "feat(practice): grade typed answers as correct, near or wrong"
```

---

### Task 4: Điểm phiên, quy tắc hỏi lại, mô phỏng phiên, tài liệu

**Files:**
- Modify: `…/practice/domain/grading/Grader.java` (thêm `sessionScore`)
- Create: `…/practice/domain/grading/RetryQueue.java`
- Test: `GraderTest.java` (thêm), `backend/src/test/java/app/recallo/practice/domain/grading/RetryQueueTest.java`
- Modify: `CLAUDE.md`, `docs/superpowers/plans/2026-12-19-recallo-roadmap.md`

**Interfaces:**
- Consumes: `Grader.grade` (Task 3), `Text.cleanAnswers` (shared, đổi `;` → `,`).
- Produces: `static int Grader.sessionScore(List<Grade> firstGrades)`;
  `static boolean RetryQueue.askAgain(boolean isFirstAttempt, Grade grade)`.

- [ ] **Step 1: Write the failing tests**

Trong `GraderTest` (chép "điểm phiên" + Review Focus 5):

```java
@Test void scoresOnHundredPointScaleRounded() // [CORRECT,NEAR,WRONG]→50; [CORRECT,CORRECT,WRONG]→67;
                                              // [CORRECT,WRONG,WRONG]→33; [CORRECT]→100
@Test void emptySessionScoresZero()           // sessionScore(List.of())==0
@Test void roundsHalfUp()                     // [NEAR,WRONG,WRONG,WRONG]→13; [NEAR]→50
```

`RetryQueueTest`:

```java
@ParameterizedTest @CsvSource({"true,CORRECT,false","true,NEAR,false","true,WRONG,true",
                               "false,CORRECT,false","false,NEAR,true","false,WRONG,true"})
void decidesWhetherToAskAgain(boolean isFirst, Grade grade, boolean expected)
```

Cộng 5 case "phiên luyện tập" của `session.test.ts`, chạy trên lớp lồng **chỉ có trong test**
`SessionSimulator` (giữ `List<List<String>> enAnswers` hỏi chiều vi→en, `Deque<Integer> queue`, `Grade[] first`,
phản hồi hiện tại `{typed, grade, isFirst}`), với `submit(typed)` (gọi `Grader.grade`, ghi `first` nếu lần đầu),
`accept()` ("Tính là đúng": thêm `Text.cleanAnswers(List.of(typed))` vào đáp án, đổi phản hồi thành `CORRECT`, đổi
`first` thành `CORRECT` nếu là lần đầu), `next()` (lấy đầu hàng, `RetryQueue.askAgain` → đẩy về cuối hoặc bỏ),
`score()` = `Grader.sessionScore` trên các `first` khác `null`, `answered()` = số `first` khác `null`.
Từ: `apple` = `["apple"]` (index 0), `cat` = `["cat"]` (index 1). `answer(t)` = `submit(t)` rồi `next()`.

```java
@Test void retriesWrongAtEndUntilCorrectCountingFirstAttempt()
    // begin(apple,cat); answer("sai") → queue [1,0]; answer("cat"); answer("vẫn sai") → [0];
    // answer("aple") → [0]; answer("apple") → []; answered()==2, score()==50
@Test void nearOnFirstAttemptIsNotRetried()   // begin(apple); answer("aple") → queue [], score()==50
@Test void acceptChangesScoreAndAddsAnswer()  // begin(apple); submit("red; fruit"); accept();
    // enAnswers[0] == ["apple","red, fruit"]; next() → queue []; score()==100
@Test void acceptOnRetryKeepsFirstGrade()     // begin(apple); answer("x"); submit("fruit"); accept(); next()
    // → queue [], score()==0
@Test void finishingEarlyCountsOnlyAnswered() // begin(apple,cat); answer("apple") → answered()==1, score()==100
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `backend/scripts/gradle-docker.sh test --tests 'app.recallo.practice.domain.grading.*'`
Expected: FAIL — biên dịch lỗi, `sessionScore` / `RetryQueue` chưa tồn tại.

- [ ] **Step 3: Implement `Grader.sessionScore` và `RetryQueue.askAgain`**

Điểm tính bằng số nguyên theo nửa điểm: `halves = 2·#CORRECT + #NEAR`, `n = size`;
`score = (halves · 100 + n) / (2n)` (chia nguyên = làm tròn nửa lên), `n == 0 → 0`. `askAgain`:
`isFirstAttempt ? grade == WRONG : grade != CORRECT`.

- [ ] **Step 4: Run tests to verify they pass**

Run: lệnh Step 2. Expected: PASS.

- [ ] **Step 5: Cập nhật tài liệu**

- `CLAUDE.md`: thêm mục "## Module practice (chấm điểm)" ngay sau mục vocabulary: grading là Java thuần ở
  `app.recallo.practice.domain.grading` (`Grader`, `RetryQueue`, `CharDiff`, `EnglishForms`), chuyển nguyên từ
  `git show 0a4798c:src/lib/grading.ts`; `Grade` / `Lang` ở `app.recallo.shared`; ký tự = code point; tiếng Anh dùng
  Levenshtein có ngưỡng nên chi phí chấm tỉ lệ với độ dài, kế hoạch 05 phải giới hạn độ dài câu gõ.
- Lộ trình, mục "04 → 05": ghi "đã xong ở kế hoạch 04"; thêm dòng: kế hoạch 05 giới hạn `typed` **≤ 200 ký tự**
  (bằng giới hạn một đáp án, vì "Tính là đúng" thêm câu gõ vào đáp án); ba case `session.test.ts` (xáo trộn, giới
  hạn số câu, phạm vi) chuyển ở kế hoạch 05.

- [ ] **Step 6: Kiểm tra toàn bộ backend**

Run: `backend/scripts/gradle-docker.sh test`
Expected: BUILD SUCCESSFUL, không test nào hỏng (gồm `ModularityTests`, `OpenApiContractTest` không đổi).

- [ ] **Step 7: Commit**

```bash
git add backend/src CLAUDE.md docs/superpowers/plans/2026-12-19-recallo-roadmap.md
git commit -m "feat(practice): add session score and retry rule"
```
