package app.recallo.practice.domain.grading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import app.recallo.shared.Grade;
import app.recallo.shared.Lang;
import java.text.Normalizer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class GraderTest {

	private static Grade en(String typed, String... answers) {
		return Grader.grade(typed, List.of(answers), Lang.EN).grade();
	}

	private static Grade vi(String typed, String... answers) {
		return Grader.grade(typed, List.of(answers), Lang.VI).grade();
	}

	private static String join(List<DiffPart> parts) {
		StringBuilder sb = new StringBuilder();
		parts.forEach(p -> sb.append(p.text()));
		return sb.toString();
	}

	@Test
	@DisplayName("Bỏ qua hoa/thường và dấu câu")
	void ignoresCaseAndPunctuation() {
		assertThat(en("HOW are you", "How are you?")).isEqualTo(Grade.CORRECT);
		assertThat(vi("Bạn khỏe không", "bạn khỏe không?")).isEqualTo(Grade.CORRECT);
	}

	@Test
	void acceptsDifferentUnicodeComposition() {
		assertThat(vi(Normalizer.normalize("quả táo", Normalizer.Form.NFD), "quả táo")).isEqualTo(Grade.CORRECT);
	}

	@Test
	void matchesAnyAnswer() {
		assertThat(en("large", "big", "large")).isEqualTo(Grade.CORRECT);
		assertThat(vi("lớn", "to", "lớn")).isEqualTo(Grade.CORRECT);
	}

	@Test
	void prefersBestResultAcrossAnswers() {
		assertThat(en("color", "colour", "color")).isEqualTo(Grade.CORRECT);
		assertThat(vi("ma", "má", "ma")).isEqualTo(Grade.CORRECT);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"I'm happy|I am happy", "I’m happy|I am happy", "don't|do not", "can't|cannot", "won't|will not",
			"they're|they are", "I've|I have", "we'll|we will", "let's go|let us go",
			"shouldn't've|should not have", "he's tall|he is tall", "he's gone|he has gone", "I'd go|I would go",
			"I'd gone|I had gone"})
	void treatsContractionAsEquivalentBothWays(String shortForm, String fullForm) {
		assertThat(en(shortForm, fullForm)).isEqualTo(Grade.CORRECT);
		assertThat(en(fullForm, shortForm)).isEqualTo(Grade.CORRECT);
		assertThat(en(shortForm, shortForm)).isEqualTo(Grade.CORRECT);
	}

	@Test
	void doesNotTreatPossessiveAsContraction() {
		assertThat(en("my father's car", "my father is car")).isNotEqualTo(Grade.CORRECT);
	}

	@Test
	void missingOrWrongDiacriticsIsNear() {
		assertThat(vi("qua tao", "quả táo")).isEqualTo(Grade.NEAR);
		assertThat(vi("quá tảo", "quả táo")).isEqualTo(Grade.NEAR);
	}

	@Test
	void treatsDAsDStroke() {
		assertThat(vi("di", "đi")).isEqualTo(Grade.NEAR);
		assertThat(vi("Duong", "đường")).isEqualTo(Grade.NEAR);
	}

	@Test
	void wrongLetterIsWrongEvenIfOneChar() {
		assertThat(vi("qua cao", "quả táo")).isEqualTo(Grade.WRONG);
		assertThat(vi("xin chàoo", "xin chào")).isEqualTo(Grade.WRONG);
	}

	@Test
	void shortAnswerNeedsExactMatch() {
		assertThat(en("boak", "book")).isEqualTo(Grade.WRONG);
	}

	@Test
	void midLengthAnswerAllowsOneTypo() {
		assertThat(en("aple", "apple")).isEqualTo(Grade.NEAR);
		assertThat(en("aplle", "apple")).isEqualTo(Grade.NEAR);
		assertThat(en("appel", "apple")).isEqualTo(Grade.WRONG);
		assertThat(en("strawbery", "strawberry")).isEqualTo(Grade.NEAR);
		assertThat(en("strawbey", "strawberry")).isEqualTo(Grade.WRONG);
	}

	@Test
	void longAnswerAllowsTwoTypos() {
		assertThat(en("enviromnt", "environment")).isEqualTo(Grade.NEAR);
		assertThat(en("enviromt", "environment")).isEqualTo(Grade.WRONG);
	}

	@Test
	void englishIgnoresVietnameseDiacriticRule() {
		assertThat(en("cafe", "café")).isEqualTo(Grade.WRONG);
	}

	@Test
	void typoLimitByLength() {
		assertThat(Grader.typoLimit(4)).isZero();
		assertThat(Grader.typoLimit(5)).isEqualTo(1);
		assertThat(Grader.typoLimit(10)).isEqualTo(1);
		assertThat(Grader.typoLimit(11)).isEqualTo(2);
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "   ", "?!", ";"})
	void blankInputIsWrong(String typed) {
		assertThat(en(typed, "apple")).isEqualTo(Grade.WRONG);
		assertThat(vi(typed, "táo")).isEqualTo(Grade.WRONG);
	}

	@Test
	void nearVietnameseCarriesDiff() {
		Diff expected = new Diff(
				List.of(new DiffPart("qu", false), new DiffPart("a", true), new DiffPart(" táo", false)),
				List.of(new DiffPart("qu", false), new DiffPart("ả", true), new DiffPart(" táo", false)));
		assertThat(Grader.grade("qua táo", List.of("quả táo"), Lang.VI).diff()).isEqualTo(Optional.of(expected));
	}

	@Test
	void nearEnglishDiffsAgainstClosestAnswer() {
		Diff diff = Grader.grade("bananna", List.of("orange", "banana"), Lang.EN).diff().orElseThrow();
		assertThat(join(diff.answer())).isEqualTo("banana");
		assertThat(diff.typed().stream().filter(DiffPart::changed).map(DiffPart::text).toList())
				.containsExactly("n");
	}

	@Test
	void answerIndexPointsAtClosestRawAnswer() {
		assertThat(Grader.grade("bananna", List.of("Orange", "Banana"), Lang.EN).diff().orElseThrow().answerIndex())
			.isEqualTo(1);
		assertThat(Grader.grade("I'm hapy", List.of("I'm happy", "joyful"), Lang.EN).diff().orElseThrow().answerIndex())
			.isZero();
		assertThat(Grader.grade("qua tao", List.of("trái cây", "Quả táo"), Lang.VI).diff().orElseThrow().answerIndex())
			.isEqualTo(1);
	}

	@Test
	void correctAndWrongHaveNoDiff() {
		assertThat(Grader.grade("apple", List.of("apple"), Lang.EN).diff()).isEmpty();
		assertThat(Grader.grade("zzz", List.of("apple"), Lang.EN).diff()).isEmpty();
	}

	@Test
	void nullOrEmptyAnswersAreWrong() {
		assertThat(Grader.grade(null, List.of("apple"), Lang.EN).grade()).isEqualTo(Grade.WRONG);
		assertThat(Grader.grade("apple", List.of(), Lang.EN).grade()).isEqualTo(Grade.WRONG);
		assertThat(Grader.grade("apple", null, Lang.EN).grade()).isEqualTo(Grade.WRONG);
		assertThat(Grader.grade("apple", List.of("?!", " "), Lang.EN).grade()).isEqualTo(Grade.WRONG);
	}

	@Test
	void tieKeepsFirstNearestAnswer() {
		Diff first = Grader.grade("house", List.of("houses", "mouse"), Lang.EN).diff().orElseThrow();
		assertThat(join(first.answer())).isEqualTo("houses");
		Diff second = Grader.grade("house", List.of("mouse", "houses"), Lang.EN).diff().orElseThrow();
		assertThat(join(second.answer())).isEqualTo("mouse");
	}

	@Test
	void gradeResultRejectsInconsistentDiff() {
		Diff diff = new Diff(List.of(), List.of());
		org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
				() -> new GradeResult(Grade.CORRECT, Optional.of(diff)));
		org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
				() -> new GradeResult(Grade.NEAR, Optional.empty()));
		assertThat(GradeResult.near(diff).grade()).isEqualTo(Grade.NEAR);
		assertThat(GradeResult.correct().diff()).isEmpty();
		assertThat(GradeResult.wrong().grade()).isEqualTo(Grade.WRONG);
	}

	@Test
	void gradesLongContractionHeavyInputQuickly() {
		String typed = "he's i'd ".repeat(22).trim();
		List<String> answers = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			String answer = typed.replaceFirst("i'd", "you'd");
			answers.add(answer.replaceFirst("he's", "she's"));
		}
		for (Lang lang : Lang.values()) {
			assertTimeoutPreemptively(Duration.ofSeconds(1), () -> Grader.grade(typed, answers, lang));
		}
	}

	@Test
	@DisplayName("Điểm phiên theo thang 100, làm tròn")
	void scoresOnHundredPointScaleRounded() {
		assertThat(Grader.sessionScore(List.of(Grade.CORRECT, Grade.NEAR, Grade.WRONG))).isEqualTo(50);
		assertThat(Grader.sessionScore(List.of(Grade.CORRECT, Grade.CORRECT, Grade.WRONG))).isEqualTo(67);
		assertThat(Grader.sessionScore(List.of(Grade.CORRECT, Grade.WRONG, Grade.WRONG))).isEqualTo(33);
		assertThat(Grader.sessionScore(List.of(Grade.CORRECT))).isEqualTo(100);
	}

	@Test
	@DisplayName("Phiên rỗng được 0 điểm")
	void emptySessionScoresZero() {
		assertThat(Grader.sessionScore(List.of())).isZero();
	}

	@Test
	@DisplayName("Mốc .5 làm tròn lên")
	void roundsHalfUp() {
		assertThat(Grader.sessionScore(List.of(Grade.NEAR, Grade.WRONG, Grade.WRONG, Grade.WRONG))).isEqualTo(13);
		assertThat(Grader.sessionScore(List.of(Grade.NEAR))).isEqualTo(50);
	}
}
