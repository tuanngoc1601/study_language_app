package app.recallo.vocabulary.persistence;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import app.recallo.vocabulary.domain.Entry;

public interface EntryRepository extends JpaRepository<Entry, UUID> {

	Optional<Entry> findByIdAndUserId(UUID id, UUID userId);

	long countByDeckIdAndUserId(UUID deckId, UUID userId);

}
