package app.recallo.stats.web;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class StatsDtos {

	private StatsDtos() {
	}

	public record RecentScore(UUID sessionId, int score, Instant startedAt) {
	}

	/** {@code recentScores}: tối đa 7, cũ nhất trước. */
	public record Overview(long entryCount, long hardCount, int streakDays, List<RecentScore> recentScores) {
	}

}
