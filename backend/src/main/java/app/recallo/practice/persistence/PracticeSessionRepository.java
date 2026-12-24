package app.recallo.practice.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import app.recallo.practice.domain.PracticeSession;
import app.recallo.practice.domain.SessionStatus;
import jakarta.persistence.LockModeType;

public interface PracticeSessionRepository extends JpaRepository<PracticeSession, UUID> {

	Optional<PracticeSession> findByIdAndUserId(UUID id, UUID userId);

	/** Khóa hàng phiên (chống trả lời đồng thời); chỉ phiên của người dùng. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select s from PracticeSession s where s.id = :id and s.userId = :userId")
	Optional<PracticeSession> lockOwned(@Param("id") UUID id, @Param("userId") UUID userId);

	/** Khóa hàng phiên theo id (job nền, không gắn người dùng). */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select s from PracticeSession s where s.id = :id")
	Optional<PracticeSession> lockById(@Param("id") UUID id);

	/** Phiên được tính: đã kết thúc và đã trả lời ít nhất một câu; mới nhất trước, id phá thế hòa. */
	@Query(value = "select s from PracticeSession s where s.userId = :userId and s.status = app.recallo.practice.domain.SessionStatus.FINISHED "
			+ "and s.answeredCount > 0 order by s.startedAt desc, s.id desc",
			countQuery = "select count(s) from PracticeSession s where s.userId = :userId "
					+ "and s.status = app.recallo.practice.domain.SessionStatus.FINISHED and s.answeredCount > 0")
	Page<PracticeSession> findCounted(@Param("userId") UUID userId, Pageable pageable);

	/** Thời điểm bắt đầu của mọi phiên được tính (để suy ra ngày học theo múi giờ người dùng). */
	@Query("select s.startedAt from PracticeSession s where s.userId = :userId "
			+ "and s.status = app.recallo.practice.domain.SessionStatus.FINISHED and s.answeredCount > 0")
	List<Instant> findCountedStartedAt(@Param("userId") UUID userId);

	List<PracticeSession> findByStatusAndStartedAtBefore(SessionStatus status, Instant before);

}
