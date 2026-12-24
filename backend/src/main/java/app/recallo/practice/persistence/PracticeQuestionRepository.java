package app.recallo.practice.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import app.recallo.practice.domain.PracticeQuestion;

public interface PracticeQuestionRepository extends JpaRepository<PracticeQuestion, UUID> {

	List<PracticeQuestion> findBySessionIdOrderByPosition(UUID sessionId);

	Optional<PracticeQuestion> findFirstBySessionIdAndQueueOrderNotNullOrderByQueueOrder(UUID sessionId);

	Optional<PracticeQuestion> findByIdAndSessionId(UUID id, UUID sessionId);

	@Query("select coalesce(max(q.queueOrder), -1) from PracticeQuestion q where q.sessionId = :sessionId")
	int maxQueueOrder(@Param("sessionId") UUID sessionId);

	long countBySessionIdAndQueueOrderIsNull(UUID sessionId);

}
