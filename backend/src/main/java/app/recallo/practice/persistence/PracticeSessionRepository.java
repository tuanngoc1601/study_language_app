package app.recallo.practice.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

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

	List<PracticeSession> findByStatusAndStartedAtBefore(SessionStatus status, Instant before);

}
