package app.recallo.vocabulary.application;

import java.util.ArrayList;
import java.util.List;

import app.recallo.shared.text.Text;
import app.recallo.shared.web.ValidationException;
import app.recallo.shared.web.ValidationException.FieldError;

/** Làm sạch và kiểm tra nội dung một từ; dùng cho thêm / sửa / khôi phục và dán hàng loạt (tiền tố field). */
public final class EntryValidator {

	static final int MAX_ANSWERS = 20;

	static final int MAX_ANSWER_LENGTH = 200;

	static final int MAX_NOTE_LENGTH = 1000;

	private EntryValidator() {
	}

	public record Cleaned(List<String> en, List<String> vi, String note) {
	}

	/**
	 * Làm sạch rồi kiểm tra; lỗi được thêm vào {@code errors} với field {@code fieldPrefix + "en" | "vi" | "note"}.
	 * Trả về giá trị đã làm sạch (chỉ dùng khi {@code errors} không tăng thêm).
	 */
	public static Cleaned validate(List<String> en, List<String> vi, String note, String fieldPrefix,
			List<FieldError> errors) {
		List<String> cleanEn = checkAnswers(en, fieldPrefix + "en", "Cần ít nhất một đáp án tiếng Anh", errors);
		List<String> cleanVi = checkAnswers(vi, fieldPrefix + "vi", "Cần ít nhất một nghĩa tiếng Việt", errors);
		String cleanNote = note == null ? "" : note.strip();
		if (cleanNote.length() > MAX_NOTE_LENGTH) {
			errors.add(new FieldError(fieldPrefix + "note", "Ghi chú tối đa 1000 ký tự"));
		}
		return new Cleaned(cleanEn, cleanVi, cleanNote);
	}

	/** Như {@link #validate} nhưng ném {@link ValidationException} nếu có lỗi. */
	public static Cleaned validateOrThrow(List<String> en, List<String> vi, String note) {
		List<FieldError> errors = new ArrayList<>();
		Cleaned cleaned = validate(en, vi, note, "", errors);
		if (!errors.isEmpty()) {
			throw new ValidationException(errors);
		}
		return cleaned;
	}

	private static List<String> checkAnswers(List<String> raw, String field, String missingMessage,
			List<FieldError> errors) {
		List<String> cleaned = Text.cleanAnswers(raw);
		if (cleaned.size() > MAX_ANSWERS) {
			errors.add(new FieldError(field, "Tối đa 20 đáp án mỗi bên"));
		}
		else if (cleaned.stream().anyMatch(a -> a.length() > MAX_ANSWER_LENGTH)) {
			errors.add(new FieldError(field, "Mỗi đáp án tối đa 200 ký tự"));
		}
		else if (!Text.hasAnswer(cleaned)) {
			errors.add(new FieldError(field, missingMessage));
		}
		return cleaned;
	}

}
