package app.recallo.identity.web;

import static app.recallo.identity.IdentityTestSupport.json;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.AuthUser;
import app.recallo.identity.IdentityTestSupport;
import app.recallo.identity.IdentityTestSupport.CookieClient;
import app.recallo.identity.domain.User;
import app.recallo.identity.persistence.UserRepository;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
// Không dùng IdentityTestSupport.as() ở đây (xem javadoc của nó); test MockMvc có đăng nhập nằm ở MeControllerTest.
class LoginFlowTest {

	@LocalServerPort
	int port;

	@Autowired
	MockMvc mvc;

	@Autowired
	UserRepository users;

	@Autowired
	PasswordEncoder encoder;

	CookieClient client;

	@BeforeEach
	void setUp() {
		client = new CookieClient(port);
	}

	AuthUser verifiedUser(String email, String password) {
		return IdentityTestSupport.verifiedUser(users, encoder, email, password);
	}

	void unverifiedUser(String email, String password) {
		users.saveAndFlush(User.register(email, encoder.encode(password), "Chưa xác minh", Instant.now()));
	}

	static String body(String email, String password) {
		return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
	}

	static void assertProblem(ResponseEntity<String> res, int status, String code, String detail) {
		assertThat(res.getStatusCode().value()).as(res.getBody()).isEqualTo(status);
		assertThat(json(res)).containsEntry("code", code).containsEntry("detail", detail);
	}

	@Test
	void dang_nhap_dung_tra_me_va_cookie_session() {
		verifiedUser("ngoc@gmail.com", "matkhau123");
		var login = client.post("/api/v1/auth/login", "{\"email\":\" Ngoc@Gmail.com \",\"password\":\"matkhau123\"}");
		assertThat(login.getStatusCode().value()).as(login.getBody()).isEqualTo(200);
		assertThat(json(login)).containsEntry("email", "ngoc@gmail.com").containsEntry("hasPassword", true);
		assertThat(client.sessionId()).isNotBlank();
		assertThat(json(client.get("/api/v1/me"))).containsEntry("displayName", "Ngọc")
			.containsEntry("providers", java.util.List.of());
	}

	@Test
	void cookie_session_httponly_samesite_lax() {
		verifiedUser("cookie@gmail.com", "matkhau123");
		var login = client.post("/api/v1/auth/login", body("cookie@gmail.com", "matkhau123"));
		assertThat(login.getHeaders().getOrEmpty(HttpHeaders.SET_COOKIE))
			.filteredOn(c -> c.startsWith("SESSION="))
			.singleElement()
			.satisfies(c -> assertThat(c).contains("HttpOnly").contains("SameSite=Lax").contains("Max-Age=2592000"));
	}

	@Test
	void sai_mat_khau_va_email_khong_ton_tai_cung_mot_thong_bao() {
		verifiedUser("sai@gmail.com", "matkhau123");
		assertProblem(client.post("/api/v1/auth/login", body("sai@gmail.com", "khongphai")), 401,
				"INVALID_CREDENTIALS", "Email hoặc mật khẩu không đúng");
		assertProblem(client.post("/api/v1/auth/login", body("khongco-loginflow@gmail.com", "matkhau123")), 401,
				"INVALID_CREDENTIALS", "Email hoặc mật khẩu không đúng");
		assertThat(client.sessionId()).isNull();
	}

	@Test
	void chua_xac_minh_mat_khau_dung_tra_403_email_not_verified() {
		unverifiedUser("chuaxm@gmail.com", "matkhau123");
		assertProblem(client.post("/api/v1/auth/login", body("chuaxm@gmail.com", "matkhau123")), 403,
				"EMAIL_NOT_VERIFIED", "Email chưa được xác minh");
		assertThat(client.get("/api/v1/me").getStatusCode().value()).isEqualTo(401);
	}

	@Test
	void chua_xac_minh_mat_khau_sai_van_tra_401() {
		unverifiedUser("chuaxm2@gmail.com", "matkhau123");
		assertProblem(client.post("/api/v1/auth/login", body("chuaxm2@gmail.com", "khongphai")), 401,
				"INVALID_CREDENTIALS", "Email hoặc mật khẩu không đúng");
	}

	@Test
	void dang_xuat_xong_me_tra_401() {
		verifiedUser("logout@gmail.com", "matkhau123");
		assertThat(client.post("/api/v1/auth/login", body("logout@gmail.com", "matkhau123")).getStatusCode().value())
			.isEqualTo(200);
		String session = client.sessionId();

		var logout = client.post("/api/v1/auth/logout", null);

		assertThat(logout.getStatusCode().value()).isEqualTo(204);
		assertThat(client.sessionId()).isNull();
		assertThat(client.get("/api/v1/me").getStatusCode().value()).isEqualTo(401);
		// Cookie cũ (ví dụ bị lộ) cũng không dùng lại được.
		client.setCookie("SESSION", session);
		assertThat(client.get("/api/v1/me").getStatusCode().value()).isEqualTo(401);
	}

