package app.recallo.identity.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import app.recallo.identity.AuthUser;
import app.recallo.identity.UserRegistered;
import app.recallo.identity.domain.Emails;
import app.recallo.identity.domain.TokenPurpose;
import app.recallo.identity.domain.User;
import app.recallo.identity.domain.UserIdentity;
import app.recallo.identity.persistence.AuthTokenRepository;
import app.recallo.identity.persistence.UserIdentityRepository;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.shared.web.ApiException;

/**
 * Đăng nhập bằng Google và liên kết an toàn với tài khoản email sẵn có.
 * <p>
 * Thứ tự: (1) {@code (google, subject)} đã liên kết → người đó; (2) email chưa có → tạo tài khoản đã xác minh,
 * không mật khẩu; (3) email đã xác minh → liên kết, giữ mật khẩu; (4) email chưa xác minh → xóa mật khẩu (có thể
 * do kẻ xấu đặt trước), đánh dấu đã xác minh, liên kết, hủy token xác minh cũ.
 */
@Service
public class GoogleAccountService {

	static final String PROVIDER = "google";

	static final int MAX_DISPLAY_NAME = 60;

	private final UserRepository users;

	private final UserIdentityRepository identities;

	private final AuthTokenRepository tokens;

	private final ApplicationEventPublisher events;

	private final Clock clock;

	private final TransactionTemplate tx;

	GoogleAccountService(UserRepository users, UserIdentityRepository identities, AuthTokenRepository tokens,
			ApplicationEventPublisher events, Clock clock, PlatformTransactionManager transactionManager) {
		this.users = users;
		this.identities = identities;
		this.tokens = tokens;
		this.events = events;
		this.clock = clock;
		this.tx = new TransactionTemplate(transactionManager);
	}

	/** @throws ApiException 403 {@code GOOGLE_EMAIL_NOT_VERIFIED} */
	public AuthUser signIn(GoogleProfile p) {
		String email = Emails.normalize(p.email());
		if (!p.emailVerified() || email.isEmpty()) {
			throw new ApiException(HttpStatus.FORBIDDEN, "GOOGLE_EMAIL_NOT_VERIFIED", "Email Google chưa được xác minh");
		}
		try {
			return tx.execute(status -> attempt(p, email));
		}
		catch (DataIntegrityViolationException ex) {
			// Hai lần đăng nhập Google đầu tiên chạy song song: unique (email / provider+subject) chặn bản thứ hai.
			// Transaction đó đã hỏng, nên thử lại trong transaction mới — lúc này bản kia đã commit và được tìm thấy.
			return tx.execute(status -> attempt(p, email));
		}
	}

	private AuthUser attempt(GoogleProfile p, String email) {
		Optional<UserIdentity> linked = identities.findByProviderAndSubject(PROVIDER, p.subject());
		if (linked.isPresent()) {
			User user = users.findById(linked.get().getUserId()).orElseThrow();
			return toAuthUser(user);
		}
		Instant now = clock.instant();
		Optional<User> existing = users.findByEmail(email);
		if (existing.isEmpty()) {
			User user = User.register(email, null, displayName(p.name(), email), now);
			user.markEmailVerified(now);
			users.saveAndFlush(user);
			link(user, p.subject(), now);
			events.publishEvent(new UserRegistered(user.getId()));
			return toAuthUser(user);
		}
		User user = existing.get();
		AuthUser result = toAuthUser(user);
		if (user.isEmailVerified()) {
			link(user, p.subject(), now);
			return result;
		}
		// Chưa xác minh: chủ email thật là người vừa chứng minh qua Google, mật khẩu cũ không đáng tin.
		user.removePassword(now);
		user.markEmailVerified(now);
		link(user, p.subject(), now);
		// Truy vấn bulk (flush rồi clear persistence context) nên để cuối cùng.
		tokens.invalidateActive(user.getId(), TokenPurpose.VERIFY_EMAIL, now);
		return result;
	}

	private void link(User user, String subject, Instant now) {
		identities.saveAndFlush(UserIdentity.create(user.getId(), PROVIDER, subject, now));
	}

	private static AuthUser toAuthUser(User user) {
		return new AuthUser(user.getId(), user.getEmail(), user.getDisplayName());
	}

	/** Tên Google (bỏ khoảng trắng hai đầu); rỗng → phần trước {@code @} của email; tối đa 60 ký tự. */
	static String displayName(String name, String email) {
		String candidate = name == null ? "" : name.strip();
		if (candidate.isEmpty()) {
			int at = email.indexOf('@');
			candidate = (at > 0 ? email.substring(0, at) : email).strip();
		}
		if (candidate.codePointCount(0, candidate.length()) > MAX_DISPLAY_NAME) {
			candidate = candidate.substring(0, candidate.offsetByCodePoints(0, MAX_DISPLAY_NAME)).strip();
		}
		return candidate;
	}

}
