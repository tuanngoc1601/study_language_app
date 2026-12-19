package app.recallo.identity.domain;

import java.time.Instant;
import java.util.UUID;

import app.recallo.shared.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "user_identities")
public class UserIdentity {

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Column(name = "provider", nullable = false)
	private String provider;

	@Column(name = "subject", nullable = false)
	private String subject;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected UserIdentity() {
	}

	public static UserIdentity create(UUID userId, String provider, String subject, Instant now) {
		UserIdentity identity = new UserIdentity();
		identity.id = Ids.newId();
		identity.userId = userId;
		identity.provider = provider;
		identity.subject = subject;
		identity.createdAt = now;
		return identity;
	}

	public UUID getId() {
		return id;
	}

	public UUID getUserId() {
		return userId;
	}

	public String getProvider() {
		return provider;
	}

	public String getSubject() {
		return subject;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

}
