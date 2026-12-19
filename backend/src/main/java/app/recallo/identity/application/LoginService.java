package app.recallo.identity.application;

import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.recallo.identity.AuthUser;
import app.recallo.identity.domain.Emails;
import app.recallo.identity.domain.User;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.shared.web.ApiException;

/** Kiểm tra email + mật khẩu. */
@Service
public class LoginService {

	private final UserRepository users;

	private final PasswordEncoder encoder;

	/** Hash giả để so khớp khi không có người dùng — thời gian phản hồi không lộ email có tồn tại hay không. */
	private final String dummyHash;

	public LoginService(UserRepository users, PasswordEncoder encoder) {
		this.users = users;
		this.encoder = encoder;
		this.dummyHash = encoder.encode("recallo-dummy-password");
	}

	/**
	 * @throws ApiException 401 {@code INVALID_CREDENTIALS} khi sai / không có mật khẩu;
	 * 403 {@code EMAIL_NOT_VERIFIED} chỉ khi mật khẩu đúng nhưng email chưa xác minh
	 */
	@Transactional(readOnly = true)
	public AuthUser login(String email, String password) {
		Optional<User> found = users.findByEmail(Emails.normalize(email));
		User user = found.filter(User::hasPassword).orElse(null);
		if (user == null) {
			encoder.matches(password, dummyHash);
			throw invalidCredentials();
		}
		if (!encoder.matches(password, user.getPasswordHash())) {
			throw invalidCredentials();
		}
		if (!user.isEmailVerified()) {
			throw new ApiException(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED", "Email chưa được xác minh");
		}
		return new AuthUser(user.getId(), user.getEmail(), user.getDisplayName());
	}

	private static ApiException invalidCredentials() {
		return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email hoặc mật khẩu không đúng");
	}

}
