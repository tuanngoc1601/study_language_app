package app.recallo.practice.web;

import static app.recallo.identity.IdentityTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.AuthUser;
import app.recallo.identity.IdentityTestSupport;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.practice.domain.Direction;
import app.recallo.practice.domain.PracticeSession;
import app.recallo.practice.domain.SessionScope;
import app.recallo.practice.persistence.PracticeSessionRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class PracticeHistoryApiTest {

	private static final Instant T0 = Instant.parse("2026-12-20T10:00:00Z");

	@Autowired
	MockMvc mvc;

	@Autowired
	UserRepository users;

	@Autowired
	PasswordEncoder encoder;

	@Autowired
	PracticeSessionRepository sessions;

	private AuthUser newUser() {
		return IdentityTestSupport.verifiedUser(users, encoder, UUID.randomUUID() + "@gmail.com", "Matkhau123");
	}

	private PracticeSession session(AuthUser user, Instant startedAt, int answered, Integer score, List<UUID> deckIds) {
		PracticeSession s = PracticeSession.create(user.id(), Direction.VI_EN, SessionScope.ALL, deckIds, null, 3,
				startedAt);
		for (int i = 0; i < answered; i++) {
			s.recordAnswered();
		}
		if (score != null) {
			s.finish(score, startedAt.plusSeconds(300));
		}
		return sessions.saveAndFlush(s);
	}

	@Test
	void listsOnlyFinishedAnsweredSessions() throws Exception {
		AuthUser a = newUser();
		PracticeSession counted = session(a, T0, 2, 80, List.of());
		session(a, T0.plusSeconds(10), 0, 0, List.of());
		session(a, T0.plusSeconds(20), 1, null, List.of());

		mvc.perform(get("/api/v1/practice-sessions").with(as(a)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items.length()").value(1))
			.andExpect(jsonPath("$.items[0].id").value(counted.getId().toString()))
			.andExpect(jsonPath("$.items[0].score").value(80))
			.andExpect(jsonPath("$.items[0].answeredCount").value(2))
			.andExpect(jsonPath("$.items[0].questionCount").value(3))
			.andExpect(jsonPath("$.items[0].direction").value("vi-en"))
			.andExpect(jsonPath("$.items[0].scope").value("all"))
			.andExpect(jsonPath("$.totalItems").value(1));
	}

	@Test
	void ordersNewestFirstAndPages() throws Exception {
		AuthUser a = newUser();
		PracticeSession oldest = session(a, T0, 1, 50, List.of());
		PracticeSession middle = session(a, T0.plusSeconds(60), 1, 60, List.of());
		PracticeSession newest = session(a, T0.plusSeconds(120), 1, 70, List.of());

		mvc.perform(get("/api/v1/practice-sessions").param("size", "2").with(as(a)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items.length()").value(2))
			.andExpect(jsonPath("$.items[0].id").value(newest.getId().toString()))
			.andExpect(jsonPath("$.items[1].id").value(middle.getId().toString()))
			.andExpect(jsonPath("$.page").value(0))
			.andExpect(jsonPath("$.size").value(2))
			.andExpect(jsonPath("$.totalItems").value(3))
			.andExpect(jsonPath("$.totalPages").value(2));
		mvc.perform(get("/api/v1/practice-sessions").param("size", "2").param("page", "1").with(as(a)))
			.andExpect(jsonPath("$.items.length()").value(1))
			.andExpect(jsonPath("$.items[0].id").value(oldest.getId().toString()));
	}

	@Test
	void rejectsInvalidPaging() throws Exception {
		AuthUser a = newUser();
		mvc.perform(get("/api/v1/practice-sessions").param("page", "-1").with(as(a)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("page"));
		mvc.perform(get("/api/v1/practice-sessions").param("size", "0").with(as(a)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("size"));
		mvc.perform(get("/api/v1/practice-sessions").param("size", "101").with(as(a)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("size"));
	}

	@Test
	void doesNotListOtherUsersSessions() throws Exception {
		AuthUser a = newUser();
		AuthUser b = newUser();
		session(b, T0, 2, 90, List.of());

		mvc.perform(get("/api/v1/practice-sessions").with(as(a)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items.length()").value(0))
			.andExpect(jsonPath("$.totalItems").value(0));
	}

	@Test
	void sessionStateIncludesTimestamps() throws Exception {
		AuthUser a = newUser();
		UUID deckId = UUID.randomUUID();
		PracticeSession done = session(a, T0, 2, 80, List.of(deckId));
		PracticeSession running = session(a, T0.plusSeconds(10), 1, null, List.of());

		mvc.perform(get("/api/v1/practice-sessions/" + done.getId()).with(as(a)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.deckIds[0]").value(deckId.toString()))
			.andExpect(jsonPath("$.startedAt").value("2026-12-20T10:00:00Z"))
			.andExpect(jsonPath("$.finishedAt").value("2026-12-20T10:05:00Z"));
		mvc.perform(get("/api/v1/practice-sessions/" + running.getId()).with(as(a)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.deckIds.length()").value(0))
			.andExpect(jsonPath("$.finishedAt").doesNotExist());
	}

}
