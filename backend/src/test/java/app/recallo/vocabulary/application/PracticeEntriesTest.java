package app.recallo.vocabulary.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.AuthUser;
import app.recallo.identity.IdentityTestSupport;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.shared.Grade;
import app.recallo.shared.Ids;
import app.recallo.shared.Lang;
import app.recallo.shared.Scope;
import app.recallo.shared.text.Text;
import app.recallo.vocabulary.VocabularyApi;
import app.recallo.vocabulary.VocabularyApi.PracticeEntry;
import app.recallo.vocabulary.domain.Deck;
import app.recallo.vocabulary.domain.Entry;
import app.recallo.vocabulary.persistence.DeckRepository;
import app.recallo.vocabulary.persistence.EntryRepository;
import jakarta.persistence.EntityManager;

@SpringBootTest
@Import(TestcontainersConfig.class)
@Transactional
class PracticeEntriesTest {

	private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

	private static final Instant NOW = at("2026-01-10T09:00");

	@Autowired
	VocabularyApi api;

	@Autowired
	UserRepository users;

	@Autowired
	PasswordEncoder encoder;

	@Autowired
	DeckRepository decks;

	@Autowired
	EntryRepository entries;

	@Autowired
	EntityManager em;

	private static Instant at(String localVn) {
		return ZonedDateTime.of(java.time.LocalDateTime.parse(localVn), VN).toInstant();
	}

	private AuthUser newUser() {
		return IdentityTestSupport.verifiedUser(users, encoder, UUID.randomUUID() + "@gmail.com", "Matkhau123");
	}

	private Deck newDeck(AuthUser user) {
		return decks.save(Deck.create(user.id(), "Bộ " + UUID.randomUUID(), "", NOW));
	}

	private Entry entry(AuthUser user, Deck deck, String en, Instant createdAt, int correct, int wrong) {
		return entries.save(Entry.restore(Ids.newId(), user.id(), deck.getId(), List.of(en), List.of("vi " + en), "",
				correct, wrong, createdAt, createdAt));
	}

	private Entry reload(Entry entry) {
		em.flush();
		em.clear();
		return entries.findById(entry.getId()).orElseThrow();
	}

	private List<UUID> ids(List<PracticeEntry> found) {
		return found.stream().map(PracticeEntry::id).toList();
	}

	@Test
	void todayScopeStartsAtLocalMidnight() {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry in = entry(user, deck, "in", at("2026-01-10T00:00"), 0, 0);
		Entry out = entry(user, deck, "out", at("2026-01-09T23:00"), 0, 0);
		List<UUID> found = ids(api.findForPractice(user.id(), Set.of(deck.getId()), Scope.TODAY, VN, NOW));
		assertThat(found).containsExactly(in.getId()).doesNotContain(out.getId());
	}

	@Test
	void weekScopeCoversSixPreviousDays() {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry in = entry(user, deck, "in", at("2026-01-04T00:00"), 0, 0);
		Entry out = entry(user, deck, "out", at("2026-01-03T23:59"), 0, 0);
		List<UUID> found = ids(api.findForPractice(user.id(), Set.of(deck.getId()), Scope.WEEK, VN, NOW));
		assertThat(found).containsExactly(in.getId()).doesNotContain(out.getId());
	}

	@Test
	void hardScopeNeedsWrongAtLeastCorrect() {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Instant t = at("2026-01-01T00:00");
		entry(user, deck, "zero", t, 0, 0);
		Entry equal = entry(user, deck, "equal", t, 1, 1);
		entry(user, deck, "mostlyRight", t, 2, 1);
		Entry wrongOnly = entry(user, deck, "wrongOnly", t, 0, 1);
		List<UUID> found = ids(api.findForPractice(user.id(), Set.of(deck.getId()), Scope.HARD, VN, NOW));
		assertThat(found).containsExactlyInAnyOrder(equal.getId(), wrongOnly.getId());
	}

