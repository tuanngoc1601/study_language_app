package app.recallo.identity.web;

import static app.recallo.identity.IdentityTestSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.AuthUser;
import app.recallo.identity.IdentityTestSupport;
import app.recallo.identity.domain.User;
import app.recallo.identity.domain.UserIdentity;
import app.recallo.identity.persistence.UserIdentityRepository;
import app.recallo.identity.persistence.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class ChangePasswordApiTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	UserRepository users;

	@Autowired
	UserIdentityRepository identities;

	@Autowired
	PasswordEncoder encoder;

	private ResultActions change(AuthUser user, String body) throws Exception {
		return mvc.perform(put("/api/v1/me/password").with(as(user))
			.with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	@Test
	void changesPasswordWithCurrentPassword() throws Exception {
		AuthUser user = IdentityTestSupport.verifiedUser(users, encoder, "cp-ok@gmail.com", "matkhaucu123");

		change(user, "{\"currentPassword\":\"matkhaucu123\",\"newPassword\":\"matkhau-moi-123\"}")
			.andExpect(status().isNoContent());

		String hash = users.findById(user.id()).orElseThrow().getPasswordHash();
		assertThat(encoder.matches("matkhau-moi-123", hash)).isTrue();
	}

	@Test
	void rejectsWrongCurrentPassword() throws Exception {
		AuthUser user = IdentityTestSupport.verifiedUser(users, encoder, "cp-wrong@gmail.com", "matkhaucu123");
		String before = users.findById(user.id()).orElseThrow().getPasswordHash();

		change(user, "{\"currentPassword\":\"sai-mat-khau\",\"newPassword\":\"matkhau-moi-123\"}")
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("WRONG_PASSWORD"))
			.andExpect(jsonPath("$.detail").value("Mật khẩu hiện tại không đúng"));

		assertThat(users.findById(user.id()).orElseThrow().getPasswordHash()).isEqualTo(before);
	}

	@Test
	void requiresCurrentPasswordWhenUserHasOne() throws Exception {
		AuthUser user = IdentityTestSupport.verifiedUser(users, encoder, "cp-need@gmail.com", "matkhaucu123");

		change(user, "{\"newPassword\":\"matkhau-moi-123\"}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors[0].field").value("currentPassword"))
			.andExpect(jsonPath("$.errors[0].message").value("Vui lòng nhập mật khẩu hiện tại"));
	}

	@Test
	void validatesNewPassword() throws Exception {
		AuthUser user = IdentityTestSupport.verifiedUser(users, encoder, "cp-valid@gmail.com", "matkhaucu123");

		change(user, "{\"currentPassword\":\"matkhaucu123\",\"newPassword\":\"ngan\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("newPassword"))
			.andExpect(jsonPath("$.errors[0].message").value("Mật khẩu cần 8–128 ký tự"));
		change(user, "{\"currentPassword\":\"matkhaucu123\",\"newPassword\":\"" + "ộ".repeat(25) + "\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].message").value("Mật khẩu quá dài"));
	}

	@Test
	void setsFirstPasswordForGoogleOnlyUser() throws Exception {
		Instant now = Instant.now();
		User google = User.register("cp-google@gmail.com", null, "Ngọc", now);
		google.markEmailVerified(now);
		users.saveAndFlush(google);
		identities.saveAndFlush(UserIdentity.create(google.getId(), "google", "sub-cp-google", now));
		AuthUser user = new AuthUser(google.getId(), google.getEmail(), google.getDisplayName());

		change(user, "{\"newPassword\":\"matkhau-moi-123\"}").andExpect(status().isNoContent());

		mvc.perform(get("/api/v1/me").with(as(user)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.hasPassword").value(true));
	}

	@Test
	void ignoresCurrentPasswordForGoogleOnlyUser() throws Exception {
		Instant now = Instant.now();
		User google = User.register("cp-google-ignored@gmail.com", null, "Ngọc", now);
		google.markEmailVerified(now);
		users.saveAndFlush(google);
		identities.saveAndFlush(UserIdentity.create(google.getId(), "google", "sub-cp-google-ignored", now));
		AuthUser user = new AuthUser(google.getId(), google.getEmail(), google.getDisplayName());

		change(user, "{\"currentPassword\":\"bo-qua-gia-tri-nay\",\"newPassword\":\"matkhau-moi-123\"}")
			.andExpect(status().isNoContent());

		mvc.perform(get("/api/v1/me").with(as(user)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.hasPassword").value(true));
	}

	@Test
	void returns401WhenUserWasDeletedAfterLogin() throws Exception {
		AuthUser user = IdentityTestSupport.verifiedUser(users, encoder, "cp-gone@gmail.com", "matkhaucu123");
		users.deleteById(user.id());
		users.flush();

		change(user, "{\"currentPassword\":\"matkhaucu123\",\"newPassword\":\"matkhau-moi-123\"}")
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

}
