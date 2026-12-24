package app.recallo.vocabulary.persistence;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import app.recallo.vocabulary.VocabularyApi;

import app.recallo.vocabulary.domain.Entry;

public interface EntryRepository extends JpaRepository<Entry, UUID> {

	Optional<Entry> findByIdAndUserId(UUID id, UUID userId);

	long countByDeckIdAndUserId(UUID deckId, UUID userId);

	List<Entry> findByIdInAndUserId(Collection<UUID> ids, UUID userId);

	/** Từ để luyện: chỉ của người dùng, trong bộ của người dùng; {@code hard} lọc theo bộ đếm. */
	@Query("select e from Entry e where e.userId = :userId and e.deckId in :deckIds "
			+ "and e.deckId in (select d.id from Deck d where d.userId = :userId) and e.createdAt >= :from "
			+ "and (:hard = false or (e.wrongCount >= 1 and e.wrongCount >= e.correctCount))")
	List<Entry> findForPractice(UUID userId, Set<UUID> deckIds, Instant from, boolean hard);

	@Query("select count(e) from Entry e where e.userId = :userId and e.deckId in :deckIds "
			+ "and e.deckId in (select d.id from Deck d where d.userId = :userId) and e.createdAt >= :from "
			+ "and (:hard = false or (e.wrongCount >= 1 and e.wrongCount >= e.correctCount))")
	long countForPractice(UUID userId, Set<UUID> deckIds, Instant from, boolean hard);

	/** Tổng số từ và số "từ hay sai" của người dùng trong một truy vấn. */
	@Query("select new app.recallo.vocabulary.VocabularyApi$EntryCounts(count(e), "
			+ "coalesce(sum(case when e.wrongCount >= 1 and e.wrongCount >= e.correctCount then 1L else 0L end), 0L)) "
			+ "from Entry e where e.userId = :userId")
	VocabularyApi.EntryCounts countEntries(UUID userId);

}
