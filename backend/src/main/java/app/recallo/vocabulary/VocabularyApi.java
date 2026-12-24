package app.recallo.vocabulary;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import app.recallo.shared.Grade;
import app.recallo.shared.Lang;
import app.recallo.shared.Scope;

/**
 * API công khai của module từ vựng cho module luyện tập. Mọi method chạy trong transaction của người gọi.
 */
public interface VocabularyApi {

	/** Từ ở dạng chỉ đọc dành cho luyện tập. */
	record PracticeEntry(UUID id, List<String> en, List<String> vi) {
	}

	/** Số từ của người dùng: tổng và "từ hay sai" (wrong &gt;= 1 và wrong &gt;= correct). */
	record EntryCounts(long total, long hard) {
	}

	/** Từ của {@code userId} trong các bộ của {@code userId}, theo phạm vi; thứ tự không cam kết. */
	List<PracticeEntry> findForPractice(UUID userId, Set<UUID> deckIds, Scope scope, ZoneId zone, Instant now);

	long countForPractice(UUID userId, Set<UUID> deckIds, Scope scope, ZoneId zone, Instant now);

	/** Đếm từ của người dùng trong một truy vấn; không có từ thì {@code (0, 0)}. */
	EntryCounts countEntries(UUID userId);

	/** Bỏ qua id không có hoặc của người khác. */
	List<PracticeEntry> findByIds(UUID userId, Collection<UUID> entryIds);

	/** Cập nhật bộ đếm theo kết quả lần trả lời đầu; từ không có thì không làm gì. */
	void recordFirstGrade(UUID userId, UUID entryId, Grade grade);

	/**
	 * "Tính là đúng": thêm câu gõ vào đáp án của từ (nếu chưa có và còn chỗ) và chỉnh bộ đếm theo lần trả lời đầu;
	 * từ không có thì không làm gì.
	 */
	void acceptAnswer(UUID userId, UUID entryId, Lang lang, String typed, Optional<Grade> previousFirstGrade);

}
