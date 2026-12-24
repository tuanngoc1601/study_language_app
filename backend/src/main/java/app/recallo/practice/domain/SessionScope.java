package app.recallo.practice.domain;

import app.recallo.shared.Scope;

/** Phạm vi của phiên; {@code RETRY} là phiên "Luyện lại câu sai" (không chọn từ theo phạm vi). */
public enum SessionScope {
	TODAY, WEEK, ALL, HARD, RETRY;

	public String code() {
		return name().toLowerCase(java.util.Locale.ROOT);
	}

	public static SessionScope fromCode(String code) {
		for (SessionScope scope : values()) {
			if (scope.code().equals(code)) {
				return scope;
			}
		}
		throw new IllegalArgumentException("Unknown scope: " + code);
	}

	public Scope toScope() {
		return switch (this) {
			case TODAY -> Scope.TODAY;
			case WEEK -> Scope.WEEK;
			case ALL -> Scope.ALL;
			case HARD -> Scope.HARD;
			case RETRY -> throw new IllegalStateException("RETRY has no vocabulary scope");
		};
	}
}
