package app.recallo.identity.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.domain.AuthToken;
import app.recallo.identity.domain.TokenPurpose;
import app.recallo.identity.domain.User;
import app.recallo.identity.domain.UserIdentity;

@SpringBootTest
@Import(TestcontainersConfig.class)
@Transactional
class IdentitySchemaTest {

	private static final Instant NOW = Instant.parse("2026-12-19T10:00:00Z");

	@Autowired
	UserRepository users;

	@Autowired
	UserIdentityRepository identities;

	@Autowired
	AuthTokenRepository tokens;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void luu_va_tim_user_theo_email() {
		users.save(User.register("ngoc@gmail.com", "{bcrypt}x", "Ngọc", NOW));

		assertThat(users.findByEmail("ngoc@gmail.com")).get()
				.extracting(User::isEmailVerified).isEqualTo(false);
	}

	@Test
	void email_trung_bi_chan_boi_db() {
		users.saveAndFlush(User.register("a@b.com", null, "A", NOW));

		assertThatThrownBy(() -> users.saveAndFlush(User.register("A@B.com", null, "A2", NOW)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void luu_va_tim_danh_tinh_google() {
		User user = users.saveAndFlush(User.register("g@b.com", null, "G", NOW));
		identities.saveAndFlush(UserIdentity.create(user.getId(), "google", "sub-1", NOW));

		assertThat(identities.findByProviderAndSubject("google", "sub-1")).isPresent();
		assertThat(identities.findByUserId(user.getId())).hasSize(1);
	}

	@Test
	void invalidate_active_chi_danh_dau_token_cung_muc_dich() {
		User user = users.saveAndFlush(User.register("t@b.com", null, "T", NOW));
		Instant exp = NOW.plus(1, ChronoUnit.HOURS);
		AuthToken v1 = tokens.save(AuthToken.issue(user.getId(), TokenPurpose.VERIFY_EMAIL, new byte[] { 1 }, exp, NOW));
		AuthToken v2 = tokens.save(AuthToken.issue(user.getId(), TokenPurpose.VERIFY_EMAIL, new byte[] { 2 }, exp, NOW));
		AuthToken r = tokens.save(AuthToken.issue(user.getId(), TokenPurpose.RESET_PASSWORD, new byte[] { 3 }, exp, NOW));
		tokens.flush();

		int n = tokens.invalidateActive(user.getId(), TokenPurpose.VERIFY_EMAIL, NOW);

		assertThat(n).isEqualTo(2);
		UUID rid = r.getId();
		assertThat(jdbc.queryForObject("select used_at is null from auth_tokens where id = ?", Boolean.class, rid)).isTrue();
		assertThat(jdbc.queryForObject("select used_at is not null from auth_tokens where id = ?", Boolean.class, v1.getId())).isTrue();
		assertThat(jdbc.queryForObject("select used_at is not null from auth_tokens where id = ?", Boolean.class, v2.getId())).isTrue();
		assertThat(tokens.findByTokenHash(new byte[] { 3 })).isPresent();
	}

	@Test
	void bang_spring_session_ton_tai() {
		assertThat(jdbc.queryForObject(
				"select count(*) from information_schema.tables where table_name in ('spring_session','spring_session_attributes')",
				Integer.class)).isEqualTo(2);
	}

}
