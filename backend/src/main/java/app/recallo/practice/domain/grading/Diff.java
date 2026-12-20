package app.recallo.practice.domain.grading;

import java.util.List;

/**
 * Diff từng ký tự giữa câu đã gõ và đáp án. {@code answerIndex} là vị trí của đáp án gốc (trong danh sách đáp án
 * đã chấm) mà diff dựng theo; chữ trong {@code answer} đã chuẩn hóa nên không so trực tiếp với đáp án gốc được.
 */
public record Diff(List<DiffPart> typed, List<DiffPart> answer, int answerIndex) {

	public Diff(List<DiffPart> typed, List<DiffPart> answer) {
		this(typed, answer, 0);
	}

	public Diff {
		typed = List.copyOf(typed);
		answer = List.copyOf(answer);
	}

	public Diff withAnswerIndex(int index) {
		return new Diff(typed, answer, index);
	}
}
