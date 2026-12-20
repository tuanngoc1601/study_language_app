package app.recallo.practice.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import app.recallo.practice.domain.PracticeSession;
import app.recallo.practice.domain.SessionStatus;
import app.recallo.practice.persistence.PracticeSessionRepository;

/** Đóng các phiên luyện tập bỏ dở quá 24 giờ, tính điểm như khi người dùng bấm kết thúc. */
@Component
public class StaleSessionCloser {

	static final Duration MAX_OPEN = Duration.ofHours(24);

	private static final Logger log = LoggerFactory.getLogger(StaleSessionCloser.class);

	private final PracticeSessionRepository sessions;

	private final PracticeService practice;

	private final Clock clock;

	StaleSessionCloser(PracticeSessionRepository sessions, PracticeService practice, Clock clock) {
		this.sessions = sessions;
		this.practice = practice;
		this.clock = clock;
	}

	/** Trả về số phiên đã đóng; mỗi phiên một transaction, lỗi một phiên không chặn các phiên khác. */
	@Scheduled(fixedDelayString = "PT1H")
	public int closeStale() {
		Instant cutoff = clock.instant().minus(MAX_OPEN);
		List<UUID> ids = sessions.findByStatusAndStartedAtBefore(SessionStatus.IN_PROGRESS, cutoff)
			.stream()
			.map(PracticeSession::getId)
			.toList();
		int closed = 0;
		for (UUID id : ids) {
			try {
				if (practice.closeIfStale(id, cutoff)) {
					closed++;
				}
			}
			catch (RuntimeException ex) {
				log.warn("Không đóng được phiên luyện tập {}", id, ex);
			}
		}
		return closed;
	}

}
