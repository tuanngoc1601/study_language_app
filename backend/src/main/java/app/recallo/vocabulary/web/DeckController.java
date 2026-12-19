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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.recallo.identity.AuthUser;
import app.recallo.vocabulary.application.DeckService;
import app.recallo.vocabulary.web.VocabularyDtos.DeckPatch;
import app.recallo.vocabulary.web.VocabularyDtos.DeckRequest;
import app.recallo.vocabulary.web.VocabularyDtos.DeckResponse;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;

@RestController
class DeckController {

	private final DeckService decks;

	DeckController(DeckService decks) {
		this.decks = decks;
	}

	@GetMapping("/api/v1/decks")
	@Operation(operationId = "listDecks")
	List<DeckResponse> list(@AuthenticationPrincipal AuthUser user) {
		return decks.list(user.id());
	}

	@PostMapping("/api/v1/decks")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(operationId = "createDeck")
	DeckResponse create(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody DeckRequest request) {
		return decks.create(user.id(), request);
	}

	@GetMapping("/api/v1/decks/{id}")
	@Operation(operationId = "getDeck")
	DeckResponse get(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
		return decks.get(user.id(), id);
	}

	@PatchMapping("/api/v1/decks/{id}")
	@Operation(operationId = "updateDeck")
	DeckResponse update(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
			@Valid @RequestBody DeckPatch patch) {
		return decks.update(user.id(), id, patch);
	}

	@DeleteMapping("/api/v1/decks/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(operationId = "deleteDeck")
	void delete(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
		decks.delete(user.id(), id);
	}

}
