package app.recallo.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EmailsTest {

	@Test
	void trimsWhitespaceAndLowercases() {
		assertThat(Emails.normalize("  Ngoc@Gmail.COM ")).isEqualTo("ngoc@gmail.com");
	}

	@Test
	void nullBecomesEmptyString() {
		assertThat(Emails.normalize(null)).isEmpty();
	}

}
