package app.recallo.identity.web;

import static app.recallo.identity.IdentityTestSupport.as;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import app.recallo.identity.domain.UserIdentity;
import app.recallo.identity.persistence.UserIdentityRepository;
import app.recallo.identity.persistence.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class MeControllerTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	UserRepository users;

	@Autowired
	UserIdentityRepository identities;

	@Autowired
	PasswordEncoder encoder;

	@Test
	void meWithAsReturnsUserInfoAndProviders() throws Exception {
		AuthUser user = IdentityTestSupport.verifiedUser(users, encoder, "as@gmail.com", "matkhau123");
		identities.saveAndFlush(UserIdentity.create(user.id(), "google", "sub-as", Instant.now()));

		mvc.perform(get("/api/v1/me").with(as(user)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(user.id().toString()))
			.andExpect(jsonPath("$.email").value("as@gmail.com"))
			.andExpect(jsonPath("$.hasPassword").value(true))
			.andExpect(jsonPath("$.providers[0]").value("google"));
	}

	@Test
	void meReturns401WhenUserWasDeleted() throws Exception {
		AuthUser user = IdentityTestSupport.verifiedUser(users, encoder, "xoa@gmail.com", "matkhau123");
		users.deleteById(user.id());

		mvc.perform(get("/api/v1/me").with(as(user)))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

	private ResultActions rename(AuthUser user, String name) throws Exception {
		return mvc.perform(patch("/api/v1/me").with(as(user))
			.with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"displayName\":\"" + name + "\"}"));
	}

	@Test
	void renamesAndReturnsProfile() throws Exception {
		AuthUser user = IdentityTestSupport.verifiedUser(users, encoder, "rename@gmail.com", "matkhau123");

		rename(user, "  Ngọc  ").andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("Ngọc"));

		mvc.perform(get("/api/v1/me").with(as(user)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.displayName").value("Ngọc"));
	}

	@Test
	void rejectsBlankOrTooLongName() throws Exception {
		AuthUser user = IdentityTestSupport.verifiedUser(users, encoder, "len@gmail.com", "matkhau123");

		rename(user, "   ").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("displayName"))
			.andExpect(jsonPath("$.errors[0].message").value("Tên hiển thị cần 1–60 ký tự"));
		rename(user, "a".repeat(61)).andExpect(status().isBadRequest());
		rename(user, "a".repeat(60)).andExpect(status().isOk());
	}

	@Test
	void renameRequiresLogin() throws Exception {
		mvc.perform(patch("/api/v1/me").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"displayName\":\"X\"}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

	@Test
	void renameReturns401WhenUserWasDeletedAfterLogin() throws Exception {
		AuthUser user = IdentityTestSupport.verifiedUser(users, encoder, "rename-gone@gmail.com", "matkhau123");
		users.deleteById(user.id());
		users.flush();

		rename(user, "Ngọc").andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

}