	@Test
	void todayScopeUsesUserTimeZoneNotUtc() {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Instant now = Instant.parse("2026-01-09T23:00:00Z");
		Entry in = entry(user, deck, "in", at("2026-01-10T00:30"), 0, 0);
		Entry out = entry(user, deck, "out", at("2026-01-09T23:30"), 0, 0);
		List<UUID> found = ids(api.findForPractice(user.id(), Set.of(deck.getId()), Scope.TODAY, VN, now));
		assertThat(found).containsExactly(in.getId()).doesNotContain(out.getId());
	}

	@Test
	void countMatchesFindForPractice() {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		entry(user, deck, "a", at("2026-01-10T01:00"), 0, 0);
		entry(user, deck, "b", at("2026-01-06T01:00"), 1, 2);
		entry(user, deck, "c", at("2025-12-01T01:00"), 0, 1);
		entry(user, deck, "d", at("2025-12-01T01:00"), 3, 1);
		for (Scope scope : Scope.values()) {
			Set<UUID> deckIds = Set.of(deck.getId());
			assertThat(api.countForPractice(user.id(), deckIds, scope, VN, NOW))
				.isEqualTo(api.findForPractice(user.id(), deckIds, scope, VN, NOW).size());
		}
		assertThat(api.countForPractice(user.id(), Set.of(), Scope.ALL, VN, NOW)).isZero();
	}

	@Test
	void ignoresOtherUsersDecksAndEntries() {
		AuthUser a = newUser();
		AuthUser b = newUser();
		Deck deckA = newDeck(a);
		Deck deckB = newDeck(b);
		Entry mine = entry(a, deckA, "mine", at("2026-01-10T01:00"), 0, 0);
		Entry theirs = entry(b, deckB, "theirs", at("2026-01-10T01:00"), 0, 0);
		Set<UUID> both = Set.of(deckA.getId(), deckB.getId());
		assertThat(ids(api.findForPractice(a.id(), both, Scope.ALL, VN, NOW))).containsExactly(mine.getId());
		assertThat(api.countForPractice(a.id(), both, Scope.ALL, VN, NOW)).isEqualTo(1);
		assertThat(api.findForPractice(a.id(), Set.of(deckB.getId()), Scope.ALL, VN, NOW)).isEmpty();
		assertThat(api.findByIds(a.id(), List.of(theirs.getId()))).isEmpty();
		assertThat(ids(api.findByIds(a.id(), List.of(mine.getId(), theirs.getId())))).containsExactly(mine.getId());
	}

	@Test
	void firstGradeUpdatesCounters() {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry e = entry(user, deck, "apple", NOW, 0, 0);
		api.recordFirstGrade(user.id(), e.getId(), Grade.CORRECT);
		assertThat(reload(e).getCorrectCount()).isEqualTo(1);
		api.recordFirstGrade(user.id(), e.getId(), Grade.WRONG);
		Entry after = reload(e);
		assertThat(after.getWrongCount()).isEqualTo(1);
		api.recordFirstGrade(user.id(), e.getId(), Grade.NEAR);
		after = reload(e);
		assertThat(after.getCorrectCount()).isEqualTo(1);
		assertThat(after.getWrongCount()).isEqualTo(1);
	}

	@Test
	void acceptAfterWrongMovesCountToCorrect() {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry e = entry(user, deck, "apple", NOW, 0, 1);
		api.acceptAnswer(user.id(), e.getId(), Lang.EN, "red; fruit", Optional.of(Grade.WRONG));
		Entry after = reload(e);
		assertThat(after.getWrongCount()).isZero();
		assertThat(after.getCorrectCount()).isEqualTo(1);
		assertThat(after.getEn()).containsExactly("apple", "red, fruit");
		assertThat(after.getEnKeys()).contains("apple", Text.normalize("red, fruit"));
		assertThat(after.getVi()).containsExactly("vi apple");
	}

