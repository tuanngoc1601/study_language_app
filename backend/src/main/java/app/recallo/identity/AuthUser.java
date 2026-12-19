package app.recallo.identity;

import java.io.Serializable;
import java.security.Principal;
import java.util.UUID;

/**
 * Người dùng đang đăng nhập (principal trong phiên), dùng chung cho đăng nhập mật khẩu và Google.
 * {@link #getName()} trả id để Spring Session đánh index phiên theo người dùng.
 */
public record AuthUser(UUID id, String email, String displayName) implements Principal, Serializable {

	@Override
	public String getName() {
		return id.toString();
	}

}
