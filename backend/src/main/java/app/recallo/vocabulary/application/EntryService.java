package app.recallo.vocabulary.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.recallo.shared.text.Text;
import app.recallo.shared.web.ApiException;
import app.recallo.shared.web.NotFoundException;
import app.recallo.shared.web.ValidationException;
import app.recallo.shared.web.ValidationException.FieldError;
import app.recallo.vocabulary.application.EntryValidator.Cleaned;
import app.recallo.vocabulary.domain.Entry;
import app.recallo.vocabulary.domain.Deck;
import app.recallo.vocabulary.persistence.DeckRepository;
import app.recallo.vocabulary.persistence.EntryRepository;
import app.recallo.vocabulary.persistence.EntrySearchRepository;
import app.recallo.vocabulary.persistence.EntrySearchRepository.Sort;
import app.recallo.vocabulary.web.VocabularyDtos.BulkEntryRequest;
import app.recallo.vocabulary.web.VocabularyDtos.BulkEntryResponse;
import app.recallo.vocabulary.web.VocabularyDtos.BulkItem;
import app.recallo.vocabulary.web.VocabularyDtos.DuplicateRequest;
import app.recallo.vocabulary.web.VocabularyDtos.DuplicateResponse;
import app.recallo.vocabulary.web.VocabularyDtos.EntryPage;
import app.recallo.vocabulary.web.VocabularyDtos.EntryPatch;
import app.recallo.vocabulary.web.VocabularyDtos.EntryRequest;
import app.recallo.vocabulary.web.VocabularyDtos.EntryResponse;
import app.recallo.vocabulary.web.VocabularyDtos.EntryRestoreRequest;

@Service
public class EntryService {

	static final int DEFAULT_PAGE_SIZE = 50;

	static final int MAX_PAGE_SIZE = 100;

	static final int MAX_DUPLICATES = 10;

	static final int MAX_BULK_ITEMS = 500;

	static final int MAX_DUPLICATE_CHECK = 200;

	private final EntryRepository entries;

	private final EntrySearchRepository search;

	private final DeckRepository deckRepository;

	private final DeckService decks;

	private final Clock clock;

	public EntryService(EntryRepository entries, EntrySearchRepository search, DeckRepository deckRepository,
			DeckService decks, Clock clock) {
		this.entries = entries;
		this.search = search;
		this.deckRepository = deckRepository;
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

	/** Thêm nhiều từ: tất cả hoặc không; cả lô dùng chung một thời điểm tạo. */
	@Transactional
	public BulkEntryResponse createBulk(UUID userId, BulkEntryRequest request) {
		decks.requireOwned(userId, request.deckId());
		List<BulkItem> items = request.items() == null ? List.of() : request.items();
		if (items.isEmpty()) {
			throw new ValidationException(List.of(new FieldError("items", "Cần ít nhất một từ")));
		}
		if (items.size() > MAX_BULK_ITEMS) {
			throw new ValidationException(List.of(new FieldError("items", "Mỗi lần thêm tối đa 500 từ")));
		}
		List<FieldError> errors = new java.util.ArrayList<>();
		List<Cleaned> cleaned = new java.util.ArrayList<>(items.size());
		for (int i = 0; i < items.size(); i++) {
			BulkItem item = items.get(i);
			cleaned.add(item == null ? EntryValidator.validate(null, null, null, "items[" + i + "].", errors)
					: EntryValidator.validate(item.en(), item.vi(), item.note(), "items[" + i + "].", errors));
		}
		if (!errors.isEmpty()) {
			throw new ValidationException(errors);
		}
		Instant now = clock.instant();
		entries.saveAll(cleaned.stream()
			.map(c -> Entry.create(userId, request.deckId(), c.en(), c.vi(), c.note(), now))
			.toList());
		entries.flush();
		return new BulkEntryResponse(cleaned.size());
	}

	@Transactional(readOnly = true)
	public EntryPage list(UUID userId, UUID deckId, String q, String sortName, Integer page, Integer size) {
		List<FieldError> errors = new java.util.ArrayList<>();
		Sort sort = Sort.NEWEST;
		if (sortName != null && !sortName.isEmpty()) {
			try {
				sort = Sort.valueOf(sortName.toUpperCase(Locale.ROOT));
			}
			catch (IllegalArgumentException e) {
				errors.add(new FieldError("sort", "Cách sắp xếp không hợp lệ"));
			}
		}
		int pageNumber = page == null ? 0 : page;
		int pageSize = size == null ? DEFAULT_PAGE_SIZE : size;
		if (pageNumber < 0) {
			errors.add(new FieldError("page", "Trang không hợp lệ"));
		}
		if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
			errors.add(new FieldError("size", "Kích thước trang cần 1–100"));
		}
		if (!errors.isEmpty()) {
			throw new ValidationException(errors);
		}
		if (deckId != null) {
			decks.requireOwned(userId, deckId);
		}
		String folded = Text.searchKey(q);
		long total = search.count(userId, deckId, folded);
		long offset = (long) pageNumber * pageSize;
		List<EntryResponse> items = offset >= total ? List.of()
				: search.search(userId, deckId, folded, sort, (int) offset, pageSize)
					.stream()
					.map(EntryService::toResponse)
					.toList();
		return new EntryPage(items, pageNumber, pageSize, total, (int) ((total + pageSize - 1) / pageSize));
	}

	@Transactional(readOnly = true)
	public List<DuplicateResponse> findDuplicates(UUID userId, DuplicateRequest request) {
		if (request.en() != null && request.en().size() > MAX_DUPLICATE_CHECK) {
			throw new ValidationException(List.of(new FieldError("en", "Tối đa 200 đáp án mỗi lần kiểm tra")));
		}
		List<String> keys = request.en() == null ? List.of()
				: request.en().stream().map(Text::normalize).filter(k -> !k.isEmpty()).distinct().toList();
		if (keys.isEmpty()) {
			return List.of();
		}
		List<Entry> found = search.findDuplicates(userId, keys, request.excludeEntryId(), MAX_DUPLICATES);
		Map<UUID, String> deckNames = deckRepository
			.findAllById(found.stream().map(Entry::getDeckId).collect(Collectors.toSet()))
			.stream()
			.collect(Collectors.toMap(Deck::getId, Deck::getName));
		return found.stream()
			.map(e -> new DuplicateResponse(e.getId(), e.getDeckId(), deckNames.get(e.getDeckId()), e.getEn(),
					e.getVi()))
			.toList();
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
