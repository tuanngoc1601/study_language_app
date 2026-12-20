package app.recallo.practice.domain;

public enum SessionStatus {
	IN_PROGRESS("in_progress"), FINISHED("finished");

	private final String code;

	SessionStatus(String code) {
		this.code = code;
	}

	public String code() {
		return code;
	}

	public static SessionStatus fromCode(String code) {
		for (SessionStatus status : values()) {
			if (status.code.equals(code)) {
				return status;
			}
		}
		throw new IllegalArgumentException("Unknown status: " + code);
	}
}
