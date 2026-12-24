package app.recallo.practice.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import app.recallo.shared.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "practice_sessions")
public class PracticeSession {

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Convert(converter = DirectionConverter.class)
	@Column(name = "direction", nullable = false)
	private Direction direction;

	@Convert(converter = SessionScopeConverter.class)
	@Column(name = "scope", nullable = false)
	private SessionScope scope;

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(name = "deck_ids", nullable = false, columnDefinition = "uuid[]")
	private List<UUID> deckIds;

	@Column(name = "source_session_id")
	private UUID sourceSessionId;

	@Convert(converter = SessionStatusConverter.class)
	@Column(name = "status", nullable = false)
	private SessionStatus status;

	@Column(name = "question_count", nullable = false)
	private int questionCount;

	@Column(name = "answered_count", nullable = false)
	private int answeredCount;

	@Column(name = "score")
	private Integer score;

	@Column(name = "started_at", nullable = false)
	private Instant startedAt;

	@Column(name = "finished_at")
	private Instant finishedAt;

	protected PracticeSession() {
	}

	public static PracticeSession create(UUID userId, Direction direction, SessionScope scope, List<UUID> deckIds,
			UUID sourceSessionId, int questionCount, Instant now) {
		PracticeSession session = new PracticeSession();
		session.id = Ids.newId();
		session.userId = userId;
		session.direction = direction;
		session.scope = scope;
		session.deckIds = List.copyOf(deckIds);
		session.sourceSessionId = sourceSessionId;
		session.status = SessionStatus.IN_PROGRESS;
		session.questionCount = questionCount;
		session.startedAt = now;
		return session;
	}

	public void recordAnswered() {
		answeredCount++;
	}

	public void finish(int score, Instant now) {
		this.status = SessionStatus.FINISHED;
		this.score = score;
		this.finishedAt = now;
	}

	public boolean isFinished() {
		return status == SessionStatus.FINISHED;
	}

	public UUID getId() {
		return id;
	}

	public UUID getUserId() {
		return userId;
	}

	public Direction getDirection() {
		return direction;
	}

	public SessionScope getScope() {
		return scope;
	}

	public List<UUID> getDeckIds() {
		return deckIds;
	}

	public UUID getSourceSessionId() {
		return sourceSessionId;
	}

	public SessionStatus getStatus() {
		return status;
	}

	public int getQuestionCount() {
		return questionCount;
	}

	public int getAnsweredCount() {
		return answeredCount;
	}

	public Integer getScore() {
		return score;
	}

	public Instant getStartedAt() {
		return startedAt;
	}

	public Instant getFinishedAt() {
		return finishedAt;
	}

}
