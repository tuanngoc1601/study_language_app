package app.recallo.practice.domain.grading;

import app.recallo.shared.Grade;
import java.util.Optional;

/** Kết quả chấm; {@code diff} chỉ có khi gần đúng (chỗ khác so với đáp án gần nhất). */
public record GradeResult(Grade grade, Optional<Diff> diff) {

	public GradeResult {
		if (grade == null || diff == null) {
			throw new IllegalArgumentException("grade and diff must not be null");
		}
		if (diff.isPresent() != (grade == Grade.NEAR)) {
			throw new IllegalArgumentException("diff is present if and only if grade is NEAR");
		}
	}

	public static GradeResult correct() {
		return new GradeResult(Grade.CORRECT, Optional.empty());
	}

	public static GradeResult wrong() {
		return new GradeResult(Grade.WRONG, Optional.empty());
	}

	public static GradeResult near(Diff diff) {
		return new GradeResult(Grade.NEAR, Optional.of(diff));
	}
}
