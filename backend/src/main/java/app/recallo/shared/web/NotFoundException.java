package app.recallo.shared.web;

import org.springframework.http.HttpStatus;

/** Không tìm thấy hoặc không thuộc người dùng hiện tại. */
public class NotFoundException extends ApiException {

	public NotFoundException(String code) {
		super(HttpStatus.NOT_FOUND, code, "Không tìm thấy");
	}

}
