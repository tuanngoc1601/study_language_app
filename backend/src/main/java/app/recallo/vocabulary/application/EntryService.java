package app.recallo.vocabulary.application;

import java.time.Clock;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.recallo.shared.web.ApiException;
import app.recallo.shared.web.NotFoundException;
import app.recallo.vocabulary.application.EntryValidator.Cleaned;
import app.recallo.vocabulary.domain.Entry;
import app.recallo.vocabulary.persistence.EntryRepository;
import app.recallo.vocabulary.web.VocabularyDtos.EntryPatch;
import app.recallo.vocabulary.web.VocabularyDtos.EntryRequest;
import app.recallo.vocabulary.web.VocabularyDtos.EntryResponse;
import app.recallo.vocabulary.web.VocabularyDtos.EntryRestoreRequest;

@Service
public class EntryService {

	private final EntryRepository entries;

	private final DeckService decks;

	private final Clock clock;

	public EntryService(EntryRepository entries, DeckService decks, Clock clock) {
		this.entries = entries;
		this.decks = decks;
		this.clock = clock;
	}

	@Transactional
	public EntryResponse create(UUID userId, EntryRequest request) {
		decks.requireOwned(userId, request.deckId());
		Cleaned c = EntryValidator.validateOrThrow(request.en(), request.vi(), request.note());
		Entry entry = Entry.create(userId, request.deckId(), c.en(), c.vi(), c.note(), clock.instant());
		return toResponse(entries.saveAndFlush(entry));
	}

	@Transactional(readOnly = true)
	public EntryResponse get(UUID userId, UUID id) {
		return toResponse(requireOwned(userId, id));
	}

	@Transactional
	public EntryResponse update(UUID userId, UUID id, EntryPatch patch) {
		Entry entry = requireOwned(userId, id);
		if (patch.deckId() != null) {
			decks.requireOwned(userId, patch.deckId());
		}
		Cleaned c = EntryValidator.validateOrThrow(patch.en() != null ? patch.en() : entry.getEn(),
				patch.vi() != null ? patch.vi() : entry.getVi(), patch.note() != null ? patch.note() : entry.getNote());
		entry.update(c.en(), c.vi(), c.note(), clock.instant());
		if (patch.deckId() != null && !patch.deckId().equals(entry.getDeckId())) {
			entry.moveTo(patch.deckId(), clock.instant());
		}
		return toResponse(entries.saveAndFlush(entry));
	}

	@Transactional
	public void delete(UUID userId, UUID id) {
		entries.delete(requireOwned(userId, id));
		entries.flush();
	}

	/** Hoàn tác xóa: dựng lại từ với id, bộ đếm và thời điểm tạo cũ. */
	@Transactional
	public EntryResponse restore(UUID userId, EntryRestoreRequest request) {
		decks.requireOwned(userId, request.deckId());
		Cleaned c = EntryValidator.validateOrThrow(request.en(), request.vi(), request.note());
		// Id đã tồn tại (của bất kỳ ai) đều trả 409 chung, không lộ dữ liệu người khác.
		if (entries.existsById(request.id())) {
			throw exists();
		}
		Entry entry = Entry.restore(request.id(), userId, request.deckId(), c.en(), c.vi(), c.note(),
				request.correctCount(), request.wrongCount(), request.createdAt(), clock.instant());
		try {
			return toResponse(entries.saveAndFlush(entry));
		}
		catch (DataIntegrityViolationException e) {
			throw exists();
		}
	}

	public Entry requireOwned(UUID userId, UUID id) {
		return entries.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("ENTRY_NOT_FOUND"));
	}

	private static ApiException exists() {
		return new ApiException(HttpStatus.CONFLICT, "ENTRY_EXISTS", "Từ này đã được khôi phục");
	}

	static EntryResponse toResponse(Entry e) {
		return new EntryResponse(e.getId(), e.getDeckId(), e.getEn(), e.getVi(), e.getNote(), e.getCorrectCount(),
				e.getWrongCount(), e.getCreatedAt(), e.getUpdatedAt());
	}

}
