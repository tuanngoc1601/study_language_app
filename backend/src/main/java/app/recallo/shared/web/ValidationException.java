package app.recallo.shared.web;

import java.util.List;

/** Lỗi validation phát sinh trong code (không qua Bean Validation); trả về dạng VALIDATION_FAILED. */
public class ValidationException extends RuntimeException {

	private final transient List<FieldError> errors;

	public ValidationException(List<FieldError> errors) {
		super("Dữ liệu không hợp lệ");
		this.errors = List.copyOf(errors);
	}

	public List<FieldError> errors() {
		return errors;
	}

	public record FieldError(String field, String message) {
	}

}
