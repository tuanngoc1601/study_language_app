package app.recallo.practice.application;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.recallo.practice.domain.Direction;
import app.recallo.practice.domain.PickedQuestion;
import app.recallo.practice.domain.PracticeQuestion;
import app.recallo.practice.domain.PracticeSession;
import app.recallo.practice.domain.QuestionPicker;
import app.recallo.practice.domain.SessionScope;
import app.recallo.practice.domain.grading.Diff;
import app.recallo.practice.domain.grading.DiffPart;
import app.recallo.practice.domain.grading.GradeResult;
import app.recallo.practice.domain.grading.Grader;
import app.recallo.practice.domain.grading.RetryQueue;
import app.recallo.practice.persistence.PracticeQuestionRepository;
import app.recallo.practice.persistence.PracticeSessionRepository;
import app.recallo.practice.web.PracticeDtos.CreateSessionRequest;
import app.recallo.practice.web.PracticeDtos.DiffPartView;
import app.recallo.practice.web.PracticeDtos.DiffView;
import app.recallo.practice.web.PracticeDtos.FeedbackView;
import app.recallo.practice.web.PracticeDtos.QuestionView;
import app.recallo.practice.web.PracticeDtos.ResultView;
import app.recallo.practice.web.PracticeDtos.SessionState;
import app.recallo.practice.web.PracticeDtos.SessionSummary;
import app.recallo.practice.web.PracticeDtos.SessionSummaryPage;
import app.recallo.shared.Grade;
import app.recallo.shared.Scope;
import app.recallo.shared.text.Text;
import app.recallo.shared.web.ApiException;
import app.recallo.shared.web.RateLimiter;
import app.recallo.shared.web.ValidationException;
import app.recallo.shared.web.ValidationException.FieldError;
import app.recallo.vocabulary.VocabularyApi;
import app.recallo.vocabulary.VocabularyApi.PracticeEntry;
import io.github.bucket4j.Bandwidth;

@Service
public class PracticeService {

	static final int MAX_DECKS = 200;

	static final int MAX_TYPED = 200;

	/** Gửi câu trả lời và "Tính là đúng" dùng chung một thùng: 120 lần / phút / người dùng. */
	private static final Bandwidth ANSWER_LIMIT = Bandwidth.builder()
		.capacity(120)
		.refillIntervally(120, Duration.ofMinutes(1))
		.build();

	private static final Set<Integer> LIMITS = Set.of(5, 10, 20);

	private final PracticeSessionRepository sessions;

	private final PracticeQuestionRepository questions;

	private final VocabularyApi vocabulary;

	private final Clock clock;

	private final RandomGenerator random;

	private final RateLimiter rateLimiter;

	PracticeService(PracticeSessionRepository sessions, PracticeQuestionRepository questions,
			VocabularyApi vocabulary, Clock clock, RandomGenerator random, RateLimiter rateLimiter) {
		this.rateLimiter = rateLimiter;
		this.sessions = sessions;
		this.questions = questions;
		this.vocabulary = vocabulary;
		this.clock = clock;
		this.random = random;
	}

