package app.recallo.shared.web;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class GlobalExceptionHandler {

	@ExceptionHandler(ApiException.class)
	ResponseEntity<ProblemDetail> handleApi(ApiException ex) {
		ResponseEntity.BodyBuilder response = ResponseEntity.status(ex.status());
		if (ex.retryAfterSeconds() != null) {
			response.header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.retryAfterSeconds()));
		}
		return response.body(ApiProblem.of(ex.status(), ex.code(), ex.getMessage()));
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
		ProblemDetail problem = ApiProblem.of(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
				"Dữ liệu không hợp lệ");
		List<Map<String, String>> errors = ex.getBindingResult()
			.getFieldErrors()
			.stream()
			.map(error -> Map.of("field", error.getField(), "message",
					String.valueOf(error.getDefaultMessage())))
			.toList();
		problem.setProperty("errors", errors);
		return problem;
	}

	@ExceptionHandler(ValidationException.class)
	ProblemDetail handleProgrammaticValidation(ValidationException ex) {
		ProblemDetail problem = ApiProblem.of(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
				"Dữ liệu không hợp lệ");
		problem.setProperty("errors", ex.errors()
			.stream()
			.map(error -> Map.of("field", error.field(), "message", error.message()))
			.toList());
		return problem;
	}

}
