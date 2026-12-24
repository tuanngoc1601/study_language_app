package app.recallo.stats.domain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** Chuỗi ngày học liên tiếp (hàm thuần). */
public final class Streak {

	private Streak() {
	}

	/**
	 * Số ngày liền nhau có phiên, đếm lùi từ {@code today}; nếu hôm nay chưa học thì đếm từ hôm qua; không có cả hai
	 * thì 0. {@code practiceDays} không trùng, thứ tự bất kỳ.
	 */
	public static int days(Collection<LocalDate> practiceDays, LocalDate today) {
		Set<LocalDate> set = new HashSet<>(practiceDays);
		LocalDate cursor = set.contains(today) ? today : today.minusDays(1);
		int count = 0;
		while (set.contains(cursor)) {
			count++;
			cursor = cursor.minusDays(1);
		}
		return count;
	}

}