	@Test
	void acceptViAddsToViSide() {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry e = entry(user, deck, "apple", NOW, 0, 0);
		api.acceptAnswer(user.id(), e.getId(), Lang.VI, "quả táo", Optional.empty());
		Entry after = reload(e);
		assertThat(after.getVi()).containsExactly("vi apple", "quả táo");
		assertThat(after.getEn()).containsExactly("apple");
	}

	@Test
	void acceptAfterNearAddsCorrect() {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry e = entry(user, deck, "apple", NOW, 0, 2);
		api.acceptAnswer(user.id(), e.getId(), Lang.EN, "aple", Optional.of(Grade.NEAR));
		Entry after = reload(e);
		assertThat(after.getCorrectCount()).isEqualTo(1);
		assertThat(after.getWrongCount()).isEqualTo(2);
	}

	@Test
	void acceptOnRetryKeepsCounters() {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry e = entry(user, deck, "apple", NOW, 3, 2);
		api.acceptAnswer(user.id(), e.getId(), Lang.EN, "pomme", Optional.empty());
		Entry after = reload(e);
		assertThat(after.getCorrectCount()).isEqualTo(3);
		assertThat(after.getWrongCount()).isEqualTo(2);
		assertThat(after.getEn()).containsExactly("apple", "pomme");
	}

	@Test
	void acceptKeepsWrongCountAtZero() {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry e = entry(user, deck, "apple", NOW, 0, 0);
		api.acceptAnswer(user.id(), e.getId(), Lang.EN, "x", Optional.of(Grade.WRONG));
		Entry after = reload(e);
		assertThat(after.getWrongCount()).isZero();
		assertThat(after.getCorrectCount()).isEqualTo(1);
	}

	@Test
	void acceptDoesNotDuplicateOrExceedTwentyAnswers() {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry e = entry(user, deck, "apple", NOW, 0, 1);
		api.acceptAnswer(user.id(), e.getId(), Lang.EN, "Apple", Optional.of(Grade.WRONG));
		Entry after = reload(e);
		assertThat(after.getEn()).containsExactly("apple");
		assertThat(after.getCorrectCount()).isEqualTo(1);

		List<String> twenty = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			twenty.add("word" + i);
		}
		Entry full = entries.save(Entry.restore(Ids.newId(), user.id(), deck.getId(), twenty, List.of("vi"), "", 0, 0,
				NOW, NOW));
		api.acceptAnswer(user.id(), full.getId(), Lang.EN, "extra", Optional.empty());
		assertThat(reload(full).getEn()).hasSize(20).doesNotContain("extra");
	}

	@Test
	void acceptIgnoresPunctuationOnlyAnswer() {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry e = entry(user, deck, "apple", NOW, 0, 1);
		api.acceptAnswer(user.id(), e.getId(), Lang.EN, " ?! ", Optional.of(Grade.WRONG));
		Entry after = reload(e);
		assertThat(after.getEn()).containsExactly("apple");
		assertThat(after.getCorrectCount()).isEqualTo(1);
	}

	@Test
	void missingEntryIsIgnored() {
		AuthUser user = newUser();
		api.recordFirstGrade(user.id(), UUID.randomUUID(), Grade.WRONG);
		api.acceptAnswer(user.id(), UUID.randomUUID(), Lang.EN, "x", Optional.of(Grade.WRONG));
	}

	@Test
	void countsEntriesAndHardEntries() {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Instant t = at("2026-01-01T00:00");
		entry(user, deck, "zero", t, 0, 0);
		entry(user, deck, "mostlyRight", t, 3, 1);
		entry(user, deck, "equal", t, 1, 1);
		entry(user, deck, "wrongOnly", t, 0, 2);
		AuthUser other = newUser();
		entry(other, newDeck(other), "foreign", t, 0, 5);
		em.flush();
		assertThat(api.countEntries(user.id())).isEqualTo(new VocabularyApi.EntryCounts(4, 2));
		assertThat(api.countEntries(newUser().id())).isEqualTo(new VocabularyApi.EntryCounts(0, 0));
	}

}
