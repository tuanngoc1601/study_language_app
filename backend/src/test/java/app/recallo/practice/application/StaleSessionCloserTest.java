package app.recallo.practice.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.AuthUser;
import app.recallo.identity.IdentityTestSupport;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.practice.domain.PracticeSession;
import app.recallo.practice.domain.SessionStatus;
import app.recallo.practice.persistence.PracticeSessionRepository;
import app.recallo.practice.web.PracticeDtos.CreateSessionRequest;
import app.recallo.practice.web.PracticeDtos.SessionState;
import app.recallo.vocabulary.domain.Deck;
import app.recallo.vocabulary.domain.Entry;
import app.recallo.vocabulary.persistence.DeckRepository;
import app.recallo.vocabulary.persistence.EntryRepository;

@SpringBootTest
@Import(TestcontainersConfig.class)
class StaleSessionCloserTest {

	@Autowired
	StaleSessionCloser closer;

	@Autowired
	PracticeService practice;

	@Autowired
	PracticeSessionRepository sessions;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	UserRepository users;

	@Autowired
	PasswordEncoder encoder;

	@Autowired
	DeckRepository decks;

	@Autowired
	EntryRepository entries;

	/** Tạo phiên một câu cho người dùng mới; nếu answered thì trả lời đúng. */
	private UUID newSession(boolean answered, Duration age) {
		AuthUser user = IdentityTestSupport.verifiedUser(users, encoder, UUID.randomUUID() + "@gmail.com", "Matkhau123");
		Deck deck = decks.saveAndFlush(Deck.create(user.id(), "Bộ " + UUID.randomUUID(), "", Instant.now()));
		entries.saveAndFlush(Entry.create(user.id(), deck.getId(), List.of("apple"), List.of("quả táo"), "", Instant.now()));
		SessionState state = practice.create(user.id(),
				new CreateSessionRequest(List.of(deck.getId()), "all", "vi-en", null, "Asia/Ho_Chi_Minh", null));
		if (answered) {
			practice.answer(user.id(), state.id(), state.current().id(), "apple");
		}
		jdbc.update("update practice_sessions set started_at = ? where id = ?",
				java.sql.Timestamp.from(Instant.now().minus(age)), state.id());
		return state.id();
	}

	@Test
	void closesSessionsOlderThanOneDay() {
		UUID stale = newSession(true, Duration.ofHours(25));
		assertThat(closer.closeStale()).isGreaterThanOrEqualTo(1);
		PracticeSession session = sessions.findById(stale).orElseThrow();
		assertThat(session.getStatus()).isEqualTo(SessionStatus.FINISHED);
		assertThat(session.getScore()).isEqualTo(100);
		assertThat(session.getFinishedAt()).isNotNull();
	}

	@Test
	void keepsRecentAndFinishedSessions() {
		UUID recent = newSession(true, Duration.ofHours(23));
		UUID finished = newSession(true, Duration.ofHours(30));
		jdbc.update("update practice_sessions set status = 'finished', score = 42 where id = ?", finished);
		closer.closeStale();
		assertThat(sessions.findById(recent).orElseThrow().getStatus()).isEqualTo(SessionStatus.IN_PROGRESS);
		PracticeSession done = sessions.findById(finished).orElseThrow();
		assertThat(done.getScore()).isEqualTo(42);
		assertThat(done.getFinishedAt()).isNull();
	}

}
