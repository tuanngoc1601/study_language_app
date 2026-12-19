package app.recallo.identity.application;

import java.time.Clock;
import java.util.Collection;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.recallo.identity.AuthUser;
import app.recallo.identity.domain.Emails;
import app.recallo.identity.domain.TokenPurpose;
import app.recallo.identity.domain.User;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.shared.web.ApiException;

/** Quên mật khẩu, đặt lại mật khẩu và hủy các phiên đăng nhập khác. */
@Service
public class PasswordResetService {

	private final UserRepository users;

	private final PasswordEncoder encoder;

	private final TokenService tokens;

	private final AuthMailer mailer;

	private final FindByIndexNameSessionRepository<? extends Session> sessions;

	private final Clock clock;

	PasswordResetService(UserRepository users, PasswordEncoder encoder, TokenService tokens, AuthMailer mailer,
			FindByIndexNameSessionRepository<? extends Session> sessions, Clock clock) {
		this.users = users;
		this.encoder = encoder;
		this.tokens = tokens;
		this.mailer = mailer;
		this.sessions = sessions;
		this.clock = clock;
	}

	/** Gửi email khi tài khoản tồn tại; không báo gì cho người gọi để không lộ email có tồn tại hay không. */
	@Transactional
	public void forgot(String email) {
		users.findByEmail(Emails.normalize(email)).ifPresent(user -> {
			String token = tokens.issue(user.getId(), TokenPurpose.RESET_PASSWORD);
			mailer.sendPasswordReset(user.getEmail(), user.getDisplayName(), token);
		});
	}

	/** Dùng token (một lần), đổi mật khẩu và xác minh email nếu chưa. @throws ApiException 400 {@code TOKEN_INVALID} */
	@Transactional
	public AuthUser reset(String token, String newPassword) {
		// consume trước khi nạp User: truy vấn bulk của TokenService làm detach entity đã nạp trước đó.
		UUID userId = tokens.consume(token, TokenPurpose.RESET_PASSWORD);
		User user = users.findById(userId)
			.orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "TOKEN_INVALID",
					"Liên kết không hợp lệ hoặc đã hết hạn"));
		var now = clock.instant();
		user.changePassword(encoder.encode(newPassword), now);
		if (!user.isEmailVerified()) {
			user.markEmailVerified(now);
		}
		return new AuthUser(user.getId(), user.getEmail(), user.getDisplayName());
	}

	/** Xóa mọi phiên của người dùng trừ phiên {@code keepSessionId}. */
	public void revokeOtherSessions(UUID userId, String keepSessionId) {
		revokeOtherSessions(userId, java.util.List.of(keepSessionId));
	}

	/** Như trên, giữ nhiều id (ví dụ id cũ và mới của cùng phiên khi vừa đổi id lúc đăng nhập). */
	public void revokeOtherSessions(UUID userId, Collection<String> keepSessionIds) {
		for (String id : sessions.findByPrincipalName(userId.toString()).keySet()) {
			if (!keepSessionIds.contains(id)) {
				sessions.deleteById(id);
			}
		}
	}

}
