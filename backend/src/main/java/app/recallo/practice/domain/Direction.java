package app.recallo.practice.domain;

import app.recallo.shared.Lang;

/** Chiều hỏi: {@code vi-en} hỏi nghĩa tiếng Việt, đáp tiếng Anh; {@code en-vi} ngược lại; {@code mix} ngẫu nhiên. */
public enum Direction {
	VI_EN("vi-en"), EN_VI("en-vi"), MIX("mix");

	private final String code;

	Direction(String code) {
		this.code = code;
	}

	public String code() {
		return code;
	}

	public static Direction fromCode(String code) {
		for (Direction direction : values()) {
			if (direction.code.equals(code)) {
				return direction;
			}
		}
		throw new IllegalArgumentException("Unknown direction: " + code);
	}

	/** Ngôn ngữ của đáp án; {@code MIX} chưa có chiều cụ thể nên không hợp lệ. */
	public Lang answerLang() {
		return switch (this) {
			case VI_EN -> Lang.EN;
			case EN_VI -> Lang.VI;
			case MIX -> throw new IllegalStateException("MIX has no answer language");
		};
	}
}
