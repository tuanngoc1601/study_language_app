package app.recallo.identity.web;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import app.recallo.identity.AuthUser;
import app.recallo.identity.application.ProfileService;
import app.recallo.identity.web.AuthDtos.MeResponse;
import app.recallo.shared.web.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@RestController
class MeController {

	private final ProfileService profiles;

	MeController(ProfileService profiles) {
		this.profiles = profiles;
	}

	@GetMapping("/api/v1/me")
	MeResponse me(@AuthenticationPrincipal AuthUser user, HttpServletRequest request) {
		if (user == null) {
			throw unauthenticated();
		}
		return profiles.find(user.id()).map(MeResponse::of).orElseThrow(() -> {
			// Người dùng đã bị xóa: bỏ phiên cũ.
			HttpSession session = request.getSession(false);
			if (session != null) {
				session.invalidate();
			}
			return unauthenticated();
		});
	}

	private static ApiException unauthenticated() {
		return new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Bạn cần đăng nhập");
	}

}
