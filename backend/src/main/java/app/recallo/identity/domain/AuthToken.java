package app.recallo.identity.domain;

import java.time.Instant;
import java.util.UUID;

import app.recallo.shared.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "auth_tokens")
public class AuthToken {

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Convert(converter = TokenPurposeConverter.class)
	@Column(name = "purpose", nullable = false)
	private TokenPurpose purpose;

	@Column(name = "token_hash", nullable = false)
	private byte[] tokenHash;

	@Column(name = "expires_at", nullable = false)
	private Instant expiresAt;

	@Column(name = "used_at")
	private Instant usedAt;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected AuthToken() {
	}

	public static AuthToken issue(UUID userId, TokenPurpose purpose, byte[] tokenHash, Instant expiresAt, Instant now) {
		AuthToken token = new AuthToken();
		token.id = Ids.newId();
		token.userId = userId;
		token.purpose = purpose;
		token.tokenHash = tokenHash;
		token.expiresAt = expiresAt;
		token.createdAt = now;
		return token;
	}

	public boolean isUsable(Instant now) {
		return usedAt == null && now.isBefore(expiresAt);
	}

	public void markUsed(Instant now) {
		this.usedAt = now;
	}

	public UUID getId() {
		return id;
	}

	public UUID getUserId() {
		return userId;
	}

	public TokenPurpose getPurpose() {
		return purpose;
	}

	public byte[] getTokenHash() {
		return tokenHash;
	}

	public Instant getExpiresAt() {
		return expiresAt;
	}

	public Instant getUsedAt() {
		return usedAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

}
