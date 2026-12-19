package app.recallo.identity.web;

import java.time.Duration;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.recallo.identity.AuthUser;
import app.recallo.identity.application.PasswordResetService;
import app.recallo.identity.application.ProfileService;
import app.recallo.identity.application.SessionLogin;
import app.recallo.identity.web.AuthDtos.EmailRequest;
import app.recallo.identity.web.AuthDtos.MeResponse;
import app.recallo.identity.web.AuthDtos.ResetPasswordRequest;
import app.recallo.shared.web.ApiException;
import app.recallo.shared.web.RateLimiter;
import io.github.bucket4j.Bandwidth;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/auth/password")
class PasswordController {

	private static final Bandwidth FORGOT_PER_MINUTE = Bandwidth.builder()
		.capacity(1)
		.refillIntervally(1, Duration.ofMinutes(1))
		.build();

	private static final Bandwidth FORGOT_PER_HOUR = Bandwidth.builder()
		.capacity(5)
		.refillIntervally(5, Duration.ofHours(1))
		.build();

	private final PasswordResetService passwords;

	private final SessionLogin sessionLogin;

	private final ProfileService profiles;

	private final RateLimiter rateLimiter;

	PasswordController(PasswordResetService passwords, SessionLogin sessionLogin, ProfileService profiles,
			RateLimiter rateLimiter) {
		this.passwords = passwords;
		this.sessionLogin = sessionLogin;
		this.profiles = profiles;
		this.rateLimiter = rateLimiter;
	}

	@PostMapping("/forgot")
	@ResponseStatus(HttpStatus.ACCEPTED)
	void forgot(@Valid @RequestBody EmailRequest body) {
		// Giới hạn trước khi tra email: phản hồi không phụ thuộc email có tồn tại hay không.
		rateLimiter.check("forgot:" + body.email(), FORGOT_PER_MINUTE, FORGOT_PER_HOUR);
		passwords.forgot(body.email());
	}

	@PostMapping("/reset")
	MeResponse reset(@Valid @RequestBody ResetPasswordRequest body, HttpServletRequest request,
			HttpServletResponse response) {
		AuthUser user = passwords.reset(body.token(), body.password());
		sessionLogin.establish(user, request, response);
		// Lấy id sau khi establish: id có thể đã đổi (chống session fixation).
		passwords.revokeOtherSessions(user.id(), request.getSession().getId());
		return profiles.find(user.id())
			.map(MeResponse::of)
			.orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Bạn cần đăng nhập"));
	}

}
