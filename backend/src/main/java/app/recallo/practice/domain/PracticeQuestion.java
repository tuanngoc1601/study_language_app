package app.recallo.practice.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import app.recallo.practice.domain.grading.GradeResult;
import app.recallo.practice.domain.grading.Grader;
import app.recallo.shared.Grade;
import app.recallo.shared.Ids;
import app.recallo.shared.text.Text;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "practice_questions")
public class PracticeQuestion {

	public static final int MAX_ANSWERS = 20;

	@Id
	private UUID id;

	@Column(name = "session_id", nullable = false)
	private UUID sessionId;

	@Column(name = "entry_id")
	private UUID entryId;

	@Column(name = "position", nullable = false)
	private int position;

	@Convert(converter = DirectionConverter.class)
	@Column(name = "direction", nullable = false)
	private Direction direction;

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(name = "prompt", nullable = false, columnDefinition = "text[]")
	private List<String> prompt;

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(name = "answers", nullable = false, columnDefinition = "text[]")
	private List<String> answers;

	@Column(name = "first_typed")
	private String firstTyped;

	@Convert(converter = GradeConverter.class)
	@Column(name = "first_grade")
	private Grade firstGrade;

	@Column(name = "attempts", nullable = false)
	private int attempts;

	@Column(name = "last_typed")
	private String lastTyped;

	@Convert(converter = GradeConverter.class)
	@Column(name = "last_grade")
	private Grade lastGrade;

	@Column(name = "queue_order")
	private Integer queueOrder;

	@Column(name = "awaiting_next", nullable = false)
	private boolean awaitingNext;

	protected PracticeQuestion() {
	}

	public static PracticeQuestion create(UUID sessionId, UUID entryId, int position, Direction direction,
			List<String> prompt, List<String> answers) {
		PracticeQuestion question = new PracticeQuestion();
		question.id = Ids.newId();
		question.sessionId = sessionId;
		question.entryId = entryId;
		question.position = position;
		question.direction = direction;
		question.prompt = new ArrayList<>(prompt);
		question.answers = new ArrayList<>(answers);
		question.queueOrder = position;
		return question;
	}

	/** Chấm câu gõ theo ảnh chụp đáp án; chỉ ghi nhận, việc kiểm tra điều kiện là của service. */
	public GradeResult answer(String typed) {
		GradeResult result = Grader.grade(typed, answers, direction.answerLang());
		attempts++;
		lastTyped = typed;
		lastGrade = result.grade();
		if (attempts == 1) {
			firstTyped = typed;
			firstGrade = result.grade();
		}
		awaitingNext = true;
		return result;
	}

	public boolean isFirstAttempt() {
		return attempts == 1;
	}

	/**
	 * "Tính là đúng": đổi điểm thành đúng (lần đầu thì đổi cả điểm lần đầu và trả điểm lần đầu trước đó) và thêm
	 * câu gõ đã làm sạch vào đáp án nếu chưa có (so theo {@link Text#normalize}) và còn dưới {@link #MAX_ANSWERS}.
	 */
	public Optional<Grade> accept(String cleanedTyped) {
		Optional<Grade> previousFirst = Optional.empty();
		if (attempts == 1) {
			previousFirst = Optional.ofNullable(firstGrade);
			firstGrade = Grade.CORRECT;
		}
		lastGrade = Grade.CORRECT;
		if (cleanedTyped != null) {
			String key = Text.normalize(cleanedTyped);
			if (!key.isEmpty() && answers.size() < MAX_ANSWERS
					&& answers.stream().noneMatch(a -> Text.normalize(a).equals(key))) {
				List<String> next = new ArrayList<>(answers);
				next.add(cleanedTyped);
				answers = next;
			}
		}
		return previousFirst;
	}

	/** Hỏi lại câu này ở vị trí {@code nextQueueOrder} trong hàng đợi. */
	public void advance(int nextQueueOrder) {
		this.queueOrder = nextQueueOrder;
		this.awaitingNext = false;
	}

	/** Câu đã xong, rời hàng đợi. */
	public void complete() {
		this.queueOrder = null;
		this.awaitingNext = false;
	}

	public UUID getId() {
		return id;
	}

	public UUID getSessionId() {
		return sessionId;
	}

	public UUID getEntryId() {
		return entryId;
	}

	public int getPosition() {
		return position;
	}

	public Direction getDirection() {
		return direction;
	}

	public List<String> getPrompt() {
		return prompt;
	}

	public List<String> getAnswers() {
		return answers;
	}

	public String getFirstTyped() {
		return firstTyped;
	}

	public Grade getFirstGrade() {
		return firstGrade;
	}

	public int getAttempts() {
		return attempts;
	}

	public String getLastTyped() {
		return lastTyped;
	}

	public Grade getLastGrade() {
		return lastGrade;
	}

	public Integer getQueueOrder() {
		return queueOrder;
	}

	public boolean isAwaitingNext() {
		return awaitingNext;
	}

}
