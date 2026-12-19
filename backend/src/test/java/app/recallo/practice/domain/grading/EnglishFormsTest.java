package app.recallo.practice.domain.grading;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class EnglishFormsTest {

	@Test
	void keepsOriginalFormFirst() {
		assertThat(EnglishForms.of("he's tall").getFirst()).isEqualTo("he's tall");
	}

	@Test
	void expandsNotContractions() {
		assertThat(EnglishForms.of("can't")).contains("can not");
		assertThat(EnglishForms.of("cannot")).contains("can not");
		assertThat(EnglishForms.of("won't")).contains("will not");
		assertThat(EnglishForms.of("shan't")).contains("shall not");
		assertThat(EnglishForms.of("don't")).contains("do not");
	}

	@Test
	void leavesAintUnexpanded() {
		assertThat(EnglishForms.of("ain't")).isEqualTo(List.of("ain't"));
	}

	@Test
	void expandsSubjectS() {
		assertThat(EnglishForms.of("he's gone")).contains("he is gone", "he has gone");
	}

	@Test
	void doesNotExpandPossessiveS() {
		assertThat(EnglishForms.of("my father's car")).isEqualTo(List.of("my father's car"));
	}

	@Test
	void expandsD() {
		assertThat(EnglishForms.of("i'd go")).contains("i had go", "i would go");
	}

	@Test
	void capsFormsAtSixtyFour() {
		assertThat(EnglishForms.of("he's i'd ".repeat(7).trim())).hasSize(64);
	}

	@Test
	void returnsSingleFormWithoutContractions() {
		assertThat(EnglishForms.of("apple")).isEqualTo(List.of("apple"));
	}
}
