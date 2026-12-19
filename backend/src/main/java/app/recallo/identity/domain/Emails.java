package app.recallo.identity.domain;

import java.util.Locale;

/** Chuẩn hóa email để cùng một địa chỉ luôn là cùng một tài khoản. */
public final class Emails {

	private Emails() {
	}

	public static String normalize(String raw) {
		return raw == null ? "" : raw.strip().toLowerCase(Locale.ROOT);
	}

}
