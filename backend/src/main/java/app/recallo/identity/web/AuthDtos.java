package app.recallo.identity.web;

import java.util.List;
import java.util.UUID;

import app.recallo.identity.application.ProfileService.Profile;
import app.recallo.identity.domain.Emails;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** DTO của API tài khoản. */
public final class AuthDtos {

	private AuthDtos() {
	}

	public record LoginRequest(@Email(message = "Email không hợp lệ") @NotBlank(message = "Email không hợp lệ") String email,
			@NotBlank(message = "Vui lòng nhập mật khẩu") String password) {

		public LoginRequest {
			// Chuẩn hóa trước khi validate: "  Ngoc@Gmail.com " là cùng tài khoản với "ngoc@gmail.com".
			email = Emails.normalize(email);
		}

	}

	public record MeResponse(UUID id, String email, String displayName, boolean hasPassword, List<String> providers) {

		static MeResponse of(Profile profile) {
			return new MeResponse(profile.id(), profile.email(), profile.displayName(), profile.hasPassword(),
					profile.providers());
		}

	}

	public record CsrfResponse(String headerName, String token) {
	}

	public record ProvidersResponse(boolean google) {
	}

}
