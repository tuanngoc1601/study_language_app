package app.recallo.shared.web;

import org.springframework.http.HttpStatus;

/** Lỗi nghiệp vụ được trả về client dưới dạng Problem Details. */
public class ApiException extends RuntimeException {

	private final HttpStatus status;

	private final String code;

	/** Số giây client nên chờ trước khi thử lại (header {@code Retry-After}); {@code null} nếu không có. */
	private final Long retryAfterSeconds;

	public ApiException(HttpStatus status, String code, String detail) {
		this(status, code, detail, null);
	}

	public ApiException(HttpStatus status, String code, String detail, Long retryAfterSeconds) {
		super(detail);
		this.status = status;
		this.code = code;
		this.retryAfterSeconds = retryAfterSeconds;
	}

	public HttpStatus status() {
		return status;
	}

	public String code() {
		return code;
	}

	public Long retryAfterSeconds() {
		return retryAfterSeconds;
	}

}
