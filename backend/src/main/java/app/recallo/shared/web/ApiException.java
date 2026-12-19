package app.recallo.shared.web;

import org.springframework.http.HttpStatus;

/** Lỗi nghiệp vụ được trả về client dưới dạng Problem Details. */
public class ApiException extends RuntimeException {

	private final HttpStatus status;

	private final String code;

	public ApiException(HttpStatus status, String code, String detail) {
		super(detail);
		this.status = status;
		this.code = code;
	}

	public HttpStatus status() {
		return status;
	}

	public String code() {
		return code;
	}

}
