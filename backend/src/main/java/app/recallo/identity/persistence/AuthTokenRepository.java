package app.recallo.identity.persistence;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import app.recallo.identity.domain.AuthToken;
import app.recallo.identity.domain.TokenPurpose;

public interface AuthTokenRepository extends JpaRepository<AuthToken, UUID> {

	Optional<AuthToken> findByTokenHash(byte[] tokenHash);

	/** Đánh dấu đã dùng mọi token chưa dùng của người này với mục đích này; trả về số token bị hủy. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("update AuthToken t set t.usedAt = :now where t.userId = :userId and t.purpose = :purpose and t.usedAt is null")
	int invalidateActive(@Param("userId") UUID userId, @Param("purpose") TokenPurpose purpose, @Param("now") Instant now);

	/** Đánh dấu đã dùng nguyên tử; trả về 1 nếu token còn chưa dùng, 0 nếu đã bị dùng trước đó. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("update AuthToken t set t.usedAt = :now where t.id = :id and t.usedAt is null")
	int markUsedIfUnused(@Param("id") UUID id, @Param("now") Instant now);

}
