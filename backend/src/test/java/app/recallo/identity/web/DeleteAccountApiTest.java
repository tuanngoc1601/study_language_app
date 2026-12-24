package app.recallo.identity.web;

import static app.recallo.identity.IdentityTestSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.AuthUser;
import app.recallo.identity.IdentityTestSupport;
import app.recallo.identity.domain.User;
import app.recallo.identity.persistence.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class DeleteAccountApiTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	UserRepository users;

	@Autowired
	PasswordEncoder encoder;

	@Autowired
	JdbcTemplate jdbc;

	private ResultActions remove(AuthUser user, String body) throws Exception {
		return mvc.perform(delete("/api/v1/me").with(as(user)).contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private int count(String table, UUID userId) {
		return jdbc.queryForObject("select count(*) from " + table + " where user_id = ?", Integer.class, userId);
	}

	private UUID insertDeck(UUID userId, String name) {
		UUID id = UUID.randomUUID();
		jdbc.update("insert into decks (id, user_id, name, created_at, updated_at) values (?, ?, ?, now(), now())", id,
				userId, name);
		return id;
	}

	@Test
	void deletesUserAndAllData() throws Exception {
		AuthUser a = IdentityTestSupport.verifiedUser(users, encoder, "del-a@gmail.com", "matkhau12345");
		AuthUser b = IdentityTestSupport.verifiedUser(users, encoder, "del-b@gmail.com", "matkhau12345");
		UUID deckA = insertDeck(a.id(), "Bộ của A");
		UUID deckB = insertDeck(b.id(), "Bộ của B");
		UUID entryA = UUID.randomUUID();
		jdbc.update("""
				insert into entries (id, user_id, deck_id, en, vi, en_keys, search_text, created_at, updated_at)
				values (?, ?, ?, array['apple'], array['quả táo'], array['apple'], 'apple qua tao', now(), now())
				""", entryA, a.id(), deckA);
		UUID sessionA = UUID.randomUUID();
		jdbc.update("""
				insert into practice_sessions (id, user_id, direction, scope, deck_ids, status, question_count, started_at)
				values (?, ?, 'vi-en', 'all', array[?]::uuid[], 'in_progress', 1, now())
				""", sessionA, a.id(), deckA);
		jdbc.update("""
				insert into practice_sessions (id, user_id, direction, scope, deck_ids, source_session_id, status,
				question_count, started_at)
				values (?, ?, 'vi-en', 'retry', array[?]::uuid[], ?, 'in_progress', 1, now())
				""", UUID.randomUUID(), a.id(), deckA, sessionA);
		jdbc.update("""
				insert into practice_questions (id, session_id, entry_id, position, direction, prompt, answers)
				values (?, ?, ?, 0, 'vi-en', array['quả táo'], array['apple'])
				""", UUID.randomUUID(), sessionA, entryA);
		jdbc.update("""
				insert into auth_tokens (id, user_id, purpose, token_hash, expires_at, created_at)
				values (?, ?, 'reset_password', ?, now() + interval '1 hour', now())
				""", UUID.randomUUID(), a.id(), UUID.randomUUID().toString().getBytes());
		jdbc.update("""
				insert into user_identities (id, user_id, provider, subject, created_at)
				values (?, ?, 'google', 'sub-del-a', now())
				""", UUID.randomUUID(), a.id());

		remove(a, "{\"confirmEmail\":\"del-a@gmail.com\",\"password\":\"matkhau12345\"}")
			.andExpect(status().isNoContent());

		assertThat(users.findById(a.id())).isEmpty();
		for (String table : new String[] { "decks", "entries", "practice_sessions", "auth_tokens", "user_identities" }) {
			assertThat(count(table, a.id())).as(table).isZero();
		}
		assertThat(jdbc.queryForObject("select count(*) from practice_questions where session_id = ?", Integer.class,
				sessionA))
			.isZero();
		assertThat(jdbc.queryForObject("select count(*) from decks where id = ?", Integer.class, deckB)).isEqualTo(1);
		assertThat(users.findById(b.id())).isPresent();
	}

	@Test
	void deleteAcceptsEmailIgnoringCaseAndSpaces() throws Exception {
		AuthUser user = IdentityTestSupport.verifiedUser(users, encoder, "del-case@gmail.com", "matkhau12345");

		remove(user, "{\"confirmEmail\":\" DEL-CASE@Gmail.com \",\"password\":\"matkhau12345\"}")
			.andExpect(status().isNoContent());

		assertThat(users.findById(user.id())).isEmpty();
	}

	@Test
	void rejectsWrongConfirmEmail() throws Exception {
		AuthUser user = IdentityTestSupport.verifiedUser(users, encoder, "del-email@gmail.com", "matkhau12345");

		remove(user, "{\"confirmEmail\":\"khac@gmail.com\",\"password\":\"matkhau12345\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors[0].field").value("confirmEmail"))
			.andExpect(jsonPath("$.errors[0].message").value("Email không khớp"));

		assertThat(users.findById(user.id())).isPresent();
	}

	@Test
	void rejectsWrongPassword() throws Exception {
		AuthUser user = IdentityTestSupport.verifiedUser(users, encoder, "del-pw@gmail.com", "matkhau12345");

		remove(user, "{\"confirmEmail\":\"del-pw@gmail.com\",\"password\":\"sai-mat-khau\"}")
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("WRONG_PASSWORD"));
		remove(user, "{\"confirmEmail\":\"del-pw@gmail.com\"}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("password"))
			.andExpect(jsonPath("$.errors[0].message").value("Vui lòng nhập mật khẩu"));

		assertThat(users.findById(user.id())).isPresent();
	}

	@Test
	void googleOnlyUserDeletesWithEmailOnly() throws Exception {
		Instant now = Instant.now();
		User google = User.register("del-google@gmail.com", null, "Ngọc", now);
		google.markEmailVerified(now);
		users.saveAndFlush(google);
		AuthUser user = new AuthUser(google.getId(), google.getEmail(), google.getDisplayName());

		remove(user, "{\"confirmEmail\":\"del-google@gmail.com\"}").andExpect(status().isNoContent());

		assertThat(users.findById(user.id())).isEmpty();
	}

	@Test
	void passwordChecksShareRateLimit() throws Exception {
		AuthUser user = IdentityTestSupport.verifiedUser(users, encoder, "del-limit@gmail.com", "matkhau12345");
		for (int i = 0; i < 6; i++) {
			mvc.perform(put("/api/v1/me/password").with(as(user))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"currentPassword\":\"sai-mat-khau\",\"newPassword\":\"matkhau-moi-123\"}"))
				.andExpect(status().isForbidden());
		}
		for (int i = 0; i < 4; i++) {
			remove(user, "{\"confirmEmail\":\"del-limit@gmail.com\",\"password\":\"sai-mat-khau\"}")
				.andExpect(status().isForbidden());
		}

		remove(user, "{\"confirmEmail\":\"del-limit@gmail.com\",\"password\":\"matkhau12345\"}")
			.andExpect(status().isTooManyRequests())
			.andExpect(jsonPath("$.code").value("RATE_LIMITED"));

		assertThat(users.findById(user.id())).isPresent();
	}

}
