package app.recallo.vocabulary.web;

import java.text.Normalizer;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** DTO của API bộ từ / từ. */
public final class VocabularyDtos {

	private VocabularyDtos() {
	}

	/** NFC trước khi cắt khoảng trắng và đếm độ dài: tên NFD không lách được chỉ mục duy nhất. */
	private static String clean(String text) {
		return Normalizer.normalize(text, Normalizer.Form.NFC).strip();
	}

	public record DeckRequest(@Size(min = 1, max = 60, message = "Tên bộ từ cần 1–60 ký tự") String name,
			@Size(max = 300, message = "Mô tả tối đa 300 ký tự") String description) {

		public DeckRequest {
			// Thiếu tên cũng là sai độ dài (@Size bỏ qua null).
			name = name == null ? "" : clean(name);
			description = description == null ? "" : clean(description);
		}

	}

	/** {@code null} = giữ nguyên. */
	public record DeckPatch(@Size(min = 1, max = 60, message = "Tên bộ từ cần 1–60 ký tự") String name,
			@Size(max = 300, message = "Mô tả tối đa 300 ký tự") String description) {

		public DeckPatch {
			name = name == null ? null : clean(name);
			description = description == null ? null : clean(description);
		}

	}

	public record DeckResponse(UUID id, String name, String description, long entryCount, Instant createdAt,
			Instant updatedAt) {
	}

	/** Nội dung từ được kiểm tra bởi {@code EntryValidator} (không dùng Bean Validation cho en / vi / note). */
	public record EntryRequest(@NotNull(message = "Cần chọn bộ từ") UUID deckId, List<String> en, List<String> vi,
			String note) {
	}

	public record BulkItem(List<String> en, List<String> vi, String note) {
	}

	public record BulkEntryRequest(@NotNull(message = "Cần chọn bộ từ") UUID deckId, List<BulkItem> items) {
	}

	public record BulkEntryResponse(int created) {
	}

	/** {@code null} = giữ nguyên; đổi {@code deckId} là chuyển bộ. */
	public record EntryPatch(UUID deckId, List<String> en, List<String> vi, String note) {
	}

	public record EntryResponse(UUID id, UUID deckId, List<String> en, List<String> vi, String note,
			int correctCount, int wrongCount, Instant createdAt, Instant updatedAt) {
	}

	public record EntryRestoreRequest(@NotNull(message = "Thiếu id từ") UUID id,
			@NotNull(message = "Cần chọn bộ từ") UUID deckId, List<String> en, List<String> vi, String note,
			@Min(value = 0, message = "Số lần đúng không hợp lệ") int correctCount,
			@Min(value = 0, message = "Số lần sai không hợp lệ") int wrongCount,
			@NotNull(message = "Thiếu thời điểm tạo") Instant createdAt) {
	}

	public record EntryPage(List<EntryResponse> items, int page, int size, long totalItems, int totalPages) {
	}

	public record DuplicateRequest(List<String> en, UUID excludeEntryId) {
	}

	public record DuplicateResponse(UUID id, UUID deckId, String deckName, List<String> en, List<String> vi) {
	}

}
