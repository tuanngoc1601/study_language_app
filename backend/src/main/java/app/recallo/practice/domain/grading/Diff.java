package app.recallo.practice.domain.grading;

import java.util.List;

/** Diff từng ký tự giữa câu đã gõ và đáp án. */
public record Diff(List<DiffPart> typed, List<DiffPart> answer) {

	public Diff {
		typed = List.copyOf(typed);
		answer = List.copyOf(answer);
	}
}
