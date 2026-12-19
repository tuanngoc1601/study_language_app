package app.recallo.identity.web;

import java.time.Duration;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.recallo.identity.AuthUser;
import app.recallo.identity.application.ProfileService;
import app.recallo.identity.application.RegistrationService;
import app.recallo.identity.application.SessionLogin;
import app.recallo.identity.web.AuthDtos.EmailRequest;
import app.recallo.identity.web.AuthDtos.MeResponse;
import app.recallo.identity.web.AuthDtos.RegisterRequest;
import app.recallo.identity.web.AuthDtos.RegisterResponse;
import app.recallo.identity.web.AuthDtos.VerifyEmailRequest;
import app.recallo.shared.web.ApiException;
import app.recallo.shared.web.RateLimiter;
import io.github.bucket4j.Bandwidth;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/auth")
class RegistrationController {

	private static final Bandwidth REGISTER_LIMIT = Bandwidth.builder()
		.capacity(10)
		.refillIntervally(10, Duration.ofHours(1))
		.build();

	private static final Bandwidth RESEND_PER_MINUTE = Bandwidth.builder()
		.capacity(1)
		.refillIntervally(1, Duration.ofMinutes(1))
		.build();

	private static final Bandwidth RESEND_PER_HOUR = Bandwidth.builder()
		.capacity(5)
		.refillIntervally(5, Duration.ofHours(1))
		.build();

	/** Theo IP, để script gửi email ngẫu nhiên không lấp đầy hàng đợi mail. */
	private static final Bandwidth RESEND_PER_IP = Bandwidth.builder()
		.capacity(20)
		.refillIntervally(20, Duration.ofHours(1))
		.build();

	private final RegistrationService registration;

	private final SessionLogin sessionLogin;

	private final ProfileService profiles;

	private final RateLimiter rateLimiter;

	RegistrationController(RegistrationService registration, SessionLogin sessionLogin, ProfileService profiles,
			RateLimiter rateLimiter) {
		this.registration = registration;
		this.sessionLogin = sessionLogin;
		this.profiles = profiles;
		this.rateLimiter = rateLimiter;
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	RegisterResponse register(@Valid @RequestBody RegisterRequest body, HttpServletRequest request) {
		rateLimiter.check("register:" + request.getRemoteAddr(), REGISTER_LIMIT);
		return new RegisterResponse(registration.register(body));
	}

	@PostMapping("/verify-email")
	MeResponse verifyEmail(@Valid @RequestBody VerifyEmailRequest body, HttpServletRequest request,
			HttpServletResponse response) {
		AuthUser user = registration.verify(body.token());
		sessionLogin.establish(user, request, response);
		return profiles.find(user.id())
			.map(MeResponse::of)
			.orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Bạn cần đăng nhập"));
	}

	@PostMapping("/verify-email/resend")
	@ResponseStatus(HttpStatus.ACCEPTED)
	void resend(@Valid @RequestBody EmailRequest body, HttpServletRequest request) {
		// Giới hạn trước khi tra email: phản hồi không phụ thuộc email có tồn tại hay không.
		rateLimiter.check("resend-ip:" + request.getRemoteAddr(), RESEND_PER_IP);
		rateLimiter.check("resend:" + body.email(), RESEND_PER_MINUTE, RESEND_PER_HOUR);
		registration.resend(body.email());
	}

}
