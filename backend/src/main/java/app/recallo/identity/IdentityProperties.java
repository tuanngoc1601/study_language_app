package app.recallo.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Cấu hình tài khoản: URL frontend (liên kết trong email), Google OAuth, người gửi email. */
@ConfigurationProperties("app")
public record IdentityProperties(String baseUrl, Google google, Mail mail) {

	public record Google(String clientId, String clientSecret) {

		public boolean configured() {
			return clientId != null && !clientId.isBlank();
		}

	}

	public record Mail(String from) {
	}

}
