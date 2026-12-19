package app.recallo.vocabulary.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import app.recallo.vocabulary.domain.Deck;

public interface DeckRepository extends JpaRepository<Deck, UUID> {

	List<Deck> findByUserIdOrderByCreatedAtAscIdAsc(UUID userId);

	Optional<Deck> findByIdAndUserId(UUID id, UUID userId);

	long countByUserId(UUID userId);

	boolean existsByUserIdAndNameIgnoreCase(UUID userId, String name);

	@Query("select new app.recallo.vocabulary.persistence.DeckCount(e.deckId, count(e)) "
			+ "from Entry e where e.userId = :userId group by e.deckId")
	List<DeckCount> countEntriesByDeck(UUID userId);

}
