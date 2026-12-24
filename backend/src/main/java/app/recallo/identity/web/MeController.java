package app.recallo.identity.web;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.recallo.identity.AuthUser;
import app.recallo.identity.application.AccountService;
import app.recallo.identity.application.ProfileService;
import app.recallo.identity.application.UserGoneException;
import app.recallo.identity.web.AuthDtos.ChangePasswordRequest;
import app.recallo.identity.web.AuthDtos.DeleteAccountRequest;
import app.recallo.identity.web.AuthDtos.MeResponse;
import app.recallo.identity.web.AuthDtos.UpdateProfileRequest;
import app.recallo.shared.web.ApiException;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

@RestController
class MeController {

	private final ProfileService profiles;

	private final AccountService accounts;

	private final SecurityContextLogoutHandler logoutHandler = new SecurityContextLogoutHandler();

	MeController(ProfileService profiles, AccountService accounts, SecurityContextRepository contextRepository) {
		this.profiles = profiles;
		this.accounts = accounts;
		this.logoutHandler.setSecurityContextRepository(contextRepository);
	}

	@GetMapping("/api/v1/me")
	MeResponse me(@AuthenticationPrincipal AuthUser user, HttpServletRequest request) {
		if (user == null) {
			throw unauthenticated();
		}
		return profiles.find(user.id()).map(MeResponse::of).orElseThrow(() -> goneUser(request));
	}

	@PatchMapping("/api/v1/me")
	@Operation(operationId = "updateMe")
	MeResponse updateMe(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody UpdateProfileRequest body,
			HttpServletRequest request) {
		if (user == null) {
			throw unauthenticated();
		}
		return profiles.rename(user.id(), body.displayName()).map(MeResponse::of).orElseThrow(() -> goneUser(request));
	}

	@PutMapping("/api/v1/me/password")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(operationId = "changePassword")
	void changePassword(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody ChangePasswordRequest body,
			HttpServletRequest request) {
		if (user == null) {
			throw unauthenticated();
		}
		HttpSession session = request.getSession(false);
		try {
			accounts.changePassword(user.id(), body.currentPassword(), body.newPassword(),
					session == null ? null : session.getId());
		}
		catch (UserGoneException e) {
			throw goneUser(request);
		}
	}

	@DeleteMapping("/api/v1/me")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(operationId = "deleteMe")
	void deleteMe(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody DeleteAccountRequest body,
			HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
		if (user == null) {
			throw unauthenticated();
		}
		try {
			accounts.delete(user.id(), body.confirmEmail(), body.password());
		}
		catch (UserGoneException e) {
			throw goneUser(request);
		}
		logoutHandler.logout(request, response, authentication);
	}

	// Người dùng đã bị xóa: bỏ phiên cũ.
	private static ApiException goneUser(HttpServletRequest request) {
		HttpSession session = request.getSession(false);
		if (session != null) {
			session.invalidate();
		}
		return unauthenticated();
	}

	private static ApiException unauthenticated() {
		return new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Bạn cần đăng nhập");
	}

}
