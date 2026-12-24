package app.recallo.identity.domain;

import java.time.Instant;
import java.util.UUID;

import app.recallo.shared.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class User {

	@Id
	private UUID id;

	@Column(name = "email", columnDefinition = "citext", nullable = false)
	private String email;

	@Column(name = "password_hash")
	private String passwordHash;

	@Column(name = "display_name", nullable = false)
	private String displayName;

	@Column(name = "email_verified_at")
	private Instant emailVerifiedAt;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected User() {
	}

	public static User register(String email, String passwordHash, String displayName, Instant now) {
		User user = new User();
		user.id = Ids.newId();
		user.email = email;
		user.passwordHash = passwordHash;
		user.displayName = displayName;
		user.createdAt = now;
		user.updatedAt = now;
		return user;
	}

	public boolean isEmailVerified() {
		return emailVerifiedAt != null;
	}

	public void markEmailVerified(Instant now) {
		this.emailVerifiedAt = now;
		this.updatedAt = now;
	}

	public void changePassword(String hash, Instant now) {
		this.passwordHash = hash;
		this.updatedAt = now;
	}

	public void rename(String displayName, Instant now) {
		this.displayName = displayName;
		this.updatedAt = now;
	}

	public void removePassword(Instant now) {
		this.passwordHash = null;
		this.updatedAt = now;
	}

	public boolean hasPassword() {
		return passwordHash != null;
	}

	public UUID getId() {
		return id;
	}

	public String getEmail() {
		return email;
	}

	public String getPasswordHash() {
		return passwordHash;
	}

	public String getDisplayName() {
		return displayName;
	}

	public Instant getEmailVerifiedAt() {
		return emailVerifiedAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

}
