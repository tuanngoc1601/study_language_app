package app.recallo.identity.web;

import java.io.IOException;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.context.DelegatingSecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.savedrequest.NullRequestCache;

import app.recallo.identity.IdentityProperties;
import app.recallo.shared.web.ApiProblem;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(IdentityProperties.class)
class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, AuthenticationEntryPoint entryPoint,
			AccessDeniedHandler accessDeniedHandler, SecurityContextRepository contextRepository,
			ObjectProvider<ClientRegistrationRepository> googleRegistrations, GoogleLoginSuccessHandler googleHandler,
			IdentityProperties properties) {
		// Chỉ bật đăng nhập Google khi đã cấu hình GOOGLE_CLIENT_ID (xem GoogleOAuthConfig); nếu không,
		// /oauth2/authorization/google không có filter nào xử lý và trả 404 thay vì lỗi 500.
		ClientRegistrationRepository registrations = googleRegistrations.getIfAvailable();
		if (registrations != null) {
			http.oauth2Login(oauth -> oauth.clientRegistrationRepository(registrations)
				// Trang đăng nhập là của SPA — đồng thời tắt trang /login sinh tự động của Spring Security.
				.loginPage(properties.baseUrl() + "/login")
				.successHandler(googleHandler)
				.failureHandler(googleHandler));
		}
		return http
			.authorizeHttpRequests(auth -> auth
				.requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
				.requestMatchers("/api/v1/auth/**", "/oauth2/**", "/login/oauth2/**").permitAll()
				.anyRequest().authenticated())
			// SPA: cookie XSRF-TOKEN (đọc được bằng JS), gửi lại qua header X-XSRF-TOKEN — cho mọi endpoint.
			.csrf(csrf -> csrf.spa())
			.securityContext(context -> context.securityContextRepository(contextRepository))
			// API không lưu request để chuyển hướng sau đăng nhập (tránh tạo phiên cho mọi request 401).
			.requestCache(cache -> cache.requestCache(new NullRequestCache()))
			.formLogin(form -> form.disable())
			.httpBasic(basic -> basic.disable())
			// Đăng xuất tự viết ở AuthController.
			.logout(logout -> logout.disable())
			.exceptionHandling(ex -> ex.authenticationEntryPoint(entryPoint).accessDeniedHandler(accessDeniedHandler))
			.build();
	}

	@Bean
	SecurityContextRepository securityContextRepository() {
		return new DelegatingSecurityContextRepository(new RequestAttributeSecurityContextRepository(),
				new HttpSessionSecurityContextRepository());
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return PasswordEncoderFactories.createDelegatingPasswordEncoder();
	}

	@Bean
	AuthenticationEntryPoint problemEntryPoint(ObjectMapper mapper) {
		return (request, response, exception) -> writeProblem(mapper, response,
				ApiProblem.of(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Bạn cần đăng nhập"));
	}

	@Bean
	AccessDeniedHandler problemAccessDeniedHandler(ObjectMapper mapper) {
		return (request, response, exception) -> writeProblem(mapper, response, exception instanceof CsrfException
				? ApiProblem.of(HttpStatus.FORBIDDEN, "CSRF_INVALID", "Phiên làm việc đã hết hạn, vui lòng tải lại trang")
				: ApiProblem.of(HttpStatus.FORBIDDEN, "FORBIDDEN", "Bạn không có quyền thực hiện thao tác này"));
	}

	private static void writeProblem(ObjectMapper mapper, HttpServletResponse response, ProblemDetail problem)
			throws IOException {
		response.setStatus(problem.getStatus());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.setCharacterEncoding("UTF-8");
		mapper.writeValue(response.getOutputStream(), problem);
	}

}