	@Transactional
	public SessionState create(UUID userId, CreateSessionRequest request) {
		Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS); // khớp độ chính xác của Postgres
		PracticeSession session;
		List<PickedQuestion> picked;
		if (request.sourceSessionId() != null) {
			RetryPlan plan = planRetry(userId, request.sourceSessionId());
			session = PracticeSession.create(userId, plan.direction(), SessionScope.RETRY, List.of(),
					request.sourceSessionId(), plan.questions().size(), now);
			picked = plan.questions();
		}
		else {
			List<FieldError> errors = new ArrayList<>();
			Set<UUID> deckIds = validateDeckIds(request.deckIds(), errors);
			Scope scope = parseScope(request.scope(), errors);
			Direction direction = parseDirection(request.direction(), errors);
			if (request.limit() != null && !LIMITS.contains(request.limit())) {
				errors.add(new FieldError("limit", "Số câu không hợp lệ"));
			}
			ZoneId zone = parseZone(request.timeZone(), errors);
			if (!errors.isEmpty()) {
				throw new ValidationException(errors);
			}
			List<PracticeEntry> entries = vocabulary.findForPractice(userId, deckIds, scope, zone, now);
			if (entries.isEmpty()) {
				throw noEntries();
			}
			picked = QuestionPicker.pick(entries, direction, request.limit(), random);
			session = PracticeSession.create(userId, direction, SessionScope.valueOf(scope.name()),
					List.copyOf(deckIds), null, picked.size(), now);
		}
		sessions.save(session);
		List<PracticeQuestion> saved = new ArrayList<>();
		for (int i = 0; i < picked.size(); i++) {
			PickedQuestion item = picked.get(i);
			boolean viToEn = item.direction() == Direction.VI_EN;
			saved.add(PracticeQuestion.create(session.getId(), item.entry().id(), i, item.direction(),
					viToEn ? item.entry().vi() : item.entry().en(), viToEn ? item.entry().en() : item.entry().vi()));
		}
		questions.saveAll(saved);
		return toState(session, saved);
	}

	@Transactional(readOnly = true)
	public SessionSummaryPage list(UUID userId, Integer page, Integer size) {
		int pageNumber = page == null ? 0 : page;
		int pageSize = size == null ? 20 : size;
		List<FieldError> errors = new ArrayList<>();
		if (pageNumber < 0) {
			errors.add(new FieldError("page", "Trang không hợp lệ"));
		}
		if (pageSize < 1 || pageSize > 100) {
			errors.add(new FieldError("size", "Kích thước trang cần 1–100"));
		}
		if (!errors.isEmpty()) {
			throw new ValidationException(errors);
		}
		Page<PracticeSession> result = sessions.findCounted(userId,
				PageRequest.of(pageNumber, pageSize));
		List<SessionSummary> items = result.getContent()
			.stream()
			.map(s -> new SessionSummary(s.getId(), s.getDirection().code(), s.getScope().code(), s.getDeckIds(),
					s.getQuestionCount(), s.getAnsweredCount(), s.getScore(), s.getStartedAt(), s.getFinishedAt()))
			.toList();
		return new SessionSummaryPage(items, pageNumber, pageSize, result.getTotalElements(), result.getTotalPages());
	}

	@Transactional(readOnly = true)
	public SessionState get(UUID userId, UUID sessionId) {
		PracticeSession session = sessions.findByIdAndUserId(sessionId, userId).orElseThrow(PracticeService::sessionNotFound);
		return toState(session, questions.findBySessionIdOrderByPosition(session.getId()));
	}

	@Transactional(readOnly = true)
	public long countCandidates(UUID userId, List<UUID> deckIds, String scope, String timeZone) {
		List<FieldError> errors = new ArrayList<>();
		Set<UUID> decks = validateDeckIds(deckIds, errors);
		Scope parsedScope = parseScope(scope, errors);
		ZoneId zone = parseZone(timeZone, errors);
		if (!errors.isEmpty()) {
			throw new ValidationException(errors);
		}
		return vocabulary.countForPractice(userId, decks, parsedScope, zone, clock.instant());
	}

	// ---- Trả lời, tính là đúng, câu tiếp, kết thúc ----
	// Mỗi method khóa hàng phiên (PESSIMISTIC_WRITE) đến hết transaction nên các thao tác trên cùng phiên tuần tự hóa;
	// câu hỏi chỉ được đọc SAU khi giữ khóa để thấy trạng thái mới nhất.

	@Transactional
	public SessionState answer(UUID userId, UUID sessionId, UUID questionId, String typed) {
		PracticeSession session = lockActive(userId, sessionId);
		PracticeQuestion question = findQuestion(session, questionId);
		requireCurrent(session, question);
		if (question.isAwaitingNext()) {
			throw new ApiException(HttpStatus.CONFLICT, "ALREADY_ANSWERED", "Câu này đã được trả lời");
		}
		String text = typed == null ? "" : typed;
		if (text.codePointCount(0, text.length()) > MAX_TYPED) {
			throw new ValidationException(List.of(new FieldError("typed", "Câu trả lời tối đa 200 ký tự")));
		}
		rateLimiter.check("practice:" + userId, ANSWER_LIMIT);
		GradeResult result = question.answer(text);
		if (question.isFirstAttempt()) {
			session.recordAnswered();
			if (question.getEntryId() != null) {
				vocabulary.recordFirstGrade(userId, question.getEntryId(), result.grade());
			}
		}
		return stateOf(session);
	}

	@Transactional
	public SessionState accept(UUID userId, UUID sessionId, UUID questionId) {
		PracticeSession session = lockActive(userId, sessionId);
		PracticeQuestion question = findQuestion(session, questionId);
		requireCurrent(session, question);
		if (!question.isAwaitingNext() || question.getLastGrade() == Grade.CORRECT) {
			throw new ApiException(HttpStatus.CONFLICT, "NOTHING_TO_ACCEPT", "Không có câu trả lời để tính là đúng");
		}
		rateLimiter.check("practice:" + userId, ANSWER_LIMIT);
		String lastTyped = question.getLastTyped();
		List<String> cleaned = Text.cleanAnswers(List.of(lastTyped));
		Optional<Grade> previous = question.accept(cleaned.isEmpty() ? null : cleaned.getFirst());
		if (question.getEntryId() != null) {
			vocabulary.acceptAnswer(userId, question.getEntryId(), question.getDirection().answerLang(), lastTyped,
					previous);
		}
		return stateOf(session);
	}

	@Transactional
	public SessionState next(UUID userId, UUID sessionId) {
		PracticeSession session = lockActive(userId, sessionId);
		PracticeQuestion current = questions.findFirstBySessionIdAndQueueOrderNotNullOrderByQueueOrder(session.getId())
			.orElse(null);
		if (current != null) {
			if (!current.isAwaitingNext()) {
				throw new ApiException(HttpStatus.CONFLICT, "NOT_ANSWERED", "Hãy trả lời câu hiện tại trước");
			}
			if (RetryQueue.askAgain(current.isFirstAttempt(), current.getLastGrade())) {
				current.advance(questions.maxQueueOrder(session.getId()) + 1);
			}
			else {
				current.complete();
			}
		}
		List<PracticeQuestion> all = questions.findBySessionIdOrderByPosition(session.getId());
		if (all.stream().noneMatch(q -> q.getQueueOrder() != null)) {
			finishLocked(session, all);
		}
		return toState(session, all);
	}

	@Transactional
	public SessionState finish(UUID userId, UUID sessionId) {
		PracticeSession session = sessions.lockOwned(sessionId, userId).orElseThrow(PracticeService::sessionNotFound);
		List<PracticeQuestion> all = questions.findBySessionIdOrderByPosition(session.getId());
		if (!session.isFinished()) {
			finishLocked(session, all);
		}
		return toState(session, all);
	}

	/**
	 * Đóng phiên bỏ dở (job nền): khóa hàng, kiểm tra lại trạng thái / thời điểm bắt đầu rồi kết thúc.
	 * Trả true nếu phiên được đóng.
	 */
	@Transactional
	public boolean closeIfStale(UUID sessionId, Instant cutoff) {
		PracticeSession session = sessions.lockById(sessionId).orElse(null);
		if (session == null || session.isFinished() || !session.getStartedAt().isBefore(cutoff)) {
			return false;
		}
		finishLocked(session);
		return true;
	}

	/** Kết thúc phiên đang giữ khóa, tự nạp câu hỏi. */
	void finishLocked(PracticeSession session) {
		finishLocked(session, questions.findBySessionIdOrderByPosition(session.getId()));
	}

	/** Kết thúc phiên đang giữ khóa: điểm chỉ tính các câu đã trả lời. */
	private void finishLocked(PracticeSession session, List<PracticeQuestion> all) {
		List<Grade> firstGrades = all.stream().map(PracticeQuestion::getFirstGrade).filter(g -> g != null).toList();
		session.finish(Grader.sessionScore(firstGrades), clock.instant().truncatedTo(ChronoUnit.MICROS));
	}

	private PracticeSession lockActive(UUID userId, UUID sessionId) {
		PracticeSession session = sessions.lockOwned(sessionId, userId).orElseThrow(PracticeService::sessionNotFound);
		if (session.isFinished()) {
			throw new ApiException(HttpStatus.CONFLICT, "SESSION_FINISHED", "Phiên luyện tập đã kết thúc");
		}
		return session;
	}

	private PracticeQuestion findQuestion(PracticeSession session, UUID questionId) {
		return questions.findByIdAndSessionId(questionId, session.getId())
			.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QUESTION_NOT_FOUND", "Không tìm thấy câu hỏi"));
	}

	private void requireCurrent(PracticeSession session, PracticeQuestion question) {
		UUID currentId = questions.findFirstBySessionIdAndQueueOrderNotNullOrderByQueueOrder(session.getId())
			.map(PracticeQuestion::getId)
			.orElse(null);
		if (!question.getId().equals(currentId)) {
			throw new ApiException(HttpStatus.CONFLICT, "NOT_CURRENT_QUESTION", "Đây không phải câu đang hỏi");
		}
	}

	private SessionState stateOf(PracticeSession session) {
		return toState(session, questions.findBySessionIdOrderByPosition(session.getId()));
	}

	// ---- Luyện lại câu sai ----

	private record RetryPlan(Direction direction, List<PickedQuestion> questions) {
	}

	private RetryPlan planRetry(UUID userId, UUID sourceId) {
		PracticeSession source = sessions.findByIdAndUserId(sourceId, userId).orElseThrow(PracticeService::sessionNotFound);
		List<PracticeQuestion> wrong = questions.findBySessionIdOrderByPosition(source.getId())
			.stream()
			.filter(q -> q.getEntryId() != null
					&& (q.getFirstGrade() == Grade.WRONG || q.getFirstGrade() == Grade.NEAR))
			.toList();
		Map<UUID, PracticeEntry> fresh = vocabulary
			.findByIds(userId, wrong.stream().map(PracticeQuestion::getEntryId).toList())
			.stream()
			.collect(Collectors.toMap(PracticeEntry::id, Function.identity()));
		List<PickedQuestion> picked = wrong.stream()
			.filter(q -> fresh.containsKey(q.getEntryId()))
			.map(q -> new PickedQuestion(fresh.get(q.getEntryId()), q.getDirection()))
			.toList();
		if (picked.isEmpty()) {
			throw noEntries();
		}
		return new RetryPlan(source.getDirection(), QuestionPicker.shuffle(picked, random));
	}

	// ---- Validation ----

	private static Set<UUID> validateDeckIds(Collection<UUID> deckIds, List<FieldError> errors) {
		Set<UUID> unique = deckIds == null ? Set.of() : new LinkedHashSet<>(deckIds);
		if (unique.isEmpty()) {
			errors.add(new FieldError("deckIds", "Chọn ít nhất một bộ từ"));
		}
		else if (unique.size() > MAX_DECKS) {
			errors.add(new FieldError("deckIds", "Tối đa 200 bộ từ"));
		}
		return unique;
	}

	private static Scope parseScope(String scope, List<FieldError> errors) {
		for (Scope candidate : Scope.values()) {
			if (candidate.name().toLowerCase(java.util.Locale.ROOT).equals(scope)) {
				return candidate;
			}
		}
		errors.add(new FieldError("scope", "Phạm vi không hợp lệ"));
		return null;
	}

	private static Direction parseDirection(String direction, List<FieldError> errors) {
		try {
			return Direction.fromCode(direction);
		}
		catch (IllegalArgumentException ex) {
			errors.add(new FieldError("direction", "Chiều hỏi không hợp lệ"));
			return null;
		}
	}

	private static ZoneId parseZone(String timeZone, List<FieldError> errors) {
		try {
			if (timeZone != null && !timeZone.isBlank()) {
				return ZoneId.of(timeZone);
			}
		}
		catch (DateTimeException ex) {
			// rơi xuống báo lỗi
		}
		errors.add(new FieldError("timeZone", "Múi giờ không hợp lệ"));
		return null;
	}

	// ---- Dựng trạng thái ----

	static ApiException sessionNotFound() {
		return new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "Không tìm thấy phiên luyện tập");
	}

	static ApiException noEntries() {
		return new ApiException(HttpStatus.CONFLICT, "NO_ENTRIES", "Không có từ phù hợp với lựa chọn này");
	}

	static SessionState toState(PracticeSession session, List<PracticeQuestion> all) {
		PracticeQuestion current = all.stream()
			.filter(q -> q.getQueueOrder() != null)
			.min(java.util.Comparator.comparingInt(PracticeQuestion::getQueueOrder))
			.orElse(null);
		int done = (int) all.stream().filter(q -> q.getQueueOrder() == null).count();
		List<ResultView> results = session.isFinished() ? all.stream().map(PracticeService::toResult).toList()
				: List.of();
		return new SessionState(session.getId(), session.getStatus().code(), session.getDirection().code(),
				session.getScope().code(), session.getQuestionCount(), session.getAnsweredCount(), done,
				session.getScore(), current == null ? null : toQuestionView(current),
				current != null && current.isAwaitingNext() ? toFeedback(current) : null, results,
				session.getDeckIds(), session.getStartedAt(), session.getFinishedAt());
	}

	static QuestionView toQuestionView(PracticeQuestion q) {
		return new QuestionView(q.getId(), q.getPosition(), q.getDirection().code(), q.getPrompt());
	}

	/** Phản hồi của lần trả lời gần nhất; diff dựng lại từ câu gõ khi gần đúng. */
	static FeedbackView toFeedback(PracticeQuestion q) {
		DiffView diff = null;
		if (q.getLastGrade() == Grade.NEAR) {
			diff = Grader.grade(q.getLastTyped(), q.getAnswers(), q.getDirection().answerLang())
				.diff()
				.map(PracticeService::toDiffView)
				.orElse(null);
		}
		return new FeedbackView(q.getId(), q.getLastTyped(), q.getLastGrade().name().toLowerCase(java.util.Locale.ROOT),
				diff, q.getAnswers(), q.isFirstAttempt());
	}

	static DiffView toDiffView(Diff diff) {
		return new DiffView(diff.typed().stream().map(PracticeService::toPart).toList(),
				diff.answer().stream().map(PracticeService::toPart).toList(), diff.answerIndex());
	}

	private static DiffPartView toPart(DiffPart part) {
		return new DiffPartView(part.text(), part.changed());
	}

	private static ResultView toResult(PracticeQuestion q) {
		return new ResultView(q.getId(), q.getPosition(), q.getDirection().code(), q.getPrompt(), q.getAnswers(),
				q.getFirstTyped(),
				q.getFirstGrade() == null ? null : q.getFirstGrade().name().toLowerCase(java.util.Locale.ROOT));
	}

}
