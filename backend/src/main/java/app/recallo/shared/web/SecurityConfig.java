package app.recallo.shared.web;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, AuthenticationEntryPoint entryPoint) {
		return http
			.authorizeHttpRequests(auth -> auth
				.requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
				.anyRequest().authenticated())
			// TODO(kế hoạch 02): bật CSRF với CookieCsrfTokenRepository cho /api/**.
			.csrf(csrf -> csrf.ignoringRequestMatchers("/api/**"))
			.formLogin(form -> form.disable())
			.httpBasic(basic -> basic.disable())
			.exceptionHandling(ex -> ex.authenticationEntryPoint(entryPoint))
			.build();
	}

	@Bean
	AuthenticationEntryPoint problemEntryPoint(ObjectMapper mapper) {
		return (request, response, exception) -> {
			ProblemDetail problem = ApiProblem.of(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
					"Bạn cần đăng nhập");
			response.setStatus(HttpStatus.UNAUTHORIZED.value());
			response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
			response.setCharacterEncoding("UTF-8");
			mapper.writeValue(response.getOutputStream(), problem);
		};
	}

}
