package app.recallo.vocabulary.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.recallo.shared.Grade;
import app.recallo.shared.Lang;
import app.recallo.shared.Scope;
import app.recallo.vocabulary.VocabularyApi;
import app.recallo.vocabulary.domain.Entry;
import app.recallo.vocabulary.persistence.EntryRepository;

@Service
@Transactional
class PracticeEntries implements VocabularyApi {

	private final EntryRepository entries;

	private final Clock clock;

	PracticeEntries(EntryRepository entries, Clock clock) {
		this.entries = entries;
		this.clock = clock;
	}

	@Override
	@Transactional(readOnly = true)
	public List<PracticeEntry> findForPractice(UUID userId, Set<UUID> deckIds, Scope scope, ZoneId zone,
			Instant now) {
		if (deckIds.isEmpty()) {
			return List.of();
		}
		return entries.findForPractice(userId, deckIds, from(scope, zone, now), scope == Scope.HARD)
			.stream()
			.map(PracticeEntries::toPractice)
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public long countForPractice(UUID userId, Set<UUID> deckIds, Scope scope, ZoneId zone, Instant now) {
		if (deckIds.isEmpty()) {
			return 0;
		}
		return entries.countForPractice(userId, deckIds, from(scope, zone, now), scope == Scope.HARD);
	}

	@Override
	@Transactional(readOnly = true)
	public EntryCounts countEntries(UUID userId) {
		return entries.countEntries(userId);
	}

	@Override
	@Transactional(readOnly = true)
	public List<PracticeEntry> findByIds(UUID userId, Collection<UUID> entryIds) {
		if (entryIds.isEmpty()) {
			return List.of();
		}
		return entries.findByIdInAndUserId(entryIds, userId).stream().map(PracticeEntries::toPractice).toList();
	}

	@Override
	public void recordFirstGrade(UUID userId, UUID entryId, Grade grade) {
		entries.findByIdAndUserId(entryId, userId).ifPresent(entry -> entry.recordGrade(grade, clock.instant()));
	}

	@Override
	public void acceptAnswer(UUID userId, UUID entryId, Lang lang, String typed, Optional<Grade> previousFirstGrade) {
		entries.findByIdAndUserId(entryId, userId)
			.ifPresent(entry -> entry.acceptAnswer(lang, typed, previousFirstGrade, clock.instant()));
	}

	/** Mốc bắt đầu của phạm vi; {@code EPOCH} nghĩa là không giới hạn. */
	private static Instant from(Scope scope, ZoneId zone, Instant now) {
		Instant startOfToday = now.atZone(zone).toLocalDate().atStartOfDay(zone).toInstant();
		return switch (scope) {
			case TODAY -> startOfToday;
			case WEEK -> now.atZone(zone).toLocalDate().minusDays(6).atStartOfDay(zone).toInstant();
			case ALL, HARD -> Instant.EPOCH;
		};
	}

	private static PracticeEntry toPractice(Entry entry) {
		return new PracticeEntry(entry.getId(), List.copyOf(entry.getEn()), List.copyOf(entry.getVi()));
	}

}
