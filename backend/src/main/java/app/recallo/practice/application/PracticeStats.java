package app.recallo.practice.application;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.recallo.practice.PracticeApi;
import app.recallo.practice.persistence.PracticeSessionRepository;

@Service
@Transactional(readOnly = true)
class PracticeStats implements PracticeApi {

	private final PracticeSessionRepository sessions;

	PracticeStats(PracticeSessionRepository sessions) {
		this.sessions = sessions;
	}

	@Override
	public List<FinishedSession> recentFinished(UUID userId, int limit) {
		if (limit <= 0) {
			return List.of();
		}
		return sessions.findCounted(userId, PageRequest.of(0, limit))
			.map(s -> new FinishedSession(s.getId(), s.getScore(), s.getStartedAt()))
			.getContent();
	}

	@Override
	public List<LocalDate> practiceDays(UUID userId, ZoneId zone) {
		return sessions.findCountedStartedAt(userId)
			.stream()
			.map(at -> at.atZone(zone).toLocalDate())
			.distinct()
			.sorted(Comparator.reverseOrder())
			.toList();
	}

}
