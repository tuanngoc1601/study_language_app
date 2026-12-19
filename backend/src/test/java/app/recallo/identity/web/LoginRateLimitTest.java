package app.recallo.identity.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

import app.recallo.TestcontainersConfig;

/**
 * Peer không tin cậy gửi X-Forwarded-For giả không đổi được khóa giới hạn đăng nhập.
 * MockMvc không đi qua Tomcat RemoteIpValve, nên remoteAddr của request được dùng nguyên — đúng trường hợp
 * client nối thẳng từ IP công khai (valve bỏ qua XFF từ peer không thuộc internal-proxies).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class LoginRateLimitTest {

	@Autowired
	MockMvc mvc;

	private static RequestBuilder login(String forwardedFor) {
		return post("/api/v1/auth/login").with(csrf()).with(request -> {
			request.setRemoteAddr("203.0.113.5");
			return request;
		})
			.header("X-Forwarded-For", forwardedFor)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"gia-ip@gmail.com\",\"password\":\"matkhau123\"}");
	}

	@Test
	void untrustedPeerChangingXForwardedForIsStillRateLimitedWith429() throws Exception {
		for (int i = 0; i < 10; i++) {
			mvc.perform(login("198.51.100." + i)).andExpect(status().isUnauthorized());
		}

		mvc.perform(login("198.51.100.99"))
			.andExpect(status().isTooManyRequests())
			.andExpect(jsonPath("$.code").value("RATE_LIMITED"))
			.andExpect(header().exists("Retry-After"));
	}

}
