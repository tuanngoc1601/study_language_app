package app.recallo.vocabulary.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import app.recallo.shared.Grade;
import app.recallo.shared.Ids;
import app.recallo.shared.Lang;
import app.recallo.shared.text.Text;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "entries")
public class Entry {

	public static final int MAX_ANSWERS = 20;

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Column(name = "deck_id", nullable = false)
	private UUID deckId;

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(name = "en", nullable = false, columnDefinition = "text[]")
	private List<String> en;

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(name = "vi", nullable = false, columnDefinition = "text[]")
	private List<String> vi;

	@Column(name = "note", nullable = false)
	private String note;

	@Column(name = "correct_count", nullable = false)
	private int correctCount;

	@Column(name = "wrong_count", nullable = false)
	private int wrongCount;

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(name = "en_keys", nullable = false, columnDefinition = "text[]")
	private List<String> enKeys;

	@Column(name = "search_text", nullable = false)
	private String searchText;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Entry() {
	}

	public static Entry create(UUID userId, UUID deckId, List<String> en, List<String> vi, String note, Instant now) {
		return restore(Ids.newId(), userId, deckId, en, vi, note, 0, 0, now, now);
	}

	/** Dựng lại từ đã có (hoàn tác xóa): giữ id, bộ đếm và thời điểm tạo; khóa tìm kiếm được tính lại. */
	public static Entry restore(UUID id, UUID userId, UUID deckId, List<String> en, List<String> vi, String note,
			int correctCount, int wrongCount, Instant createdAt, Instant updatedAt) {
		Entry entry = new Entry();
		entry.id = id;
		entry.userId = userId;
		entry.deckId = deckId;
		entry.correctCount = correctCount;
		entry.wrongCount = wrongCount;
		entry.createdAt = createdAt;
		entry.apply(en, vi, note, updatedAt);
		return entry;
	}

	public void update(List<String> en, List<String> vi, String note, Instant now) {
		apply(en, vi, note, now);
	}

	/** Ghi bộ đếm theo kết quả lần trả lời đầu: đúng +correct, sai +wrong, gần đúng không đổi. */
	public void recordGrade(Grade grade, Instant now) {
		switch (grade) {
			case CORRECT -> correctCount++;
			case WRONG -> wrongCount++;
			case NEAR -> {
				return;
			}
		}
		this.updatedAt = now;
	}

	/**
	 * "Tính là đúng": chỉnh bộ đếm theo lần trả lời đầu rồi thêm câu gõ vào đáp án của {@code lang} nếu chưa có
	 * (so theo {@link Text#normalize}) và bên đó còn dưới {@link #MAX_ANSWERS} đáp án.
	 */
	public void acceptAnswer(Lang lang, String typed, Optional<Grade> previousFirstGrade, Instant now) {
		previousFirstGrade.ifPresent(previous -> {
			if (previous == Grade.WRONG) {
				wrongCount = Math.max(0, wrongCount - 1);
				correctCount++;
			}
			else if (previous == Grade.NEAR) {
				correctCount++;
			}
		});
		List<String> cleaned = Text.cleanAnswers(List.of(typed == null ? "" : typed));
		if (!cleaned.isEmpty() && !Text.normalize(cleaned.get(0)).isEmpty()) {
			String answer = cleaned.get(0);
			List<String> side = new ArrayList<>(lang == Lang.EN ? en : vi);
			boolean exists = side.stream().anyMatch(a -> Text.normalize(a).equals(Text.normalize(answer)));
			if (!exists && side.size() < MAX_ANSWERS) {
				side.add(answer);
				apply(lang == Lang.EN ? side : en, lang == Lang.VI ? side : vi, note, now);
				return;
			}
		}
		this.updatedAt = now;
	}

	public void moveTo(UUID deckId, Instant now) {
		this.deckId = deckId;
		this.updatedAt = now;
	}

	private void apply(List<String> en, List<String> vi, String note, Instant now) {
		this.en = new ArrayList<>(en);
		this.vi = new ArrayList<>(vi);
		this.note = note;
		this.updatedAt = now;
		this.enKeys = en.stream().map(Text::normalize).filter(k -> !k.isEmpty()).distinct().toList();
		List<String> parts = new ArrayList<>(en);
		parts.addAll(vi);
		if (!note.isBlank()) {
			parts.add(note);
		}
		this.searchText = String.join("\n", parts.stream().map(Text::searchKey).toList());
	}

	public UUID getId() {
		return id;
	}

	public UUID getUserId() {
		return userId;
	}

	public UUID getDeckId() {
		return deckId;
	}

	public List<String> getEn() {
		return en;
	}

	public List<String> getVi() {
		return vi;
	}

	public String getNote() {
		return note;
	}

	public int getCorrectCount() {
		return correctCount;
	}

	public int getWrongCount() {
		return wrongCount;
	}

	public List<String> getEnKeys() {
		return enKeys;
	}

	public String getSearchText() {
		return searchText;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

}
