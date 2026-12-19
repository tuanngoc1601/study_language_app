package app.recallo.vocabulary.web;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.recallo.identity.AuthUser;
import app.recallo.vocabulary.application.EntryService;
import app.recallo.vocabulary.web.VocabularyDtos.BulkEntryRequest;
import app.recallo.vocabulary.web.VocabularyDtos.BulkEntryResponse;
import app.recallo.vocabulary.web.VocabularyDtos.DuplicateRequest;
import app.recallo.vocabulary.web.VocabularyDtos.DuplicateResponse;
import app.recallo.vocabulary.web.VocabularyDtos.EntryPage;
import app.recallo.vocabulary.web.VocabularyDtos.EntryPatch;
import app.recallo.vocabulary.web.VocabularyDtos.EntryRequest;
import app.recallo.vocabulary.web.VocabularyDtos.EntryResponse;
import app.recallo.vocabulary.web.VocabularyDtos.EntryRestoreRequest;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;

@RestController
class EntryController {

	private final EntryService entries;

	EntryController(EntryService entries) {
		this.entries = entries;
	}

	@PostMapping("/api/v1/entries")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(operationId = "createEntry")
	EntryResponse create(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody EntryRequest request) {
		return entries.create(user.id(), request);
	}

	@PostMapping("/api/v1/entries/bulk")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(operationId = "bulkCreateEntries")
	BulkEntryResponse createBulk(@AuthenticationPrincipal AuthUser user,
			@Valid @RequestBody BulkEntryRequest request) {
		return entries.createBulk(user.id(), request);
	}

	@GetMapping("/api/v1/entries")
	@Operation(operationId = "listEntries")
	EntryPage list(@AuthenticationPrincipal AuthUser user, @RequestParam(required = false) UUID deckId,
			@RequestParam(required = false) String q, @RequestParam(required = false) String sort,
			@RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
		return entries.list(user.id(), deckId, q, sort, page, size);
	}

	@PostMapping("/api/v1/entries/duplicates")
	@Operation(operationId = "findDuplicateEntries")
	List<DuplicateResponse> duplicates(@AuthenticationPrincipal AuthUser user,
			@RequestBody DuplicateRequest request) {
		return entries.findDuplicates(user.id(), request);
	}

	@PostMapping("/api/v1/entries/restore")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(operationId = "restoreEntry")
	EntryResponse restore(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody EntryRestoreRequest request) {
		return entries.restore(user.id(), request);
	}

	@GetMapping("/api/v1/entries/{id}")
	@Operation(operationId = "getEntry")
	EntryResponse get(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
		return entries.get(user.id(), id);
	}

	@PatchMapping("/api/v1/entries/{id}")
	@Operation(operationId = "updateEntry")
	EntryResponse update(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
			@RequestBody EntryPatch patch) {
		return entries.update(user.id(), id, patch);
	}

	@DeleteMapping("/api/v1/entries/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(operationId = "deleteEntry")
	void delete(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
		entries.delete(user.id(), id);
	}

}