	@Test
	void dang_nhap_doi_session_id() {
		verifiedUser("fixation@gmail.com", "matkhau123");
		client.post("/api/v1/auth/login", body("fixation@gmail.com", "matkhau123"));
		String before = client.sessionId();
		assertThat(before).isNotBlank();

		var again = client.post("/api/v1/auth/login", body("fixation@gmail.com", "matkhau123"));

		assertThat(again.getStatusCode().value()).isEqualTo(200);
		assertThat(client.sessionId()).isNotBlank().isNotEqualTo(before);
		assertThat(client.get("/api/v1/me").getStatusCode().value()).isEqualTo(200);
	}

	@Test
	void qua_10_lan_dang_nhap_tra_429_co_retry_after() {
		verifiedUser("ratelimit@gmail.com", "matkhau123");
		for (int i = 0; i < 10; i++) {
			assertThat(client.post("/api/v1/auth/login", body("ratelimit@gmail.com", "sai" + i)).getStatusCode().value())
				.isEqualTo(401);
		}

		var blocked = client.post("/api/v1/auth/login", body("RateLimit@gmail.com", "matkhau123"));

		assertProblem(blocked, 429, "RATE_LIMITED", "Bạn thao tác quá nhiều lần. Vui lòng thử lại sau.");
		assertThat(Long.parseLong(blocked.getHeaders().getFirst(HttpHeaders.RETRY_AFTER))).isPositive();
	}

	@Test
	void sau_proxy_tin_cay_dem_theo_ip_client_trong_x_forwarded_for() {
		// Request đi từ 127.0.0.1 (proxy nội bộ, được tin) → Tomcat lấy IP client từ X-Forwarded-For.
		verifiedUser("xff@gmail.com", "matkhau123");
		client.header("X-Forwarded-For", "198.51.100.1");
		for (int i = 0; i < 10; i++) {
			assertThat(client.post("/api/v1/auth/login", body("xff@gmail.com", "sai" + i)).getStatusCode().value())
				.isEqualTo(401);
		}
		assertThat(client.post("/api/v1/auth/login", body("xff@gmail.com", "sai")).getStatusCode().value())
			.isEqualTo(429);

		client.header("X-Forwarded-For", "198.51.100.2");
		assertThat(client.post("/api/v1/auth/login", body("xff@gmail.com", "sai")).getStatusCode().value())
			.isEqualTo(401);
	}

	@Test
	void qua_30_lan_cung_email_tu_nhieu_ip_tra_429() {
		verifiedUser("nhieuip@gmail.com", "matkhau123");
		for (int i = 0; i < 30; i++) {
			client.header("X-Forwarded-For", "198.51.100." + (10 + i));
			assertThat(client.post("/api/v1/auth/login", body("nhieuip@gmail.com", "sai" + i)).getStatusCode().value())
				.isEqualTo(401);
		}

		client.header("X-Forwarded-For", "198.51.100.200");
		var blocked = client.post("/api/v1/auth/login", body("NhieuIP@gmail.com", "matkhau123"));

		assertProblem(blocked, 429, "RATE_LIMITED", "Bạn thao tác quá nhiều lần. Vui lòng thử lại sau.");
		assertThat(Long.parseLong(blocked.getHeaders().getFirst(HttpHeaders.RETRY_AFTER))).isPositive();
	}

	@Test
	void providers_google_false_khi_chua_cau_hinh() throws Exception {
		mvc.perform(get("/api/v1/auth/providers")).andExpect(jsonPath("$.google").value(false));
	}

	@Test
	void dang_nhap_thieu_du_lieu_tra_400_validation() {
		var res = client.post("/api/v1/auth/login", "{\"email\":\"khong-phai-email\",\"password\":\"\"}");
		assertThat(res.getStatusCode().value()).isEqualTo(400);
		assertThat(json(res)).containsEntry("code", "VALIDATION_FAILED");
	}

	@Test
	void mat_khau_toan_khoang_trang_khong_bi_coi_la_thieu() {
		// 8 dấu cách là mật khẩu hợp lệ khi đăng ký nên phải đăng nhập được, không bị 400 "Vui lòng nhập mật khẩu".
		verifiedUser("khoangtrang@gmail.com", "        ");
		assertProblem(client.post("/api/v1/auth/login", body("khoangtrang@gmail.com", "         ")), 401,
				"INVALID_CREDENTIALS", "Email hoặc mật khẩu không đúng");
		var ok = client.post("/api/v1/auth/login", body("khoangtrang@gmail.com", "        "));
		assertThat(ok.getStatusCode().value()).as(ok.getBody()).isEqualTo(200);
	}

	@Test
	void dang_nhap_mat_khau_100_ky_tu_tra_401_khong_loi_500() {
		verifiedUser("dai-login@gmail.com", "matkhau123");
		assertProblem(client.post("/api/v1/auth/login", body("dai-login@gmail.com", "a".repeat(100))), 401,
				"INVALID_CREDENTIALS", "Email hoặc mật khẩu không đúng");
		assertProblem(client.post("/api/v1/auth/login", body("khongco-dai@gmail.com", "a".repeat(100))), 401,
				"INVALID_CREDENTIALS", "Email hoặc mật khẩu không đúng");
	}
}
