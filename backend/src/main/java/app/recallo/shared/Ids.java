package app.recallo.shared;

import com.github.f4b6a3.uuid.UuidCreator;
import java.util.UUID;

/** Sinh khóa chính UUIDv7 (tăng dần theo thời gian). */
public final class Ids {

	private Ids() {
	}

	public static UUID newId() {
		return UuidCreator.getTimeOrderedEpoch();
	}

}
