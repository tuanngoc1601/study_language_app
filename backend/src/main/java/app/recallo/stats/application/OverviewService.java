package app.recallo.stats.application;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.recallo.practice.PracticeApi;
import app.recallo.shared.web.ValidationException;
import app.recallo.shared.web.ValidationException.FieldError;
import app.recallo.stats.domain.Streak;
import app.recallo.stats.web.StatsDtos.Overview;
import app.recallo.stats.web.StatsDtos.RecentScore;
import app.recallo.vocabulary.VocabularyApi;
import app.recallo.vocabulary.VocabularyApi.EntryCounts;

@Service
public class OverviewService {

	private static final int RECENT_SCORES = 7;

	private final PracticeApi practice;

	private final VocabularyApi vocabulary;

	private final Clock clock;

	OverviewService(PracticeApi practice, VocabularyApi vocabulary, Clock clock) {
		this.practice = practice;
		this.vocabulary = vocabulary;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public Overview overview(UUID userId, String timeZone) {
		ZoneId zone = parseZone(timeZone);
		LocalDate today = LocalDate.ofInstant(clock.instant(), zone);
		EntryCounts counts = vocabulary.countEntries(userId);
		int streak = Streak.days(practice.practiceDays(userId, zone), today);
		List<RecentScore> scores = new ArrayList<>(practice.recentFinished(userId, RECENT_SCORES)
			.stream()
			.map(s -> new RecentScore(s.id(), s.score(), s.startedAt()))
			.toList());
		Collections.reverse(scores);
		return new Overview(counts.total(), counts.hard(), streak, scores);
	}

	private static ZoneId parseZone(String timeZone) {
		try {
			if (timeZone != null && !timeZone.isBlank()) {
				return ZoneId.of(timeZone);
			}
		}
		catch (DateTimeException ex) {
			// rơi xuống báo lỗi
		}
		throw new ValidationException(List.of(new FieldError("timeZone", "Múi giờ không hợp lệ")));
	}

}
