package app.recallo.identity.web;

import java.time.Duration;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.DeferredCsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.recallo.identity.AuthUser;
import app.recallo.identity.IdentityProperties;
import app.recallo.identity.application.LoginService;
import app.recallo.identity.application.ProfileService;
import app.recallo.identity.application.SessionLogin;
import app.recallo.identity.web.AuthDtos.CsrfResponse;
import app.recallo.identity.web.AuthDtos.LoginRequest;
import app.recallo.identity.web.AuthDtos.MeResponse;
import app.recallo.identity.web.AuthDtos.ProvidersResponse;
import app.recallo.shared.web.ApiException;
import app.recallo.shared.web.RateLimiter;
import io.github.bucket4j.Bandwidth;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

	/** Theo IP + email. IP là của client thật (Tomcat RemoteIpValve chỉ tin proxy nội bộ). */
	private static final Bandwidth LOGIN_LIMIT = Bandwidth.builder()
		.capacity(10)
		.refillIntervally(10, Duration.ofMinutes(15))
		.build();

	/** Lớp thứ hai chỉ theo email: chặn dò mật khẩu một tài khoản từ nhiều IP. */
	private static final Bandwidth LOGIN_EMAIL_LIMIT = Bandwidth.builder()
		.capacity(30)
		.refillIntervally(30, Duration.ofMinutes(15))
		.build();

	private final LoginService loginService;

	private final SessionLogin sessionLogin;

	private final ProfileService profiles;

	private final RateLimiter rateLimiter;

	private final IdentityProperties properties;

	private final SecurityContextLogoutHandler logoutHandler = new SecurityContextLogoutHandler();

	AuthController(LoginService loginService, SessionLogin sessionLogin, ProfileService profiles,
			RateLimiter rateLimiter, IdentityProperties properties, SecurityContextRepository contextRepository) {
		this.loginService = loginService;
		this.sessionLogin = sessionLogin;
		this.profiles = profiles;
		this.rateLimiter = rateLimiter;
		this.properties = properties;
		this.logoutHandler.setSecurityContextRepository(contextRepository);
	}

	/** Token CSRF thô — dùng được trực tiếp làm header, giống giá trị cookie {@code XSRF-TOKEN}. */
	@GetMapping("/csrf")
	CsrfResponse csrf(HttpServletRequest request) {
		DeferredCsrfToken deferred = (DeferredCsrfToken) request.getAttribute(DeferredCsrfToken.class.getName());
		CsrfToken token = deferred.get();
		return new CsrfResponse(token.getHeaderName(), token.getToken());
	}

	@GetMapping("/providers")
	ProvidersResponse providers() {
		return new ProvidersResponse(properties.google() != null && properties.google().configured());
	}

	@PostMapping("/login")
	MeResponse login(@Valid @RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
		rateLimiter.check("login:" + request.getRemoteAddr() + ":" + body.email(), LOGIN_LIMIT);
		rateLimiter.check("login-email:" + body.email(), LOGIN_EMAIL_LIMIT);
		AuthUser user = loginService.login(body.email(), body.password());
		sessionLogin.establish(user, request, response);
		return profiles.find(user.id())
			.map(MeResponse::of)
			.orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Bạn cần đăng nhập"));
	}

	/** Hủy phiên; Spring Session xóa cookie {@code SESSION}. Gọi khi chưa đăng nhập vẫn trả 204. */
	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
		logoutHandler.logout(request, response, authentication);
	}

}
