package app.recallo.shared.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

/** Tạo Problem Details (RFC 9457) kèm mã lỗi máy đọc được. */
public final class ApiProblem {

	private ApiProblem() {
	}

	public static ProblemDetail of(HttpStatus status, String code, String detail) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
		problem.setProperty("code", code);
		return problem;
	}

}
