package app.recallo.identity.web;

import java.util.List;
import java.util.UUID;

import app.recallo.identity.application.ProfileService.Profile;
import app.recallo.identity.domain.Emails;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/** DTO của API tài khoản. */
public final class AuthDtos {

	private AuthDtos() {
	}

	public record LoginRequest(@Email(message = "Email không hợp lệ") @NotBlank(message = "Email không hợp lệ") String email,
			@NotEmpty(message = "Vui lòng nhập mật khẩu") String password) {

		public LoginRequest {
			// Chuẩn hóa trước khi validate: "  Ngoc@Gmail.com " là cùng tài khoản với "ngoc@gmail.com".
			email = Emails.normalize(email);
		}

	}

	public record RegisterRequest(@Email(message = "Email không hợp lệ") @NotBlank(message = "Email không hợp lệ") String email,
			@ValidPassword String password,
			@Size(min = 1, max = 60, message = "Tên hiển thị cần 1–60 ký tự") String displayName) {

		public RegisterRequest {
			email = Emails.normalize(email);
			displayName = displayName == null ? "" : displayName.strip();
			// Thiếu mật khẩu cũng là sai độ dài (@Size bỏ qua null).
			password = password == null ? "" : password;
		}

	}

	public record UpdateProfileRequest(
			@Size(min = 1, max = 60, message = "Tên hiển thị cần 1–60 ký tự") String displayName) {

		public UpdateProfileRequest {
			displayName = displayName == null ? "" : displayName.strip();
		}

	}

	public record ChangePasswordRequest(String currentPassword, @ValidPassword String newPassword) {
	}

	public record DeleteAccountRequest(String confirmEmail, String password) {

		public DeleteAccountRequest {
			confirmEmail = confirmEmail == null ? "" : confirmEmail;
		}

	}

	public record RegisterResponse(String email) {
	}

	public record VerifyEmailRequest(@NotBlank(message = "Thiếu mã xác minh") String token) {
	}

	public record EmailRequest(@Email(message = "Email không hợp lệ") @NotBlank(message = "Email không hợp lệ") String email) {

		public EmailRequest {
			email = Emails.normalize(email);
		}

	}

	public record ResetPasswordRequest(@NotBlank(message = "Thiếu mã xác minh") String token,
			@ValidPassword String password) {

		public ResetPasswordRequest {
			// Thiếu mật khẩu cũng là sai độ dài (@Size bỏ qua null).
			password = password == null ? "" : password;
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
