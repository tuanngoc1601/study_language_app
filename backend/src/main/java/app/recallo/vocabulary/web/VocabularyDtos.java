package app.recallo.vocabulary.web;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.Size;

/** DTO của API bộ từ / từ. */
public final class VocabularyDtos {

	private VocabularyDtos() {
	}

	public record DeckRequest(@Size(min = 1, max = 60, message = "Tên bộ từ cần 1–60 ký tự") String name,
			@Size(max = 300, message = "Mô tả tối đa 300 ký tự") String description) {

		public DeckRequest {
			// Thiếu tên cũng là sai độ dài (@Size bỏ qua null).
			name = name == null ? "" : name.strip();
			description = description == null ? "" : description.strip();
		}

	}

	/** {@code null} = giữ nguyên. */
	public record DeckPatch(@Size(min = 1, max = 60, message = "Tên bộ từ cần 1–60 ký tự") String name,
			@Size(max = 300, message = "Mô tả tối đa 300 ký tự") String description) {

		public DeckPatch {
			name = name == null ? null : name.strip();
			description = description == null ? null : description.strip();
		}

	}

	public record DeckResponse(UUID id, String name, String description, long entryCount, Instant createdAt,
			Instant updatedAt) {
	}

}
