package app.recallo.identity.application;

import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

import app.recallo.identity.AuthUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Gắn người dùng vào phiên (cookie {@code SESSION}) sau khi đã xác thực xong. */
@Component
public class SessionLogin {

	private final SecurityContextRepository contextRepository;

	private final SecurityContextHolderStrategy holder = SecurityContextHolder.getContextHolderStrategy();

	public SessionLogin(SecurityContextRepository contextRepository) {
		this.contextRepository = contextRepository;
	}

	public void establish(AuthUser user, HttpServletRequest req, HttpServletResponse res) {
		var authentication = UsernamePasswordAuthenticationToken.authenticated(user, null, List.of());
		// Chống session fixation: đổi id nếu đã có phiên trước khi đăng nhập.
		if (req.getSession(false) != null) {
			req.changeSessionId();
		}
		SecurityContext context = holder.createEmptyContext();
		context.setAuthentication(authentication);
		holder.setContext(context);
		contextRepository.saveContext(context, req, res);
	}

}
