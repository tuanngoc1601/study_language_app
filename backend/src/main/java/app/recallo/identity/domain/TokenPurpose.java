package app.recallo.identity.domain;

/** Mục đích của token một lần; cột lưu dạng chữ thường (verify_email, reset_password). */
public enum TokenPurpose {

	VERIFY_EMAIL, RESET_PASSWORD;

	public String dbValue() {
		return name().toLowerCase(java.util.Locale.ROOT);
	}

	static TokenPurpose fromDb(String value) {
		return valueOf(value.toUpperCase(java.util.Locale.ROOT));
	}

}
