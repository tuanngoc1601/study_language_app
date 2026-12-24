package app.recallo.stats.web;

import static app.recallo.identity.IdentityTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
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
import app.recallo.shared.Grade;
import app.recallo.vocabulary.domain.Deck;
import app.recallo.vocabulary.domain.Entry;
import app.recallo.vocabulary.persistence.DeckRepository;
import app.recallo.vocabulary.persistence.EntryRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Import({ TestcontainersConfig.class, OverviewTodayZoneApiTest.ClockConfig.class })
class OverviewTodayZoneApiTest {

	/** 2026-12-23T17:30:00Z = 00:30 ngày 24/12 giờ Việt Nam nhưng vẫn là 23/12 theo UTC. */
	private static final Instant NOW = Instant.parse("2026-12-23T17:30:00Z");

	@TestConfiguration(proxyBeanMethods = false)
	static class ClockConfig {

		@Bean
		@Primary
		Clock fixedClock() {
			return Clock.fixed(NOW, ZoneOffset.UTC);
		}

	}

	@Autowired
	MockMvc mvc;

	@Autowired
	UserRepository users;

	@Autowired
	PasswordEncoder encoder;

	@Autowired
	PracticeSessionRepository sessions;

	@Autowired
	DeckRepository decks;

	@Autowired
	EntryRepository entries;

	private AuthUser newUser() {
		return IdentityTestSupport.verifiedUser(users, encoder, UUID.randomUUID() + "@gmail.com", "Matkhau123");
	}

	private PracticeSession session(AuthUser user, Instant startedAt, int score) {
		PracticeSession s = PracticeSession.create(user.id(), Direction.VI_EN, SessionScope.ALL, List.of(), null, 3,
				startedAt);
		s.recordAnswered();
		s.finish(score, startedAt.plusSeconds(300));
		return sessions.saveAndFlush(s);
	}

	private void entries(AuthUser user, int plain, int hard) {
		Deck deck = decks.saveAndFlush(Deck.create(user.id(), "Bộ " + UUID.randomUUID(), "", NOW));
		for (int i = 0; i < plain + hard; i++) {
			Entry e = Entry.create(user.id(), deck.getId(), List.of("word" + i), List.of("từ" + i), "", NOW);
			if (i < hard) {
				e.recordGrade(Grade.WRONG, NOW);
			}
			entries.saveAndFlush(e);
		}
	}

	@Test
	void computesTodayInTheUsersTimeZone() throws Exception {
		AuthUser a = newUser();
		// 22/12 23:30 giờ VN, nhưng vẫn là 22/12 theo UTC
		session(a, Instant.parse("2026-12-22T16:30:00Z"), 70);

		// VN: hôm nay 24/12, không có phiên ngày 24 hay 23 -> chuỗi 0
		mvc.perform(get("/api/v1/stats/overview").param("timeZone", "Asia/Ho_Chi_Minh").with(as(a)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.streakDays").value(0));
		// UTC: hôm nay 23/12, hôm qua 22/12 có phiên -> chuỗi 1
		mvc.perform(get("/api/v1/stats/overview").param("timeZone", "UTC").with(as(a)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.streakDays").value(1));
	}

}
