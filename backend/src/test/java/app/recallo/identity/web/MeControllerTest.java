package app.recallo.identity.web;

import static app.recallo.identity.IdentityTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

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
	void me_voi_as_tra_thong_tin_nguoi_dung_va_providers() throws Exception {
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
	void nguoi_dung_da_bi_xoa_thi_me_tra_401() throws Exception {
		AuthUser user = IdentityTestSupport.verifiedUser(users, encoder, "xoa@gmail.com", "matkhau123");
		users.deleteById(user.id());

		mvc.perform(get("/api/v1/me").with(as(user)))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

}
