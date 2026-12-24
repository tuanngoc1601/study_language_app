package app.recallo.identity.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.IdentityTestSupport;
import app.recallo.identity.IdentityTestSupport.CookieClient;
import app.recallo.identity.persistence.UserRepository;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfig.class)
// Không dùng IdentityTestSupport.as() ở đây (xem javadoc của nó).
class ChangePasswordSessionTest {

	@LocalServerPort
	int port;

	@Autowired
	UserRepository users;

	@Autowired
	PasswordEncoder encoder;

	CookieClient device() {
		var client = new CookieClient(port);
		client.header("X-Forwarded-For", "198.51.100." + (int) (Math.random() * 250 + 1));
		return client;
	}

	static String loginBody(String email, String password) {
		return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
	}

	@Test
	void changePasswordRevokesOtherSessions() {
		String email = "cp-sessions@gmail.com";
		IdentityTestSupport.verifiedUser(users, encoder, email, "matkhaucu123");
		var a = device();
		var b = device();
		assertThat(a.post("/api/v1/auth/login", loginBody(email, "matkhaucu123")).getStatusCode().value())
			.isEqualTo(200);
		assertThat(b.post("/api/v1/auth/login", loginBody(email, "matkhaucu123")).getStatusCode().value())
			.isEqualTo(200);

		var res = a.put("/api/v1/me/password",
				"{\"currentPassword\":\"matkhaucu123\",\"newPassword\":\"matkhaumoi123\"}");
		assertThat(res.getStatusCode().value()).as(res.getBody()).isEqualTo(204);

		assertThat(a.get("/api/v1/me").getStatusCode().value()).isEqualTo(200);
		assertThat(b.get("/api/v1/me").getStatusCode().value()).isEqualTo(401);
		assertThat(device().post("/api/v1/auth/login", loginBody(email, "matkhaumoi123")).getStatusCode().value())
			.isEqualTo(200);
		var old = device().post("/api/v1/auth/login", loginBody(email, "matkhaucu123"));
		assertThat(old.getStatusCode().value()).isEqualTo(401);
		assertThat(old.getBody()).contains("INVALID_CREDENTIALS");
	}

}
