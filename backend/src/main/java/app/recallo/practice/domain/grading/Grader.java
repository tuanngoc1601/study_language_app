package app.recallo.practice.domain.grading;

import app.recallo.shared.Lang;
import app.recallo.shared.text.Text;
import java.util.List;

/** Chấm câu trả lời gõ vào: đúng / gần đúng / sai. Hàm thuần, không phụ thuộc Spring. */
public final class Grader {

	private Grader() {
	}

	/** Số lỗi chính tả tối đa được coi là gần đúng, theo độ dài đáp án (code point). */
	public static int typoLimit(int answerLength) {
		if (answerLength < 5) {
			return 0;
		}
		return answerLength <= 10 ? 1 : 2;
	}

	private static List<String> formsOf(String text, Lang lang) {
		return lang == Lang.EN ? EnglishForms.of(text) : List.of(text);
	}

	public static GradeResult grade(String typed, List<String> answers, Lang lang) {
		String input = Text.normalize(typed);
		if (input.isEmpty() || answers == null) {
			return GradeResult.wrong();
		}
		List<String> inputForms = formsOf(input, lang);
		int bestDistance = Integer.MAX_VALUE;
		String bestInput = null;
		String bestAnswer = null;

		for (String raw : answers) {
			String answer = Text.normalize(raw);
			if (answer.isEmpty()) {
				continue;
			}
			for (String answerForm : formsOf(answer, lang)) {
				String strippedAnswer = lang == Lang.VI ? Text.stripDiacritics(answerForm) : null;
				for (String inputForm : inputForms) {
					if (inputForm.equals(answerForm)) {
						return GradeResult.correct();
					}
					int distance;
					if (lang == Lang.VI) {
						if (!Text.stripDiacritics(inputForm).equals(strippedAnswer)) {
							continue;
						}
						distance = CharDiff.levenshtein(inputForm, answerForm);
					} else {
						int limit = typoLimit(answerForm.codePointCount(0, answerForm.length()));
						distance = CharDiff.levenshtein(inputForm, answerForm, limit);
						if (distance > limit) {
							continue;
						}
					}
					if (distance < bestDistance) {
						bestDistance = distance;
						bestInput = inputForm;
						bestAnswer = answerForm;
					}
				}
			}
		}
		return bestInput == null ? GradeResult.wrong() : GradeResult.near(CharDiff.diff(bestInput, bestAnswer));
	}
}
