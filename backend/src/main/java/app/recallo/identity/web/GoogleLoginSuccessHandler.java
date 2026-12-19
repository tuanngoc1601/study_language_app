package app.recallo.identity.web;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

import app.recallo.identity.AuthUser;
import app.recallo.identity.IdentityProperties;
import app.recallo.identity.application.GoogleAccountService;
import app.recallo.identity.application.GoogleProfile;
import app.recallo.identity.application.SessionLogin;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Sau khi Google xác thực xong: liên kết / tạo tài khoản, thay principal OIDC trong phiên bằng {@link AuthUser},
 * rồi chuyển về SPA. Mọi lỗi đều chuyển về {@code /login?error=google}, không bao giờ trả trang lỗi.
 */
@Component
class GoogleLoginSuccessHandler implements AuthenticationSuccessHandler, AuthenticationFailureHandler {

	private static final Logger log = LoggerFactory.getLogger(GoogleLoginSuccessHandler.class);

	private final GoogleAccountService google;

	private final SessionLogin sessionLogin;

	private final SecurityContextRepository contextRepository;

	private final IdentityProperties properties;

	private final SecurityContextHolderStrategy holder = SecurityContextHolder.getContextHolderStrategy();

	GoogleLoginSuccessHandler(GoogleAccountService google, SessionLogin sessionLogin,
			SecurityContextRepository contextRepository, IdentityProperties properties) {
		this.google = google;
		this.sessionLogin = sessionLogin;
		this.contextRepository = contextRepository;
		this.properties = properties;
	}

	@Override
	public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
			Authentication authentication) throws IOException {
		AuthUser user;
		try {
			user = google.signIn(profileOf(authentication));
		}
		catch (RuntimeException ex) {
			log.info("Đăng nhập Google bị từ chối: {}", ex.getMessage());
			// Filter OAuth2 đã lưu OAuth2AuthenticationToken vào phiên — xóa đi để không đăng nhập "nửa vời".
			holder.clearContext();
			contextRepository.saveContext(holder.createEmptyContext(), request, response);
			redirectToError(response);
			return;
		}
		sessionLogin.establish(user, request, response);
		response.sendRedirect(properties.baseUrl() + "/");
	}

	@Override
	public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException exception) throws IOException {
		log.info("Đăng nhập Google thất bại: {}", exception.getMessage());
		redirectToError(response);
	}

	private void redirectToError(HttpServletResponse response) throws IOException {
		response.sendRedirect(properties.baseUrl() + "/login?error=google");
	}

	private static GoogleProfile profileOf(Authentication authentication) {
		if (!(authentication.getPrincipal() instanceof OidcUser oidc)) {
			throw new IllegalStateException("Principal không phải OidcUser");
		}
		return new GoogleProfile(oidc.getSubject(), oidc.getEmail(), Boolean.TRUE.equals(oidc.getEmailVerified()),
				oidc.getFullName());
	}

}
