package app.recallo.practice.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.domain.User;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.practice.domain.Direction;
import app.recallo.practice.domain.PracticeQuestion;
import app.recallo.practice.domain.PracticeSession;
import app.recallo.practice.domain.SessionScope;
import app.recallo.practice.domain.SessionStatus;
import app.recallo.shared.Grade;
import app.recallo.vocabulary.domain.Deck;
import app.recallo.vocabulary.domain.Entry;
import app.recallo.vocabulary.persistence.DeckRepository;
import app.recallo.vocabulary.persistence.EntryRepository;

@SpringBootTest
@Import(TestcontainersConfig.class)
@Transactional
class PracticeSchemaTest {

	private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");

	@Autowired
	UserRepository users;

	@Autowired
	DeckRepository decks;

	@Autowired
	EntryRepository entries;

	@Autowired
	PracticeSessionRepository sessions;

	@Autowired
	PracticeQuestionRepository questions;

	@Autowired
	JdbcTemplate jdbc;

	private UUID newUser(String email) {
		return users.saveAndFlush(User.register(email, "{bcrypt}x", "Ngọc", NOW)).getId();
	}

	private Entry newEntry(UUID userId, UUID deckId) {
		return entries.saveAndFlush(Entry.create(userId, deckId, List.of("big", "large"), List.of("to"), "", NOW));
	}

	private PracticeSession newSession(UUID userId, UUID deckId, int count) {
		return sessions.saveAndFlush(
				PracticeSession.create(userId, Direction.MIX, SessionScope.ALL, List.of(deckId), null, count, NOW));
	}

	@Test
	void savesSessionAndQuestionsWithArrays() {
		UUID userId = newUser("p1@gmail.com");
		Deck deck = decks.saveAndFlush(Deck.create(userId, "IELTS", "", NOW));
		Entry e1 = newEntry(userId, deck.getId());
		Entry e2 = newEntry(userId, deck.getId());
		PracticeSession session = newSession(userId, deck.getId(), 2);
		questions.saveAndFlush(PracticeQuestion.create(session.getId(), e1.getId(), 0, Direction.VI_EN,
				List.of("to", "lớn"), List.of("big", "large")));
		questions.saveAndFlush(PracticeQuestion.create(session.getId(), e2.getId(), 1, Direction.EN_VI,
				List.of("big"), List.of("to")));

		PracticeSession loaded = sessions.findByIdAndUserId(session.getId(), userId).orElseThrow();
		assertThat(loaded.getDirection()).isEqualTo(Direction.MIX);
		assertThat(loaded.getScope()).isEqualTo(SessionScope.ALL);
		assertThat(loaded.getStatus()).isEqualTo(SessionStatus.IN_PROGRESS);
		assertThat(loaded.getDeckIds()).containsExactly(deck.getId());
		assertThat(loaded.getQuestionCount()).isEqualTo(2);
		assertThat(sessions.findByIdAndUserId(session.getId(), UUID.randomUUID())).isEmpty();

		List<PracticeQuestion> all = questions.findBySessionIdOrderByPosition(session.getId());
		assertThat(all).hasSize(2);
		assertThat(all.get(0).getPrompt()).containsExactly("to", "lớn");
		assertThat(all.get(0).getAnswers()).containsExactly("big", "large");
		assertThat(all.get(1).getDirection()).isEqualTo(Direction.EN_VI);
		assertThat(all.get(1).getAttempts()).isZero();
		assertThat(all.get(1).isAwaitingNext()).isFalse();
	}

	@Test
	void storesGradesAsLowercaseCodes() {
		UUID userId = newUser("p2@gmail.com");
		Deck deck = decks.saveAndFlush(Deck.create(userId, "A", "", NOW));
		Entry entry = newEntry(userId, deck.getId());
		PracticeSession session = newSession(userId, deck.getId(), 1);
		PracticeQuestion question = PracticeQuestion.create(session.getId(), entry.getId(), 0, Direction.VI_EN,
				List.of("to"), List.of("big"));
		question.answer("small");
		questions.saveAndFlush(question);

		assertThat(jdbc.queryForObject("select first_grade from practice_questions where id = ?", String.class,
				question.getId())).isEqualTo("wrong");
		assertThat(jdbc.queryForObject("select direction from practice_sessions where id = ?", String.class,
				session.getId())).isEqualTo("mix");
		assertThat(jdbc.queryForObject("select status from practice_sessions where id = ?", String.class,
				session.getId())).isEqualTo("in_progress");
	}

