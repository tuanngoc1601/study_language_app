package app.recallo.identity.web;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.util.StringUtils;

import app.recallo.identity.IdentityProperties;

/**
 * Đăng ký Google OAuth chỉ khi có {@code app.google.client-id}. Không dùng
 * {@code spring.security.oauth2.client.registration.*} nên auto-config của Spring Boot không tạo gì khi thiếu.
 */
@Configuration(proxyBeanMethods = false)
class GoogleOAuthConfig {

	static final String CALLBACK_PATH = "/login/oauth2/code/google";

	@Bean
	@Conditional(GoogleConfigured.class)
	ClientRegistrationRepository googleClientRegistrationRepository(IdentityProperties properties) {
		var google = CommonOAuth2Provider.GOOGLE.getBuilder("google")
			.clientId(properties.google().clientId())
			.clientSecret(properties.google().clientSecret())
			.scope("openid", "email", "profile")
			// Ghi rõ thay vì mẫu {baseUrl}: sau proxy (forward-headers-strategy native) host của request không phải
			// URL người dùng thấy.
			.redirectUri(properties.baseUrl() + CALLBACK_PATH)
			.build();
		return new InMemoryClientRegistrationRepository(google);
	}

	static class GoogleConfigured implements Condition {

		@Override
		public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
			return StringUtils.hasText(context.getEnvironment().getProperty("app.google.client-id"));
		}

	}

}
