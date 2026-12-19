package app.recallo.identity.web;

import static app.recallo.identity.IdentityTestSupport.json;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.IdentityTestSupport.CookieClient;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class CsrfTest {

	/** Email riêng mỗi lần: RateLimiter dùng chung với LoginFlowTest (cùng context). */
	private static String loginBody() {
		return "{\"email\":\"csrf-" + UUID.randomUUID() + "@gmail.com\",\"password\":\"matkhau123\"}";
	}

	@LocalServerPort
	int port;

	@Autowired
	MockMvc mvc;

	@Test
	void post_khong_co_csrf_tra_403_csrf_invalid_json() throws Exception {
		mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isForbidden())
			.andExpect(content().contentTypeCompatibleWith("application/problem+json"))
			.andExpect(jsonPath("$.code").value("CSRF_INVALID"))
			.andExpect(jsonPath("$.detail").value("Phiên làm việc đã hết hạn, vui lòng tải lại trang"));
	}

	@Test
	void luong_spa_lay_cookie_roi_gui_header_thi_qua() {
		CookieClient client = new CookieClient(port);
		var csrf = client.get("/api/v1/auth/csrf");
		assertThat(csrf.getStatusCode().value()).isEqualTo(200);
		assertThat(client.cookie("XSRF-TOKEN")).isNotBlank();
		// Token trong body dùng được trực tiếp làm header (giống giá trị cookie).
		assertThat(json(csrf)).containsEntry("headerName", "X-XSRF-TOKEN")
			.containsEntry("token", client.cookie("XSRF-TOKEN"));

		var login = client.post("/api/v1/auth/login", loginBody());

		assertThat(login.getStatusCode().value()).isNotEqualTo(403).isEqualTo(401);
	}

	@Test
	void cookie_co_nhung_thieu_header_tra_403_csrf_invalid() {
		CookieClient client = new CookieClient(port);
		client.get("/api/v1/auth/csrf");

		var res = client.post("/api/v1/auth/login", loginBody(), null);

		assertThat(res.getStatusCode().value()).isEqualTo(403);
		assertThat(json(res)).containsEntry("code", "CSRF_INVALID");
	}

	@Test
	void header_khac_cookie_tra_403_csrf_invalid() {
		CookieClient client = new CookieClient(port);
		client.get("/api/v1/auth/csrf");

		var invalid = client.post("/api/v1/auth/login", loginBody(), "token-gia-mao");

		assertThat(invalid.getStatusCode().value()).isEqualTo(403);
		assertThat(json(invalid)).containsEntry("code", "CSRF_INVALID");
	}

	@Test
	void cookie_mat_giua_chung_tra_403_csrf_invalid_roi_lay_lai_token_thi_qua() {
		CookieClient client = new CookieClient(port);
		client.get("/api/v1/auth/csrf");
		String oldToken = client.cookie("XSRF-TOKEN");
		client.setCookie("XSRF-TOKEN", null);

		var lost = client.post("/api/v1/auth/login", loginBody(), oldToken);

		assertThat(lost.getStatusCode().value()).isEqualTo(403);
		assertThat(json(lost)).containsEntry("code", "CSRF_INVALID");
		// Frontend lấy lại token rồi thử lại.
		var csrf = client.get("/api/v1/auth/csrf");
		var retry = client.post("/api/v1/auth/login", loginBody(), (String) json(csrf).get("token"));
		assertThat(retry.getStatusCode().value()).isEqualTo(401);
	}

}