	@Test
	void currentQuestionIsLowestQueueOrder() {
		UUID userId = newUser("p3@gmail.com");
		Deck deck = decks.saveAndFlush(Deck.create(userId, "A", "", NOW));
		PracticeSession session = newSession(userId, deck.getId(), 2);
		PracticeQuestion q0 = questions.saveAndFlush(PracticeQuestion.create(session.getId(),
				newEntry(userId, deck.getId()).getId(), 0, Direction.VI_EN, List.of("a"), List.of("b")));
		PracticeQuestion q1 = questions.saveAndFlush(PracticeQuestion.create(session.getId(),
				newEntry(userId, deck.getId()).getId(), 1, Direction.VI_EN, List.of("c"), List.of("d")));

		assertThat(questions.findFirstBySessionIdAndQueueOrderNotNullOrderByQueueOrder(session.getId()))
				.map(PracticeQuestion::getId).contains(q0.getId());
		assertThat(questions.maxQueueOrder(session.getId())).isEqualTo(1);

		q0.complete();
		questions.saveAndFlush(q0);

		assertThat(questions.findFirstBySessionIdAndQueueOrderNotNullOrderByQueueOrder(session.getId()))
				.map(PracticeQuestion::getId).contains(q1.getId());
		assertThat(questions.countBySessionIdAndQueueOrderIsNull(session.getId())).isEqualTo(1);
		assertThat(questions.findByIdAndSessionId(q1.getId(), session.getId())).isPresent();
		assertThat(questions.findByIdAndSessionId(q1.getId(), UUID.randomUUID())).isEmpty();
	}

	@Test
	void maxQueueOrderIsMinusOneWithoutQuestions() {
		UUID userId = newUser("p4@gmail.com");
		Deck deck = decks.saveAndFlush(Deck.create(userId, "A", "", NOW));
		PracticeSession session = newSession(userId, deck.getId(), 0);

		assertThat(questions.maxQueueOrder(session.getId())).isEqualTo(-1);
	}

	@Test
	void deletingEntryKeepsQuestionSnapshot() {
		UUID userId = newUser("p5@gmail.com");
		Deck deck = decks.saveAndFlush(Deck.create(userId, "A", "", NOW));
		Entry entry = newEntry(userId, deck.getId());
		PracticeSession session = newSession(userId, deck.getId(), 1);
		PracticeQuestion question = questions.saveAndFlush(PracticeQuestion.create(session.getId(), entry.getId(), 0,
				Direction.VI_EN, List.of("to"), List.of("big", "large")));

		jdbc.update("delete from entries where id = ?", entry.getId());
		questions.flush();
		jdbc.queryForList("select 1");
		UUID entryId = jdbc.queryForObject("select entry_id from practice_questions where id = ?", UUID.class,
				question.getId());

		assertThat(entryId).isNull();
		assertThat(jdbc.queryForObject("select array_to_string(answers, ',') from practice_questions where id = ?",
				String.class, question.getId())).isEqualTo("big,large");
	}

	@Test
	void rejectsUnknownDirectionCode() {
		UUID userId = newUser("p6@gmail.com");

		assertThatThrownBy(() -> jdbc.update("""
				insert into practice_sessions (id, user_id, direction, scope, deck_ids, status, question_count, started_at)
				values (?, ?, 'xx', 'all', '{}', 'in_progress', 0, now())
				""", UUID.randomUUID(), userId)).isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void findsOpenSessionsStartedBefore() {
		UUID userId = newUser("p7@gmail.com");
		Deck deck = decks.saveAndFlush(Deck.create(userId, "A", "", NOW));
		PracticeSession old = newSession(userId, deck.getId(), 1);
		PracticeSession done = newSession(userId, deck.getId(), 1);
		done.finish(80, NOW);
		sessions.saveAndFlush(done);

		assertThat(sessions.findByStatusAndStartedAtBefore(SessionStatus.IN_PROGRESS, NOW.plusSeconds(1)))
				.extracting(PracticeSession::getId).contains(old.getId()).doesNotContain(done.getId());
	}

	@Test
	void acceptAddsTypedOnceAndFlipsGrades() {
		PracticeQuestion question = PracticeQuestion.create(UUID.randomUUID(), UUID.randomUUID(), 0, Direction.VI_EN,
				List.of("to"), List.of("banana"));
		question.answer("bananna");

		Optional<Grade> previous = question.accept("bananna");

		assertThat(previous).contains(Grade.NEAR);
		assertThat(question.getLastGrade()).isEqualTo(Grade.CORRECT);
		assertThat(question.getFirstGrade()).isEqualTo(Grade.CORRECT);
		assertThat(question.getAnswers()).containsExactly("banana", "bananna");

		question.answer("zzz");
		assertThat(question.accept("BANANNA")).isEmpty();
		assertThat(question.getAnswers()).containsExactly("banana", "bananna");
	}

}
