package app.recallo.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

import app.recallo.shared.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "decks")
public class Deck {

	public static final String DEFAULT_NAME = "Từ của tôi";

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Column(name = "name", nullable = false)
	private String name;

	@Column(name = "description", nullable = false)
	private String description;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Deck() {
	}

	public static Deck create(UUID userId, String name, String description, Instant now) {
		Deck deck = new Deck();
		deck.id = Ids.newId();
		deck.userId = userId;
		deck.name = name;
		deck.description = description;
		deck.createdAt = now;
		deck.updatedAt = now;
		return deck;
	}

	public void rename(String name, Instant now) {
		this.name = name;
		this.updatedAt = now;
	}

	public void describe(String description, Instant now) {
		this.description = description;
		this.updatedAt = now;
	}

	public UUID getId() {
		return id;
	}

	public UUID getUserId() {
		return userId;
	}

	public String getName() {
		return name;
	}

	public String getDescription() {
		return description;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

}
