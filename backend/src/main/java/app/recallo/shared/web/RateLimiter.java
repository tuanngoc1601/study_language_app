package app.recallo.shared.web;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;

/**
 * Giới hạn số lần thao tác theo khóa (ví dụ {@code login:<ip>:<email>}).
 * Lưu trong bộ nhớ của một tiến trình — đổi sang Redis khi chạy nhiều bản sao.
 */
@Component
public class RateLimiter {

	private final ConcurrentMap<String, Bucket> buckets = new ConcurrentHashMap<>();

	/**
	 * Tiêu một lượt của {@code key}; giới hạn của khóa được cố định ở lần gọi đầu tiên.
	 * @throws ApiException 429 {@code RATE_LIMITED} kèm số giây cần chờ khi đã hết lượt
	 */
	public void check(String key, Bandwidth... limits) {
		Bucket bucket = buckets.computeIfAbsent(key, k -> {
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

}
