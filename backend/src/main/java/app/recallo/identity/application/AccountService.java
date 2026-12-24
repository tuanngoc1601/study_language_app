package app.recallo.identity.application;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.recallo.identity.domain.Emails;
import app.recallo.identity.domain.User;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.shared.web.ApiException;
import app.recallo.shared.web.RateLimiter;
import app.recallo.shared.web.ValidationException;
import app.recallo.shared.web.ValidationException.FieldError;
import io.github.bucket4j.Bandwidth;

/** Thao tác nhạy cảm trên tài khoản hiện tại: đổi / đặt mật khẩu, xóa tài khoản. */
@Service
public class AccountService {

	/** Kiểm tra mật khẩu hiện tại: 10 lần / 15 phút / người dùng, dùng chung mọi thao tác cần mật khẩu. */
	public static final Bandwidth PASSWORD_CHECK_LIMIT = Bandwidth.builder()
		.capacity(10)
		.refillIntervally(10, Duration.ofMinutes(15))
		.build();

	private final UserRepository users;

	private final PasswordEncoder encoder;

	private final PasswordResetService passwordResets;

	private final RateLimiter rateLimiter;

	private final Clock clock;

	AccountService(UserRepository users, PasswordEncoder encoder, PasswordResetService passwordResets,
			RateLimiter rateLimiter, Clock clock) {
		this.users = users;
		this.encoder = encoder;
		this.passwordResets = passwordResets;
		this.rateLimiter = rateLimiter;
		this.clock = clock;
	}

	/**
	 * Đổi mật khẩu (hoặc đặt lần đầu cho tài khoản chỉ có Google), giữ phiên {@code keepSessionId} và hủy các phiên khác.
	 *
	 * @throws ApiException 403 {@code WRONG_PASSWORD}, 429 {@code RATE_LIMITED}
	 * @throws UserGoneException người dùng không còn tồn tại
	 */
	@Transactional
	public void changePassword(UUID userId, String currentPassword, String newPassword, String keepSessionId) {
		User user = users.findById(userId).orElseThrow(UserGoneException::new);
		if (user.hasPassword()) {
			checkPassword(user, currentPassword, "currentPassword", "Vui lòng nhập mật khẩu hiện tại");
		}
		user.changePassword(encoder.encode(newPassword), clock.instant());
		passwordResets.revokeOtherSessions(userId, keepSessionId == null ? List.<String>of() : List.of(keepSessionId));
	}

	/**
	 * Xóa tài khoản và mọi dữ liệu (DB tự cascade), hủy mọi phiên kể cả phiên hiện tại.
	 *
	 * @throws ValidationException 400 {@code confirmEmail} không khớp, hoặc thiếu {@code password}
	 * @throws ApiException 403 {@code WRONG_PASSWORD}, 429 {@code RATE_LIMITED}
	 * @throws UserGoneException người dùng không còn tồn tại
	 */
	@Transactional
	public void delete(UUID userId, String confirmEmail, String password) {
		User user = users.findById(userId).orElseThrow(UserGoneException::new);
		if (!Emails.normalize(confirmEmail).equals(user.getEmail())) {
			throw new ValidationException(List.of(new FieldError("confirmEmail", "Email không khớp")));
		}
		if (user.hasPassword()) {
			checkPassword(user, password, "password", "Vui lòng nhập mật khẩu");
		}
		users.delete(user);
		users.flush();
		passwordResets.revokeOtherSessions(userId, List.<String>of());
	}

	// Trừ lượt trước khi so mật khẩu (giống LOGIN_LIMIT) để không dò được mật khẩu qua Cài đặt.
	private void checkPassword(User user, String password, String field, String missingMessage) {
		rateLimiter.check("password-check:" + user.getId(), PASSWORD_CHECK_LIMIT);
		if (password == null || password.isEmpty()) {
			throw new ValidationException(List.of(new FieldError(field, missingMessage)));
		}
		if (!encoder.matches(password, user.getPasswordHash())) {
			throw new ApiException(HttpStatus.FORBIDDEN, "WRONG_PASSWORD", "Mật khẩu hiện tại không đúng");
		}
	}

}
