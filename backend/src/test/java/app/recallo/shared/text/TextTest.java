package app.recallo.shared.text;

import static org.assertj.core.api.Assertions.assertThat;

import java.text.Normalizer;
import java.util.List;
import org.junit.jupiter.api.Test;

class TextTest {

	private static String nfd(String s) {
		return Normalizer.normalize(s, Normalizer.Form.NFD);
	}

	private static String nfc(String s) {
		return Normalizer.normalize(s, Normalizer.Form.NFC);
	}

	@Test
	void ignoresCasePunctuationAndExtraSpaces() {
		assertThat(Text.normalize("  Hello,   World!? ")).isEqualTo("hello world");
		assertThat(Text.normalize("well-known")).isEqualTo("well known");
		assertThat(Text.normalize("9 a.m.")).isEqualTo("9 am");
	}

	@Test
	void keepsInnerApostrophesDropsOuterQuotesAndStraightensCurlyOnes() {
		assertThat(Text.normalize("‘It’s’ o’clock")).isEqualTo("it's o'clock");
		assertThat(Text.normalize("“dogs’”")).isEqualTo("dogs");
	}

	@Test
	void normalizesUnicodeToNfc() {
		assertThat(Text.normalize(nfd("quả táo"))).isEqualTo(nfc("quả táo"));
	}

	@Test
	void stripsVietnameseDiacriticsIncludingD() {
		assertThat(Text.stripDiacritics("Đường đi khó")).isEqualTo("Duong di kho");
	}

	@Test
	void foldsTextForSearch() {
		assertThat(Text.fold("QUẢ Táo")).isEqualTo("qua tao");
	}

	@Test
	void splitsAnswersOnSemicolons() {
		assertThat(Text.splitAnswers(" big;  large ;; ")).containsExactly("big", "large");
		assertThat(Text.splitAnswers("a  b ; c")).containsExactly("a b", "c");
	}

	@Test
	void punctuationOnlyIsNotAnAnswer() {
		assertThat(Text.hasAnswer(List.of("?!", " "))).isFalse();
		assertThat(Text.hasAnswer(List.of("?!", "ok"))).isTrue();
	}

	@Test
	void cleansAnswers() {
		assertThat(Text.cleanAnswers(List.of(" Big  dog ", "big dog!", nfd("quả;táo"), "")))
				.containsExactly("Big dog", nfc("quả,táo"));
	}

	@Test
	void handlesNullSafely() {
		assertThat(Text.normalize(null)).isEmpty();
		assertThat(Text.cleanAnswers(null)).isEmpty();
		assertThat(Text.splitAnswers(null)).isEmpty();
		assertThat(Text.hasAnswer(null)).isFalse();
	}
}
