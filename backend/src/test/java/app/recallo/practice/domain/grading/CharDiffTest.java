package app.recallo.practice.domain.grading;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CharDiffTest {

	private static String join(List<DiffPart> parts) {
		StringBuilder sb = new StringBuilder();
		parts.forEach(p -> sb.append(p.text()));
		return sb.toString();
	}

	private static List<String> changed(List<DiffPart> parts) {
		return parts.stream().filter(DiffPart::changed).map(DiffPart::text).toList();
	}

	private static boolean hasLoneSurrogate(String text) {
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (Character.isHighSurrogate(c) && i + 1 < text.length() && Character.isLowSurrogate(text.charAt(i + 1))) {
				i++;
			} else if (Character.isSurrogate(c)) {
				return true;
			}
		}
		return false;
	}

	@Test
	@DisplayName("Tính khoảng cách Levenshtein")
	void computesLevenshteinDistance() {
		assertThat(CharDiff.levenshtein("kitten", "sitting")).isEqualTo(3);
		assertThat(CharDiff.levenshtein("", "abc")).isEqualTo(3);
	}

	@Test
	@DisplayName("Đếm theo code point, không theo char")
	void countsCodePointsNotChars() {
		assertThat(CharDiff.levenshtein("😀", "😁")).isEqualTo(1);
		assertThat(CharDiff.levenshtein("a😀", "a")).isEqualTo(1);
	}

	@ParameterizedTest
	@CsvSource({"kitten,sitting", "apple,aple", "environment,enviromnt", "abc,xyz", "'',abcd"})
	@DisplayName("Levenshtein có ngưỡng khớp bản đầy đủ")
	void boundedLevenshteinMatchesFullUpToLimit(String a, String b) {
		for (int max = 0; max <= 2; max++) {
			assertThat(CharDiff.levenshtein(a, b, max))
					.isEqualTo(Math.min(CharDiff.levenshtein(a, b), max + 1));
		}
	}

	@Test
	@DisplayName("Chỉ đánh dấu ký tự tiếng Việt khác")
	void marksOnlyChangedVietnameseChar() {
		Diff diff = CharDiff.diff("qua táo", "quả táo");
		assertThat(diff.typed()).containsExactly(
				new DiffPart("qu", false), new DiffPart("a", true), new DiffPart(" táo", false));
		assertThat(diff.answer()).containsExactly(
				new DiffPart("qu", false), new DiffPart("ả", true), new DiffPart(" táo", false));
	}

	@Test
	@DisplayName("Đánh dấu ký tự chèn thừa")
	void marksInsertedChar() {
		Diff diff = CharDiff.diff("bananna", "banana");
		assertThat(join(diff.answer())).isEqualTo("banana");
		assertThat(join(diff.typed())).isEqualTo("bananna");
		assertThat(changed(diff.typed())).containsExactly("n");
	}

	@Test
	@DisplayName("Giữ nguyên cặp surrogate")
	void keepsSurrogatePairsWhole() {
		Diff diff = CharDiff.diff("cafe 😀", "café 😀");
		assertThat(join(diff.typed())).isEqualTo("cafe 😀");
		assertThat(join(diff.answer())).isEqualTo("café 😀");
		assertThat(changed(diff.answer())).containsExactly("é");
		java.util.stream.Stream.concat(diff.typed().stream(), diff.answer().stream())
				.forEach(p -> assertThat(hasLoneSurrogate(p.text())).isFalse());
	}
}
