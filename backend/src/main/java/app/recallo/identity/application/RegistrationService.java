package app.recallo.identity.application;

import java.time.Clock;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.recallo.identity.AuthUser;
import app.recallo.identity.UserRegistered;
import app.recallo.identity.domain.Emails;
import app.recallo.identity.domain.TokenPurpose;
import app.recallo.identity.domain.User;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.identity.web.AuthDtos.RegisterRequest;
import app.recallo.shared.web.ApiException;

/** Đăng ký bằng email + mật khẩu, xác minh email và gửi lại email xác minh. */
@Service
public class RegistrationService {

	private final UserRepository users;

	private final PasswordEncoder encoder;

	private final TokenService tokens;

	private final AuthMailer mailer;

	private final ApplicationEventPublisher events;

	private final Clock clock;

	RegistrationService(UserRepository users, PasswordEncoder encoder, TokenService tokens, AuthMailer mailer,
			ApplicationEventPublisher events, Clock clock) {
		this.users = users;
		this.encoder = encoder;
		this.tokens = tokens;
		this.mailer = mailer;
		this.events = events;
		this.clock = clock;
	}

	/** @return email đã chuẩn hóa. @throws ApiException 409 {@code EMAIL_TAKEN} */
	@Transactional
	public String register(RegisterRequest request) {
		String email = Emails.normalize(request.email());
		if (users.findByEmail(email).isPresent()) {
			throw emailTaken();
		}
		User user = User.register(email, encoder.encode(request.password()), request.displayName(), clock.instant());
		try {
			users.saveAndFlush(user);
		}
		catch (DataIntegrityViolationException ex) {
			// Hai request đăng ký cùng email chạy song song: unique index chặn bản thứ hai.
			throw emailTaken();
		}
		String token = tokens.issue(user.getId(), TokenPurpose.VERIFY_EMAIL);
		mailer.sendVerification(user.getEmail(), user.getDisplayName(), token);
		events.publishEvent(new UserRegistered(user.getId()));
		return user.getEmail();
	}

	/** Dùng token xác minh (một lần) rồi trả người dùng để đăng nhập luôn. */
	@Transactional
	public AuthUser verify(String token) {
		// consume trước khi nạp User: truy vấn bulk của TokenService làm detach entity đã nạp trước đó.
		var userId = tokens.consume(token, TokenPurpose.VERIFY_EMAIL);
		User user = users.findById(userId)
			.orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "TOKEN_INVALID",
					"Liên kết không hợp lệ hoặc đã hết hạn"));
		if (!user.isEmailVerified()) {
			user.markEmailVerified(clock.instant());
		}
		return new AuthUser(user.getId(), user.getEmail(), user.getDisplayName());
	}

	/** Chỉ gửi khi email tồn tại và chưa xác minh; không báo gì cho người gọi để không lộ email có tồn tại hay không. */
	@Transactional
	public void resend(String email) {
		users.findByEmail(Emails.normalize(email)).filter(u -> !u.isEmailVerified()).ifPresent(user -> {
			String token = tokens.issue(user.getId(), TokenPurpose.VERIFY_EMAIL);
			mailer.sendVerification(user.getEmail(), user.getDisplayName(), token);
		});
	}

	private static ApiException emailTaken() {
		return new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "Email này đã được đăng ký");
	}

}
