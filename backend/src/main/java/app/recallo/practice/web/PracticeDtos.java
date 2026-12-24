package app.recallo.practice.web;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** DTO của API luyện tập; mã chuỗi giống cột DB ({@code vi-en}, {@code in_progress}, ...). */
public final class PracticeDtos {

	private PracticeDtos() {
	}

	/** Có {@code sourceSessionId} thì là "Luyện lại câu sai" và bỏ qua các field khác. */
	public record CreateSessionRequest(List<UUID> deckIds, String scope, String direction, Integer limit,
			String timeZone, UUID sourceSessionId) {
	}

	public record AnswerRequest(String typed) {
	}

	public record CandidateCount(long count) {
	}

	public record QuestionView(UUID id, int position, String direction, List<String> prompt) {
	}

	public record DiffPartView(String text, boolean changed) {
	}

	/**
	 * {@code typed} / {@code answer}: các đoạn của câu đã gõ và của đáp án gần nhất (đã chuẩn hóa);
	 * {@code answerIndex}: vị trí đáp án gốc đó trong {@code answers} của phản hồi.
	 */
	public record DiffView(List<DiffPartView> typed, List<DiffPartView> answer, int answerIndex) {
	}

	/** {@code diff} chỉ có khi gần đúng. */
	public record FeedbackView(UUID questionId, String typed, String grade, DiffView diff, List<String> answers,
			boolean firstAttempt) {
	}

	public record ResultView(UUID questionId, int position, String direction, List<String> prompt,
			List<String> answers, String firstTyped, String firstGrade) {
	}

	/**
	 * Trạng thái phiên: {@code current} là câu đang hỏi (null khi xong), {@code feedback} chỉ có sau khi trả lời,
	 * {@code results} chỉ có khi phiên đã kết thúc,
	 * {@code finishedAt} null khi đang làm.
	 */
	public record SessionState(UUID id, String status, String direction, String scope, int questionCount,
			int answeredCount, int doneCount, Integer score, QuestionView current, FeedbackView feedback,
			List<ResultView> results, List<UUID> deckIds, Instant startedAt, Instant finishedAt) {
	}

	/** Một dòng trong lịch sử: phiên đã kết thúc và có ít nhất một câu được trả lời. */
	public record SessionSummary(UUID id, String direction, String scope, List<UUID> deckIds, int questionCount,
			int answeredCount, int score, Instant startedAt, Instant finishedAt) {
	}

	public record SessionSummaryPage(List<SessionSummary> items, int page, int size, long totalItems, int totalPages) {
	}

}
