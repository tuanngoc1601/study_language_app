package app.recallo.vocabulary.persistence;

import java.util.UUID;

public record DeckCount(UUID deckId, long count) {
}
