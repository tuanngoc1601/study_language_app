package app.recallo.identity.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.util.UriComponentsBuilder;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.AuthUser;
import app.recallo.identity.persistence.UserRepository;

/** Không bao giờ gọi Google thật: chỉ kiểm tra chuyển hướng và gọi thẳng success handler. */
class GoogleLoginWebTest {

	@Nested
	@SpringBootTest
	@AutoConfigureMockMvc
	@Import(TestcontainersConfig.class)
	// Ghi rõ rỗng để test không phụ thuộc biến môi trường GOOGLE_CLIENT_ID của máy chạy.
	@TestPropertySource(properties = { "app.google.client-id=", "app.google.client-secret=" })
	class ChuaCauHinh {

		@Autowired
		MockMvc mvc;

		@Autowired
		ObjectProvider<ClientRegistrationRepository> registrations;

		@Test
		void providers_tra_google_false_va_authorization_khong_loi_500() throws Exception {
			mvc.perform(get("/api/v1/auth/providers"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.google").value(false));

			int code = mvc.perform(get("/oauth2/authorization/google")).andReturn().getResponse().getStatus();
			assertThat(code).isIn(401, 404);
			assertThat(registrations.getIfAvailable()).isNull();
		}

	}

	@Nested
	@SpringBootTest
	@AutoConfigureMockMvc
	@Import(TestcontainersConfig.class)
	@TestPropertySource(properties = { "app.google.client-id=test-id", "app.google.client-secret=test-secret" })
	class DaCauHinh {

		@Autowired
		MockMvc mvc;

		@Autowired
		GoogleLoginSuccessHandler handler;

		@Autowired
		UserRepository users;

		@Test
		void providers_tra_google_true() throws Exception {
			mvc.perform(get("/api/v1/auth/providers"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.google").value(true));
		}

		@Test
		void authorization_chuyen_huong_toi_google_voi_redirect_uri_theo_base_url() throws Exception {
			var response = mvc.perform(get("/oauth2/authorization/google"))
				.andExpect(status().isFound())
				.andReturn()
				.getResponse();
			String location = response.getHeader("Location");
			assertThat(location).startsWith("https://accounts.google.com/o/oauth2/v2/auth");
			// Spring Security 7 để nguyên ':' và '/' trong query (hợp lệ theo RFC 3986) thay vì %3A / %2F,
			// nên so sánh giá trị đã giải mã thay vì chuỗi mã hóa cụ thể.
			var query = UriComponentsBuilder.fromUriString(location).build().getQueryParams();
			assertThat(decode(query.getFirst("redirect_uri"))).isEqualTo("http://localhost:5173/login/oauth2/code/google");
			assertThat(decode(query.getFirst("client_id"))).isEqualTo("test-id");
			assertThat(decode(query.getFirst("scope"))).isEqualTo("openid email profile");
		}

		@Test
		void callback_tu_google_khong_co_state_chuyen_ve_trang_login_bao_loi() throws Exception {
			mvc.perform(get("/login/oauth2/code/google").param("code", "x").param("state", "khong-co"))
				.andExpect(status().isFound())
				.andExpect(result -> assertThat(result.getResponse().getHeader("Location"))
					.isEqualTo("http://localhost:5173/login?error=google"));
		}

		static String decode(String value) {
			return URLDecoder.decode(value, StandardCharsets.UTF_8);
		}

		static OAuth2AuthenticationToken googleToken(String subject, String email, boolean verified, String name) {
			Map<String, Object> claims = Map.of("sub", subject, "email", email, "email_verified", verified, "name", name);
			var idToken = new OidcIdToken("id-token", Instant.now(), Instant.now().plusSeconds(60), claims);
			var user = new DefaultOidcUser(AuthorityUtils.createAuthorityList("OIDC_USER"), idToken);
			return new OAuth2AuthenticationToken(user, user.getAuthorities(), "google");
		}

		static SecurityContext sessionContext(MockHttpServletRequest request) {
			var session = request.getSession(false);
			return session == null ? null
					: (SecurityContext) session
						.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
		}

		@Test
		void success_handler_dang_nhap_vao_phien_va_chuyen_ve_trang_chu() throws Exception {
			String email = "gg-" + UUID.randomUUID().toString().substring(0, 8) + "@gmail.com";
			var request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
			var response = new MockHttpServletResponse();

			handler.onAuthenticationSuccess(request, response,
					googleToken("sub-" + UUID.randomUUID(), email, true, "Ngọc Google"));

			assertThat(response.getRedirectedUrl()).isEqualTo("http://localhost:5173/");
			SecurityContext context = sessionContext(request);
			assertThat(context).isNotNull();
			assertThat(context.getAuthentication().getPrincipal()).isInstanceOfSatisfying(AuthUser.class, u -> {
				assertThat(u.email()).isEqualTo(email);
				assertThat(u.displayName()).isEqualTo("Ngọc Google");
			});
			assertThat(users.findByEmail(email)).isPresent();
			SecurityContextHolder.clearContext();
		}

		@Test
		void email_google_chua_xac_minh_chuyen_ve_login_va_khong_giu_phien_oauth() throws Exception {
			String email = "gg-" + UUID.randomUUID().toString().substring(0, 8) + "@gmail.com";
			var request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
			var token = googleToken("sub-" + UUID.randomUUID(), email, false, "Ngọc");
			// Filter OAuth2 đã lưu OAuth2AuthenticationToken vào phiên trước khi gọi success handler.
			var session = new MockHttpSession();
			session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
					new SecurityContextImpl(token));
			request.setSession(session);
			var response = new MockHttpServletResponse();

			handler.onAuthenticationSuccess(request, response, token);

			assertThat(response.getRedirectedUrl()).isEqualTo("http://localhost:5173/login?error=google");
			SecurityContext context = sessionContext(request);
			assertThat(context == null || context.getAuthentication() == null).isTrue();
			assertThat(users.findByEmail(email)).isEmpty();
		}

		@Test
		void failure_handler_chuyen_ve_login_bao_loi() throws Exception {
			var response = new MockHttpServletResponse();

			handler.onAuthenticationFailure(new MockHttpServletRequest(), response,
					new OAuth2AuthenticationException(new OAuth2Error("access_denied")));

			assertThat(response.getRedirectedUrl()).isEqualTo("http://localhost:5173/login?error=google");
		}

	}

}
