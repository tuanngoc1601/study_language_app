package app.recallo.identity.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.recallo.identity.domain.AuthToken;
import app.recallo.identity.domain.TokenPurpose;
import app.recallo.identity.persistence.AuthTokenRepository;
import app.recallo.shared.web.ApiException;

/** Phát và tiêu thụ token xác minh email / đặt lại mật khẩu; DB chỉ lưu SHA-256 của token. */
@Service
public class TokenService {

	private static final int TOKEN_BYTES = 32;

	private final AuthTokenRepository tokens;

	private final Clock clock;

	private final SecureRandom random = new SecureRandom();

	TokenService(AuthTokenRepository tokens, Clock clock) {
		this.tokens = tokens;
		this.clock = clock;
	}

	@Transactional
	public String issue(UUID userId, TokenPurpose purpose) {
		Instant now = clock.instant();
		tokens.invalidateActive(userId, purpose, now);
		byte[] raw = new byte[TOKEN_BYTES];
		random.nextBytes(raw);
		tokens.save(AuthToken.issue(userId, purpose, sha256(raw), now.plus(ttl(purpose)), now));
		return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
	}

	@Transactional
	public UUID consume(String rawToken, TokenPurpose purpose) {
		byte[] raw = decode(rawToken);
		Instant now = clock.instant();
		AuthToken token = tokens.findByTokenHash(sha256(raw))
				.filter(t -> t.getPurpose() == purpose && t.isUsable(now))
				.orElseThrow(TokenService::invalid);
		if (tokens.markUsedIfUnused(token.getId(), now) != 1) {
			throw invalid();
		}
		return token.getUserId();
	}

	private static Duration ttl(TokenPurpose purpose) {
		return switch (purpose) {
			case VERIFY_EMAIL -> Duration.ofHours(24);
			case RESET_PASSWORD -> Duration.ofHours(1);
		};
	}

	private static byte[] decode(String rawToken) {
		if (rawToken == null || rawToken.isBlank()) {
			throw invalid();
		}
		try {
			return Base64.getUrlDecoder().decode(rawToken.getBytes(StandardCharsets.US_ASCII));
		}
		catch (IllegalArgumentException ex) {
			throw invalid();
		}
	}

	private static byte[] sha256(byte[] data) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(data);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static ApiException invalid() {
		return new ApiException(HttpStatus.BAD_REQUEST, "TOKEN_INVALID", "Liên kết không hợp lệ hoặc đã hết hạn");
	}

}
