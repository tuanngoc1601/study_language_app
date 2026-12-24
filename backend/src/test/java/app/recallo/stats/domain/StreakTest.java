package app.recallo.stats.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

class StreakTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 24);

	private static List<LocalDate> days(int... dayOfMonth) {
		return java.util.Arrays.stream(dayOfMonth).mapToObj(d -> LocalDate.of(2026, 12, d)).toList();
	}

	@Test
	void noDaysIsZero() {
		assertThat(Streak.days(List.of(), TODAY)).isZero();
	}

	@Test
	void countsBackFromToday() {
		assertThat(Streak.days(days(24, 23, 22), TODAY)).isEqualTo(3);
	}

	@Test
	void countsFromYesterdayWhenNotYetToday() {
		assertThat(Streak.days(days(23, 22), TODAY)).isEqualTo(2);
	}

	@Test
	void stopsAtFirstGap() {
		assertThat(Streak.days(days(24, 23, 21, 20), TODAY)).isEqualTo(2);
	}

	@Test
	void oldDaysOnlyIsZero() {
		assertThat(Streak.days(days(22, 21), TODAY)).isZero();
	}

	@Test
	void ignoresOrder() {
		assertThat(Streak.days(days(22, 24, 23), TODAY)).isEqualTo(3);
	}

}
