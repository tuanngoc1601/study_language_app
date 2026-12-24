package app.recallo.practice;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

/**
 * API công khai của module luyện tập cho module thống kê. "Phiên được tính" = đã kết thúc và đã trả lời ít nhất một
 * câu. Mọi method chạy trong transaction của người gọi.
 */
public interface PracticeApi {

	/** Phiên được tính ở dạng chỉ đọc. */
	record FinishedSession(UUID id, int score, Instant startedAt) {
	}

	/** Phiên được tính của người dùng, mới nhất trước, tối đa {@code limit}. */
	List<FinishedSession> recentFinished(UUID userId, int limit);

	/** Ngày (theo {@code zone}) của {@code started_at} các phiên được tính; không trùng, giảm dần. */
	List<LocalDate> practiceDays(UUID userId, ZoneId zone);

}
