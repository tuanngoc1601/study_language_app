package app.recallo.shared.web;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;

/**
 * Giới hạn số lần thao tác theo khóa (ví dụ {@code login:<ip>:<email>}).
 * Lưu trong bộ nhớ của một tiến trình — đổi sang Redis khi chạy nhiều bản sao.
 * Khóa không dùng quá {@link #IDLE_TTL} (dài hơn cửa sổ dài nhất đang dùng: 1 giờ) bị xóa, và số khóa bị chặn
 * ở {@link #MAX_KEYS}, để script gửi email ngẫu nhiên không làm phình bộ nhớ.
 */
@Component
public class RateLimiter {

	static final Duration IDLE_TTL = Duration.ofHours(2);

	static final long MAX_KEYS = 100_000;

	private final Cache<String, Bucket> buckets;

	public RateLimiter() {
		this(Ticker.systemTicker(), MAX_KEYS);
	}

	RateLimiter(Ticker ticker, long maxKeys) {
		this.buckets = Caffeine.newBuilder()
			.expireAfterAccess(IDLE_TTL)
			.maximumSize(maxKeys)
			.ticker(ticker)
			.executor(Runnable::run)
			.build();
	}

	/**
	 * Tiêu một lượt của {@code key}; giới hạn của khóa được cố định ở lần gọi đầu tiên.
	 * @throws ApiException 429 {@code RATE_LIMITED} kèm số giây cần chờ khi đã hết lượt
	 */
	public void check(String key, Bandwidth... limits) {
		Bucket bucket = buckets.get(key, k -> {
			var builder = Bucket.builder();
			for (Bandwidth limit : limits) {
				builder.addLimit(limit);
			}
			return builder.build();
		});
		ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
		if (!probe.isConsumed()) {
			long seconds = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill() + 999_999_999L));
			throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
					"Bạn thao tác quá nhiều lần. Vui lòng thử lại sau.", seconds);
		}
	}

	/** Số khóa đang giữ (sau khi dọn các khóa hết hạn) — dùng trong test. */
	long size() {
		buckets.cleanUp();
		return buckets.estimatedSize();
	}

}
