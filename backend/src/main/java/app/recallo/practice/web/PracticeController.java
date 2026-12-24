package app.recallo.practice.web;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.recallo.identity.AuthUser;
import app.recallo.practice.application.PracticeService;
import app.recallo.practice.web.PracticeDtos.AnswerRequest;
import app.recallo.practice.web.PracticeDtos.CandidateCount;
import app.recallo.practice.web.PracticeDtos.CreateSessionRequest;
import app.recallo.practice.web.PracticeDtos.SessionState;
import app.recallo.practice.web.PracticeDtos.SessionSummaryPage;
import io.swagger.v3.oas.annotations.Operation;

@RestController
class PracticeController {

	private final PracticeService practice;

	PracticeController(PracticeService practice) {
		this.practice = practice;
	}

	@PostMapping("/api/v1/practice-sessions")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(operationId = "createPracticeSession")
	SessionState create(@AuthenticationPrincipal AuthUser user, @RequestBody CreateSessionRequest request) {
		return practice.create(user.id(), request);
	}

	@GetMapping("/api/v1/practice-sessions")
	@Operation(operationId = "listPracticeSessions")
	SessionSummaryPage list(@AuthenticationPrincipal AuthUser user, @RequestParam(required = false) Integer page,
			@RequestParam(required = false) Integer size) {
		return practice.list(user.id(), page, size);
	}

	@GetMapping("/api/v1/practice-sessions/candidates")
	@Operation(operationId = "countPracticeCandidates")
	CandidateCount candidates(@AuthenticationPrincipal AuthUser user,
			@RequestParam(required = false) List<UUID> deckIds, @RequestParam(required = false) String scope,
			@RequestParam(required = false) String timeZone) {
		return new CandidateCount(practice.countCandidates(user.id(), deckIds, scope, timeZone));
	}

	@GetMapping("/api/v1/practice-sessions/{id}")
	@Operation(operationId = "getPracticeSession")
	SessionState get(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
		return practice.get(user.id(), id);
	}

	@PostMapping("/api/v1/practice-sessions/{id}/questions/{qid}/answers")
	@Operation(operationId = "answerPracticeQuestion")
	SessionState answer(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id, @PathVariable UUID qid,
			@RequestBody AnswerRequest request) {
		return practice.answer(user.id(), id, qid, request.typed());
	}

	@PostMapping("/api/v1/practice-sessions/{id}/questions/{qid}/accept")
	@Operation(operationId = "acceptPracticeAnswer")
	SessionState accept(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id, @PathVariable UUID qid) {
		return practice.accept(user.id(), id, qid);
	}

	@PostMapping("/api/v1/practice-sessions/{id}/next")
	@Operation(operationId = "nextPracticeQuestion")
	SessionState next(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
		return practice.next(user.id(), id);
	}

	@PostMapping("/api/v1/practice-sessions/{id}/finish")
	@Operation(operationId = "finishPracticeSession")
	SessionState finish(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
		return practice.finish(user.id(), id);
	}

}
