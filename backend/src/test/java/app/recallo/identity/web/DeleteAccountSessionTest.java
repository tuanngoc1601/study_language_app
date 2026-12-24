package app.recallo.identity.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.IdentityTestSupport;
import app.recallo.identity.IdentityTestSupport.CookieClient;
import app.recallo.identity.persistence.UserRepository;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfig.class)
// Không dùng IdentityTestSupport.as() ở đây (xem javadoc của nó).
class DeleteAccountSessionTest {

	@LocalServerPort
	int port;

	@Autowired
	UserRepository users;

	@Autowired
	PasswordEncoder encoder;

	@Autowired
	JdbcTemplate jdbc;

	private int sessionCount(String userId) {
		return jdbc.queryForObject("select count(*) from spring_session where principal_name = ?", Integer.class,
				userId);
	}

	CookieClient device() {
		var client = new CookieClient(port);
		client.header("X-Forwarded-For", "198.51.100." + (int) (Math.random() * 250 + 1));
		return client;
	}

	static String loginBody(String email, String password) {
		return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
	}

	@Test
	void deleteRevokesAllSessions() {
		String email = "del-sessions@gmail.com";
		String userId = IdentityTestSupport.verifiedUser(users, encoder, email, "matkhau12345").id().toString();
		var a = device();
		var b = device();
		assertThat(a.post("/api/v1/auth/login", loginBody(email, "matkhau12345")).getStatusCode().value())
			.isEqualTo(200);
		assertThat(b.post("/api/v1/auth/login", loginBody(email, "matkhau12345")).getStatusCode().value())
			.isEqualTo(200);

		assertThat(sessionCount(userId)).isEqualTo(2);

		var res = a.delete("/api/v1/me", "{\"confirmEmail\":\"" + email + "\",\"password\":\"matkhau12345\"}");
		assertThat(res.getStatusCode().value()).as(res.getBody()).isEqualTo(204);

		assertThat(sessionCount(userId)).isZero();
		assertThat(a.get("/api/v1/me").getStatusCode().value()).isEqualTo(401);
		assertThat(b.get("/api/v1/me").getStatusCode().value()).isEqualTo(401);
		var again = device().post("/api/v1/auth/login", loginBody(email, "matkhau12345"));
		assertThat(again.getStatusCode().value()).isEqualTo(401);
		assertThat(again.getBody()).contains("INVALID_CREDENTIALS");
	}

}
