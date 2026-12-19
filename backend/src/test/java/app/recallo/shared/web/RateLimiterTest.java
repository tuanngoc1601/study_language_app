package app.recallo.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import io.github.bucket4j.Bandwidth;

class RateLimiterTest {

	private final RateLimiter limiter = new RateLimiter();

	private static Bandwidth threePerMinute() {
		return Bandwidth.builder().capacity(3).refillIntervally(3, Duration.ofMinutes(1)).build();
	}

	@Test
	void cho_phep_den_gioi_han_roi_nem_429() {
		for (int i = 0; i < 3; i++) {
			limiter.check("k", threePerMinute());
		}

		assertThatThrownBy(() -> limiter.check("k", threePerMinute()))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.status()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
				assertThat(ex.code()).isEqualTo("RATE_LIMITED");
				assertThat(ex.getMessage()).isEqualTo("Bạn thao tác quá nhiều lần. Vui lòng thử lại sau.");
				assertThat(ex.retryAfterSeconds()).isBetween(1L, 60L);
			});
	}

	@Test
	void khoa_khac_nhau_dem_rieng() {
		for (int i = 0; i < 3; i++) {
			limiter.check("a", threePerMinute());
		}

		limiter.check("b", threePerMinute());
		assertThatThrownBy(() -> limiter.check("a", threePerMinute())).isInstanceOf(ApiException.class);
	}

	@Test
	void nhieu_gioi_han_cung_luc_ap_dung_gioi_han_chat_nhat() {
		Bandwidth onePerMinute = Bandwidth.builder().capacity(1).refillIntervally(1, Duration.ofMinutes(1)).build();
		Bandwidth fivePerHour = Bandwidth.builder().capacity(5).refillIntervally(5, Duration.ofHours(1)).build();

		limiter.check("m", onePerMinute, fivePerHour);

		assertThatThrownBy(() -> limiter.check("m", onePerMinute, fivePerHour)).isInstanceOf(ApiException.class);
	}

	@Test
	void khoa_khong_dung_qua_2_gio_bi_xoa_khoi_bo_nho() {
		AtomicLong nanos = new AtomicLong();
		var limiter = new RateLimiter(nanos::get, 100);
		Bandwidth onePerDay = Bandwidth.builder().capacity(1).refillIntervally(1, Duration.ofDays(1)).build();
		limiter.check("idle", onePerDay);
		assertThat(limiter.size()).isEqualTo(1);

		nanos.addAndGet(Duration.ofHours(2).plusSeconds(1).toNanos());

		assertThat(limiter.size()).isZero();
		// Bucket cũ đã bị bỏ nên khóa được tính lại từ đầu.
		limiter.check("idle", onePerDay);
	}

	@Test
	void so_khoa_bi_gioi_han_boi_kich_thuoc_toi_da() {
		var limiter = new RateLimiter(System::nanoTime, 5);
		for (int i = 0; i < 50; i++) {
			limiter.check("key-" + i, threePerMinute());
		}
		assertThat(limiter.size()).isLessThanOrEqualTo(5);
	}

}
