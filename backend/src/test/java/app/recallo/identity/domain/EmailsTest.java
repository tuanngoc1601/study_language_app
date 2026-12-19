package app.recallo.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EmailsTest {

	@Test
	void bo_khoang_trang_va_chu_hoa() {
		assertThat(Emails.normalize("  Ngoc@Gmail.COM ")).isEqualTo("ngoc@gmail.com");
	}

	@Test
	void null_thanh_chuoi_rong() {
		assertThat(Emails.normalize(null)).isEmpty();
	}

}
