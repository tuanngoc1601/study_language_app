package app.recallo.vocabulary.application;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.recallo.shared.web.ApiException;
import app.recallo.shared.web.NotFoundException;
import app.recallo.vocabulary.domain.Deck;
import app.recallo.vocabulary.persistence.DeckCount;
import app.recallo.vocabulary.persistence.DeckRepository;
import app.recallo.vocabulary.persistence.EntryRepository;
import app.recallo.vocabulary.web.VocabularyDtos.DeckPatch;
import app.recallo.vocabulary.web.VocabularyDtos.DeckRequest;
import app.recallo.vocabulary.web.VocabularyDtos.DeckResponse;

@Service
public class DeckService {

	static final int MAX_DECKS = 200;

	private final DeckRepository decks;

	private final EntryRepository entries;

	private final Clock clock;

	public DeckService(DeckRepository decks, EntryRepository entries, Clock clock) {
		this.decks = decks;
		this.entries = entries;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public List<DeckResponse> list(UUID userId) {
		Map<UUID, Long> counts = decks.countEntriesByDeck(userId)
			.stream()
			.collect(Collectors.toMap(DeckCount::deckId, DeckCount::count));
		return decks.findByUserIdOrderByCreatedAtAscIdAsc(userId)
			.stream()
			.map(d -> toResponse(d, counts.getOrDefault(d.getId(), 0L)))
			.toList();
	}

	@Transactional(readOnly = true)
	public DeckResponse get(UUID userId, UUID deckId) {
		Deck deck = requireOwned(userId, deckId);
		return toResponse(deck, entries.countByDeckIdAndUserId(deckId, userId));
	}

	@Transactional
	public DeckResponse create(UUID userId, DeckRequest request) {
		if (decks.countByUserId(userId) >= MAX_DECKS) {
			throw new ApiException(HttpStatus.CONFLICT, "DECK_LIMIT_REACHED", "Bạn đã có tối đa 200 bộ từ");
		}
		if (decks.existsByUserIdAndNameIgnoreCase(userId, request.name())) {
			throw nameTaken();
		}
		Deck deck = Deck.create(userId, request.name(), request.description(), clock.instant());
		return toResponse(saveAndFlush(deck), 0);
	}

	@Transactional
	public DeckResponse update(UUID userId, UUID deckId, DeckPatch patch) {
		Deck deck = requireOwned(userId, deckId);
		if (patch.name() != null) {
			// Đổi hoa / thường của chính tên hiện tại thì không tính là trùng.
			if (!patch.name().equalsIgnoreCase(deck.getName())
					&& decks.existsByUserIdAndNameIgnoreCase(userId, patch.name())) {
				throw nameTaken();
			}
			deck.rename(patch.name(), clock.instant());
		}
		if (patch.description() != null) {
			deck.describe(patch.description(), clock.instant());
		}
		return toResponse(saveAndFlush(deck), entries.countByDeckIdAndUserId(deckId, userId));
	}

	/** Xóa bộ từ; các từ trong bộ bị xóa theo (ON DELETE CASCADE). */
	@Transactional
	public void delete(UUID userId, UUID deckId) {
		decks.delete(requireOwned(userId, deckId));
		decks.flush();
	}

	/** Bộ từ của người dùng, hoặc 404 (cả khi thuộc người khác). */
	public Deck requireOwned(UUID userId, UUID deckId) {
		return decks.findByIdAndUserId(deckId, userId).orElseThrow(() -> new NotFoundException("DECK_NOT_FOUND"));
	}

	private Deck saveAndFlush(Deck deck) {
		try {
			return decks.saveAndFlush(deck);
		}
		catch (DataIntegrityViolationException e) {
			// Hai request cùng tạo / đổi sang một tên: chỉ mục duy nhất chặn request đến sau.
			throw nameTaken();
		}
	}

	private static ApiException nameTaken() {
		return new ApiException(HttpStatus.CONFLICT, "DECK_NAME_TAKEN", "Bạn đã có bộ từ tên này");
	}

	private static DeckResponse toResponse(Deck d, long entryCount) {
		return new DeckResponse(d.getId(), d.getName(), d.getDescription(), entryCount, d.getCreatedAt(),
				d.getUpdatedAt());
	}

}
