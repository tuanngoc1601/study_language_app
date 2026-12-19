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

	/** Theo IP, để script gửi email ngẫu nhiên không lấp đầy hàng đợi mail. */
	private static final Bandwidth FORGOT_PER_IP = Bandwidth.builder()
		.capacity(20)
		.refillIntervally(20, Duration.ofHours(1))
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
	void forgot(@Valid @RequestBody EmailRequest body, HttpServletRequest request) {
		// Giới hạn trước khi tra email: phản hồi không phụ thuộc email có tồn tại hay không.
		rateLimiter.check("forgot-ip:" + request.getRemoteAddr(), FORGOT_PER_IP);
		rateLimiter.check("forgot:" + body.email(), FORGOT_PER_MINUTE, FORGOT_PER_HOUR);
		passwords.forgot(body.email());
	}

	@PostMapping("/reset")
	MeResponse reset(@Valid @RequestBody ResetPasswordRequest body, HttpServletRequest request,
			HttpServletResponse response) {
		AuthUser user = passwords.reset(body.token(), body.password());
		var before = request.getSession(false);
		String oldId = before == null ? null : before.getId();
		sessionLogin.establish(user, request, response);
		// Giữ cả id cũ lẫn id mới: establish đổi id nhưng Spring Session JDBC chỉ ghi id mới cuối request,
		// nên dòng trong DB của phiên hiện tại vẫn mang id cũ.
		var keep = new java.util.HashSet<String>();
		keep.add(request.getSession().getId());
		if (oldId != null) {
			keep.add(oldId);
		}
		passwords.revokeOtherSessions(user.id(), keep);
		return profiles.find(user.id())
			.map(MeResponse::of)
			.orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Bạn cần đăng nhập"));
	}

}
