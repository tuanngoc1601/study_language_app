package app.recallo.identity.application;

import static app.recallo.identity.domain.TokenPurpose.RESET_PASSWORD;
import static app.recallo.identity.domain.TokenPurpose.VERIFY_EMAIL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.domain.User;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.shared.web.ApiException;

@SpringBootTest
@Import({ TestcontainersConfig.class, TokenServiceTest.ClockConfig.class })
class TokenServiceTest {

	private static final Instant START = Instant.parse("2026-12-19T10:00:00Z");

	static class MutableClock extends Clock {

		private volatile Instant now = START;

		void set(Instant instant) {
			this.now = instant;
		}

		void advance(Duration d) {
			this.now = now.plus(d);
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return now;
		}

	}

	@TestConfiguration(proxyBeanMethods = false)
	static class ClockConfig {

		@Bean
		@Primary
		MutableClock mutableClock() {
			return new MutableClock();
		}

	}

	@Autowired
	TokenService tokens;

	@Autowired
	MutableClock clock;

	@Autowired
	UserRepository users;

	@Autowired
	JdbcTemplate jdbc;

	UUID uid;

	@BeforeEach
	void setUp() {
		clock.set(START);
		uid = users.save(User.register(UUID.randomUUID() + "@test.com", null, "Ngọc", START)).getId();
	}

	@Test
	void token_dung_mot_lan() {
		var t = tokens.issue(uid, VERIFY_EMAIL);

		assertThat(tokens.consume(t, VERIFY_EMAIL)).isEqualTo(uid);
		assertThatThrownBy(() -> tokens.consume(t, VERIFY_EMAIL))
				.hasFieldOrPropertyWithValue("code", "TOKEN_INVALID");
	}

	@Test
	void token_la_base64url_32_byte_khong_padding() {
		var t = tokens.issue(uid, VERIFY_EMAIL);

		assertThat(t).doesNotContain("=", "+", "/");
		assertThat(Base64.getUrlDecoder().decode(t)).hasSize(32);
	}

	@Test
	void xac_minh_het_han_sau_24_gio() {
		var ok = tokens.issue(uid, VERIFY_EMAIL);
		clock.advance(Duration.ofHours(23).plusMinutes(59));
		assertThat(tokens.consume(ok, VERIFY_EMAIL)).isEqualTo(uid);

		clock.set(START);
		var late = tokens.issue(uid, VERIFY_EMAIL);
		clock.advance(Duration.ofHours(24).plusSeconds(1));
		assertThatThrownBy(() -> tokens.consume(late, VERIFY_EMAIL))
				.hasFieldOrPropertyWithValue("code", "TOKEN_INVALID");
	}

	@Test
	void dung_luc_het_han_la_het_han_va_truoc_1_giay_con_hieu_luc() {
		var t = tokens.issue(uid, VERIFY_EMAIL);
		clock.advance(Duration.ofHours(24).minusSeconds(1));
		assertThat(tokens.consume(t, VERIFY_EMAIL)).isEqualTo(uid);

		clock.set(START);
		var t2 = tokens.issue(uid, VERIFY_EMAIL);
		clock.advance(Duration.ofHours(24));
		assertThatThrownBy(() -> tokens.consume(t2, VERIFY_EMAIL))
				.hasFieldOrPropertyWithValue("code", "TOKEN_INVALID");
	}

	@Test
	void dat_lai_mat_khau_het_han_sau_1_gio() {
		var ok = tokens.issue(uid, RESET_PASSWORD);
		clock.advance(Duration.ofMinutes(59));
		assertThat(tokens.consume(ok, RESET_PASSWORD)).isEqualTo(uid);

		clock.set(START);
		var late = tokens.issue(uid, RESET_PASSWORD);
		clock.advance(Duration.ofHours(1).plusSeconds(1));
		assertThatThrownBy(() -> tokens.consume(late, RESET_PASSWORD))
				.hasFieldOrPropertyWithValue("code", "TOKEN_INVALID");
	}

	@Test
	void sai_muc_dich_bi_tu_choi() {
		var t = tokens.issue(uid, VERIFY_EMAIL);

		assertThatThrownBy(() -> tokens.consume(t, RESET_PASSWORD))
				.hasFieldOrPropertyWithValue("code", "TOKEN_INVALID");
		// dùng sai mục đích không làm token mất hiệu lực
		assertThat(tokens.consume(t, VERIFY_EMAIL)).isEqualTo(uid);
	}

	@Test
	void phat_token_moi_vo_hieu_token_cu() {
		var old = tokens.issue(uid, RESET_PASSWORD);
		var fresh = tokens.issue(uid, RESET_PASSWORD);

		assertThatThrownBy(() -> tokens.consume(old, RESET_PASSWORD))
				.hasFieldOrPropertyWithValue("code", "TOKEN_INVALID");
		assertThat(tokens.consume(fresh, RESET_PASSWORD)).isEqualTo(uid);
	}

	@Test
	void phat_token_khong_anh_huong_muc_dich_khac() {
		var verify = tokens.issue(uid, VERIFY_EMAIL);
		tokens.issue(uid, RESET_PASSWORD);

		assertThat(tokens.consume(verify, VERIFY_EMAIL)).isEqualTo(uid);
	}

	@Test
	void db_khong_luu_token_goc() {
		var t = tokens.issue(uid, VERIFY_EMAIL);

		byte[] stored = jdbc.queryForObject("select token_hash from auth_tokens where user_id = ?", byte[].class, uid);

		assertThat(stored).hasSize(32).isNotEqualTo(Base64.getUrlDecoder().decode(t));
	}

	@Test
	void chuoi_rac_hoac_rong_bao_token_invalid() {
		for (String bad : new String[] { "", "abc", "   ", "!!!@@@", null }) {
			assertThatThrownBy(() -> tokens.consume(bad, VERIFY_EMAIL))
					.as(String.valueOf(bad)).hasFieldOrPropertyWithValue("code", "TOKEN_INVALID");
		}
	}

	@Test
	void hai_luong_dong_thoi_chi_mot_luong_dung_duoc_token() throws Exception {
		var t = tokens.issue(uid, RESET_PASSWORD);
		var start = new CountDownLatch(1);
		var pool = Executors.newFixedThreadPool(2);
		try {
			List<Future<Object>> results = new ArrayList<>();
			for (int i = 0; i < 2; i++) {
				results.add(pool.submit(() -> {
					start.await();
					try {
						return tokens.consume(t, RESET_PASSWORD);
					}
					catch (ApiException ex) {
						return ex;
					}
				}));
			}
			start.countDown();
			List<Object> outcomes = new ArrayList<>();
			for (Future<Object> f : results) {
				outcomes.add(f.get(30, TimeUnit.SECONDS));
			}
			assertThat(outcomes).filteredOn(o -> o instanceof UUID).containsExactly(uid);
			assertThat(outcomes).filteredOn(o -> o instanceof ApiException).hasSize(1)
					.allSatisfy(o -> assertThat(((ApiException) o).code()).isEqualTo("TOKEN_INVALID"));
		}
		finally {
			pool.shutdownNow();
		}
	}

}
