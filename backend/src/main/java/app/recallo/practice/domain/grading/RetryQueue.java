package app.recallo.practice.domain.grading;

import app.recallo.shared.Grade;

/** Quy tắc hỏi lại câu trả lời trong phiên luyện tập. Hàm thuần, không phụ thuộc Spring. */
public final class RetryQueue {

	private RetryQueue() {
	}

	/** Lần đầu: hỏi lại nếu {@code WRONG}; các lần sau: hỏi lại nếu khác {@code CORRECT}. */
	public static boolean askAgain(boolean isFirstAttempt, Grade grade) {
		return isFirstAttempt ? grade == Grade.WRONG : grade != Grade.CORRECT;
	}
}
