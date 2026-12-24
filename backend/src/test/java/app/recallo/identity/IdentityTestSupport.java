package app.recallo.identity;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.client.RestClient;

import app.recallo.identity.domain.User;
import app.recallo.identity.persistence.UserRepository;
import tools.jackson.databind.json.JsonMapper;

/** Tiện ích test dùng chung cho mọi module cần người dùng đã đăng nhập. */
public final class IdentityTestSupport {

	public static final String DEFAULT_DISPLAY_NAME = "Ngọc";

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private IdentityTestSupport() {
	}

	/** Tạo người dùng đã xác minh email, mật khẩu băm bằng encoder của app. */
	public static AuthUser verifiedUser(UserRepository users, PasswordEncoder encoder, String email, String password) {
		Instant now = Instant.now();
		User user = User.register(email, encoder.encode(password), DEFAULT_DISPLAY_NAME, now);
		user.markEmailVerified(now);
		users.saveAndFlush(user);
		return new AuthUser(user.getId(), user.getEmail(), user.getDisplayName());
	}

	/**
	 * Gắn authentication + CSRF cho một request MockMvc.
	 * <p>
	 * Chỉ dùng trong context {@code @SpringBootTest} mặc định (MOCK), không dùng chung context với
	 * {@link CookieClient}: {@code csrf()} của spring-security-test thay hẳn kho token CSRF của filter
	 * (sang kho theo HttpSession) cho mọi request sau đó, kể cả request thật qua cổng.
	 */
	public static RequestPostProcessor as(AuthUser user) {
		RequestPostProcessor auth = authentication(UsernamePasswordAuthenticationToken.authenticated(user, null, List.of()));
		RequestPostProcessor csrf = csrf();
		return request -> csrf.postProcessRequest(auth.postProcessRequest(request));
	}

	@SuppressWarnings("unchecked")
	public static Map<String, Object> json(ResponseEntity<String> response) {
		return JSON.readValue(response.getBody(), Map.class);
	}

	/**
	 * Client HTTP trên cổng thật, có kho cookie (giữ cookie {@code SESSION} qua nhiều request) và tự gửi
	 * {@code X-XSRF-TOKEN} lấy từ cookie {@code XSRF-TOKEN} như SPA.
	 */
	public static final class CookieClient {

		private final RestClient rest;

		private final Map<String, String> cookies = new LinkedHashMap<>();

		private final Map<String, String> headers = new LinkedHashMap<>();

		public CookieClient(int port) {
			this.rest = RestClient.builder()
				.requestFactory(new JdkClientHttpRequestFactory())
				.baseUrl("http://localhost:" + port)
				.build();
		}

		public ResponseEntity<String> get(String path) {
			return exchange(HttpMethod.GET, path, null, null);
		}

		public ResponseEntity<String> post(String path, String jsonBody) {
			if (!cookies.containsKey("XSRF-TOKEN")) {
				get("/api/v1/auth/csrf");
			}
			return exchange(HttpMethod.POST, path, jsonBody, cookies.get("XSRF-TOKEN"));
		}

		public ResponseEntity<String> put(String path, String jsonBody) {
			return exchange(HttpMethod.PUT, path, jsonBody, csrfToken());
		}

		public ResponseEntity<String> delete(String path, String jsonBody) {
			return exchange(HttpMethod.DELETE, path, jsonBody, csrfToken());
		}

		private String csrfToken() {
			if (!cookies.containsKey("XSRF-TOKEN")) {
				get("/api/v1/auth/csrf");
			}
			return cookies.get("XSRF-TOKEN");
		}

		/** POST với header {@code X-XSRF-TOKEN} tùy ý ({@code null} = không gửi header); vẫn gửi cookie. */
		public ResponseEntity<String> post(String path, String jsonBody, String csrfHeader) {
			return exchange(HttpMethod.POST, path, jsonBody, csrfHeader);
		}

		/** Header gửi kèm mọi request sau đó ({@code null} = bỏ), ví dụ {@code X-Forwarded-For}. */
		public void header(String name, String value) {
			if (value == null) {
				headers.remove(name);
			}
			else {
				headers.put(name, value);
			}
		}

		public String sessionId() {
			return cookies.get("SESSION");
		}

		public String cookie(String name) {
			return cookies.get(name);
		}

		public void setCookie(String name, String value) {
			if (value == null) {
				cookies.remove(name);
			}
			else {
				cookies.put(name, value);
			}
		}

		private ResponseEntity<String> exchange(HttpMethod method, String path, String body, String csrfHeader) {
			RestClient.RequestBodySpec spec = rest.method(method).uri(path).headers(h -> {
				headers.forEach(h::set);
				if (!cookies.isEmpty()) {
					h.set(HttpHeaders.COOKIE, cookies.entrySet()
						.stream()
						.map(e -> e.getKey() + "=" + e.getValue())
						.collect(Collectors.joining("; ")));
				}
				if (csrfHeader != null) {
					h.set("X-XSRF-TOKEN", csrfHeader);
				}
			});
			if (body != null) {
				spec.contentType(MediaType.APPLICATION_JSON).body(body);
			}
			return spec.exchange((request, response) -> {
				storeCookies(response.getHeaders().getOrEmpty(HttpHeaders.SET_COOKIE));
				return ResponseEntity.status(response.getStatusCode())
					.headers(response.getHeaders())
					.body(readBody(response.getBody().readAllBytes()));
			});
		}

		private static String readBody(byte[] bytes) throws IOException {
			return new String(bytes, StandardCharsets.UTF_8);
		}

		private void storeCookies(List<String> setCookies) {
			for (String header : setCookies) {
				String[] parts = header.split(";");
				String pair = parts[0].strip();
				int eq = pair.indexOf('=');
				if (eq <= 0) {
					continue;
				}
				String name = pair.substring(0, eq);
				String value = pair.substring(eq + 1);
				boolean expired = value.isEmpty();
				for (int i = 1; i < parts.length; i++) {
					if (parts[i].strip().equalsIgnoreCase("Max-Age=0")) {
						expired = true;
					}
				}
				if (expired) {
					cookies.remove(name);
				}
				else {
					cookies.put(name, value);
				}
			}
		}

	}

}
