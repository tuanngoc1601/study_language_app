package app.recallo.practice.domain.grading;

import static org.assertj.core.api.Assertions.assertThat;

import app.recallo.shared.Grade;
import app.recallo.shared.Lang;
import app.recallo.shared.text.Text;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RetryQueueTest {

	@ParameterizedTest
	@CsvSource({"true,CORRECT,false", "true,NEAR,false", "true,WRONG,true",
			"false,CORRECT,false", "false,NEAR,true", "false,WRONG,true"})
	void decidesWhetherToAskAgain(boolean isFirst, Grade grade, boolean expected) {
		assertThat(RetryQueue.askAgain(isFirst, grade)).isEqualTo(expected);
	}

	/** Bộ mô phỏng phiên chỉ dùng trong test (chiều vi → en), mô phỏng session.ts của bản cũ. */
	private static final class SessionSimulator {

		private record Feedback(String typed, Grade grade, boolean isFirst) {
		}

		final List<List<String>> enAnswers = new ArrayList<>();
		final Deque<Integer> queue = new ArrayDeque<>();
		final Grade[] first;
		private Feedback current;

		@SafeVarargs
		SessionSimulator(List<String>... answers) {
			for (List<String> a : answers) {
				enAnswers.add(new ArrayList<>(a));
			}
			first = new Grade[answers.length];
			for (int i = 0; i < answers.length; i++) {
				queue.add(i);
			}
		}

		void submit(String typed) {
			int index = Objects.requireNonNull(queue.peekFirst());
			Grade grade = Grader.grade(typed, enAnswers.get(index), Lang.EN).grade();
			boolean isFirst = first[index] == null;
			if (isFirst) {
				first[index] = grade;
			}
			current = new Feedback(typed, grade, isFirst);
		}

		void accept() {
			int index = Objects.requireNonNull(queue.peekFirst());
			enAnswers.get(index).addAll(Text.cleanAnswers(List.of(current.typed())));
			if (current.isFirst()) {
				first[index] = Grade.CORRECT;
			}
			current = new Feedback(current.typed(), Grade.CORRECT, current.isFirst());
		}

		void next() {
			int index = queue.removeFirst();
			if (RetryQueue.askAgain(current.isFirst(), current.grade())) {
				queue.addLast(index);
			}
			current = null;
		}

		void answer(String typed) {
			submit(typed);
			next();
		}

		List<Integer> queue() {
			return List.copyOf(queue);
		}

		long answered() {
			return Arrays.stream(first).filter(Objects::nonNull).count();
		}

		int score() {
			return Grader.sessionScore(Arrays.stream(first).filter(Objects::nonNull).toList());
		}
	}

	private static SessionSimulator begin(List<String>... answers) {
		return new SessionSimulator(answers);
	}

	private static final List<String> APPLE = List.of("apple");
	private static final List<String> CAT = List.of("cat");

	@Test
	@DisplayName("Hỏi lại câu sai ở cuối cho đến khi đúng, chỉ tính lần đầu")
	void retriesWrongAtEndUntilCorrectCountingFirstAttempt() {
		SessionSimulator session = begin(APPLE, CAT);
		session.answer("sai");
		assertThat(session.queue()).containsExactly(1, 0);
		session.answer("cat");
		session.answer("vẫn sai");
		assertThat(session.queue()).containsExactly(0);
		session.answer("aple");
		assertThat(session.queue()).containsExactly(0);
		session.answer("apple");
		assertThat(session.queue()).isEmpty();
		assertThat(session.answered()).isEqualTo(2);
		assertThat(session.score()).isEqualTo(50);
	}

	@Test
	@DisplayName("Gần đúng lần đầu không bị hỏi lại")
	void nearOnFirstAttemptIsNotRetried() {
		SessionSimulator session = begin(APPLE);
		session.answer("aple");
		assertThat(session.queue()).isEmpty();
		assertThat(session.score()).isEqualTo(50);
	}

	@Test
	@DisplayName("\"Tính là đúng\" đổi điểm và thêm đáp án")
	void acceptChangesScoreAndAddsAnswer() {
		SessionSimulator session = begin(APPLE);
		session.submit("red; fruit");
		session.accept();
		assertThat(session.enAnswers.get(0)).containsExactly("apple", "red, fruit");
		session.next();
		assertThat(session.queue()).isEmpty();
		assertThat(session.score()).isEqualTo(100);
	}

	@Test
	@DisplayName("\"Tính là đúng\" ở lượt hỏi lại không đổi điểm lần đầu")
	void acceptOnRetryKeepsFirstGrade() {
		SessionSimulator session = begin(APPLE);
		session.answer("x");
		session.submit("fruit");
		session.accept();
		session.next();
		assertThat(session.queue()).isEmpty();
		assertThat(session.score()).isZero();
	}

	@Test
	@DisplayName("Kết thúc sớm chỉ tính câu đã trả lời")
	void finishingEarlyCountsOnlyAnswered() {
		SessionSimulator session = begin(APPLE, CAT);
		session.answer("apple");
		assertThat(session.answered()).isEqualTo(1);
		assertThat(session.score()).isEqualTo(100);
	}
}
