package app.recallo.practice.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.AuthUser;
import app.recallo.identity.IdentityTestSupport;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.practice.PracticeApi;
import app.recallo.practice.PracticeApi.FinishedSession;
import app.recallo.practice.domain.Direction;
import app.recallo.practice.domain.PracticeSession;
import app.recallo.practice.domain.SessionScope;
import app.recallo.practice.persistence.PracticeSessionRepository;

@SpringBootTest
@Import(TestcontainersConfig.class)
class PracticeStatsTest {

	private static final Instant T0 = Instant.parse("2026-12-20T10:00:00Z");

	private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

	@Autowired
	PracticeApi api;

	@Autowired
	PracticeSessionRepository sessions;

	@Autowired
	UserRepository users;

	@Autowired
	PasswordEncoder encoder;

	private AuthUser newUser() {
		return IdentityTestSupport.verifiedUser(users, encoder, UUID.randomUUID() + "@gmail.com", "Matkhau123");
	}

	private PracticeSession session(AuthUser user, Instant startedAt, int answered, Integer score) {
		PracticeSession s = PracticeSession.create(user.id(), Direction.VI_EN, SessionScope.ALL, List.of(), null, 3,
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
	void recentFinishedIsNewestFirstAndLimited() {
		AuthUser user = newUser();
		for (int i = 0; i < 9; i++) {
			session(user, T0.plusSeconds(60L * i), 1, 10 + i);
		}
		List<FinishedSession> recent = api.recentFinished(user.id(), 7);
		assertThat(recent).hasSize(7);
		assertThat(recent.stream().map(FinishedSession::score).toList()).containsExactly(18, 17, 16, 15, 14, 13, 12);
		assertThat(recent.get(0).startedAt()).isEqualTo(T0.plusSeconds(480));
	}

	@Test
	void ignoresUncountedSessions() {
		AuthUser user = newUser();
		PracticeSession counted = session(user, T0, 2, 80);
		session(user, T0.plusSeconds(10), 1, null);
		session(user, T0.plus(Duration.ofDays(3)), 0, 0);
		session(user, T0.plus(Duration.ofDays(5)), 0, null);
		assertThat(api.recentFinished(user.id(), 7)).extracting(FinishedSession::id).containsExactly(counted.getId());
		assertThat(api.practiceDays(user.id(), VN)).containsExactly(LocalDate.of(2026, 12, 20));
	}

	@Test
	void practiceDaysUseUserZone() {
		AuthUser user = newUser();
		session(user, Instant.parse("2026-12-23T17:30:00Z"), 1, 90);
		assertThat(api.practiceDays(user.id(), VN)).containsExactly(LocalDate.of(2026, 12, 24));
		assertThat(api.practiceDays(user.id(), ZoneId.of("UTC"))).containsExactly(LocalDate.of(2026, 12, 23));
	}

	@Test
	void practiceDaysAreDistinctAndDescending() {
		AuthUser user = newUser();
		session(user, Instant.parse("2026-12-21T03:00:00Z"), 1, 50);
		session(user, Instant.parse("2026-12-22T03:00:00Z"), 1, 60);
		session(user, Instant.parse("2026-12-22T08:00:00Z"), 1, 70);
		assertThat(api.practiceDays(user.id(), VN)).containsExactly(LocalDate.of(2026, 12, 22),
				LocalDate.of(2026, 12, 21));
	}

	@Test
	void doesNotSeeOtherUsersSessions() {
		AuthUser a = newUser();
		AuthUser b = newUser();
		session(b, T0, 1, 99);
		assertThat(api.recentFinished(a.id(), 7)).isEmpty();
		assertThat(api.practiceDays(a.id(), VN)).isEmpty();
		assertThat(api.recentFinished(b.id(), 7)).hasSize(1);
	}

}
