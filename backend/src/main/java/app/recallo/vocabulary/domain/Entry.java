package app.recallo.vocabulary.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import app.recallo.shared.Ids;
import app.recallo.shared.text.Text;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "entries")
public class Entry {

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
