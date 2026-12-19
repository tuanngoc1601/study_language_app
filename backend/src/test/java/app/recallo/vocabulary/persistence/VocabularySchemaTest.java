package app.recallo.vocabulary.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.domain.User;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.vocabulary.domain.Deck;
import app.recallo.vocabulary.domain.Entry;

@SpringBootTest
@Import(TestcontainersConfig.class)
@Transactional
class VocabularySchemaTest {

	private static final Instant NOW = Instant.parse("2026-12-19T10:00:00Z");

	@Autowired
	UserRepository users;

	@Autowired
	DeckRepository decks;

	@Autowired
	EntryRepository entries;

	@Autowired
	JdbcTemplate jdbc;

	private UUID newUser(String email) {
		return users.saveAndFlush(User.register(email, "{bcrypt}x", "Ngọc", NOW)).getId();
	}

	@Test
	void savesEntryArraysAndDerivesSearchKeys() {
		UUID userId = newUser("a@gmail.com");
		Deck deck = decks.saveAndFlush(Deck.create(userId, "IELTS", "", NOW));
		Entry entry = entries.saveAndFlush(
				Entry.create(userId, deck.getId(), List.of("Big", "large!"), List.of("to"), "", NOW));
		entries.flush();

		Entry loaded = entries.findByIdAndUserId(entry.getId(), userId).orElseThrow();
		assertThat(loaded.getEn()).containsExactly("Big", "large!");
		assertThat(loaded.getVi()).containsExactly("to");
		assertThat(loaded.getEnKeys()).containsExactly("big", "large");
		assertThat(loaded.getSearchText()).isEqualTo("big\nlarge!\nto");
		assertThat(entries.countByDeckIdAndUserId(deck.getId(), userId)).isEqualTo(1);
		assertThat(decks.countEntriesByDeck(userId)).singleElement()
				.satisfies(c -> {
					assertThat(c.deckId()).isEqualTo(deck.getId());
					assertThat(c.count()).isEqualTo(1);
				});
	}

	@Test
	void updateAndMoveRecomputeDerivedFields() {
		UUID userId = newUser("b@gmail.com");
		Deck deck = decks.saveAndFlush(Deck.create(userId, "A", "", NOW));
		Deck other = decks.saveAndFlush(Deck.create(userId, "B", "", NOW));
		Entry entry = Entry.create(userId, deck.getId(), List.of("Big"), List.of("lớn"), "", NOW);
		entry.update(List.of("Táo"), List.of("apple"), "ghi chú", NOW.plusSeconds(1));
		entry.moveTo(other.getId(), NOW.plusSeconds(2));

		assertThat(entry.getEnKeys()).containsExactly("táo");
		assertThat(entry.getSearchText()).isEqualTo("tao\napple\nghi chu");
		assertThat(entry.getDeckId()).isEqualTo(other.getId());
		assertThat(entry.getUpdatedAt()).isEqualTo(NOW.plusSeconds(2));
	}

	@Test
	void databaseRejectsDuplicateDeckNameIgnoringCase() {
		UUID userId = newUser("c@gmail.com");
		decks.saveAndFlush(Deck.create(userId, "IELTS", "", NOW));

		assertThat(decks.existsByUserIdAndNameIgnoreCase(userId, "ielts")).isTrue();
		assertThatThrownBy(() -> decks.saveAndFlush(Deck.create(userId, "ielts", "", NOW)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void deletingDeckDeletesItsEntries() {
		UUID userId = newUser("d@gmail.com");
		Deck deck = decks.saveAndFlush(Deck.create(userId, "IELTS", "", NOW));
		entries.saveAndFlush(Entry.create(userId, deck.getId(), List.of("big"), List.of("to"), "", NOW));

		jdbc.update("delete from decks where id = ?", deck.getId());

		assertThat(jdbc.queryForObject("select count(*) from entries where user_id = ?", Long.class, userId)).isZero();
	}

	@Test
	void deletingUserDeletesDecksAndEntries() {
		UUID userId = newUser("e@gmail.com");
		Deck deck = decks.saveAndFlush(Deck.create(userId, "IELTS", "", NOW));
		entries.saveAndFlush(Entry.create(userId, deck.getId(), List.of("big"), List.of("to"), "", NOW));

		jdbc.update("delete from users where id = ?", userId);

		assertThat(jdbc.queryForObject("select count(*) from decks where user_id = ?", Long.class, userId)).isZero();
		assertThat(jdbc.queryForObject("select count(*) from entries where user_id = ?", Long.class, userId)).isZero();
	}

}
