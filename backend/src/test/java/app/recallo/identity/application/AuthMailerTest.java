package app.recallo.identity.application;

import static java.time.Duration.ofMillis;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import app.recallo.RecordingMailSender;
import app.recallo.TestcontainersConfig;
import app.recallo.identity.IdentityProperties;
import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.MimeMessage;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@Import({ TestcontainersConfig.class, RecordingMailSender.class })
class AuthMailerTest {

	@Autowired
	AuthMailer mailer;

	@Autowired
	RecordingMailSender recorder;

	@Autowired
	PlatformTransactionManager txManager;

	@Autowired
	IdentityProperties props;

	TransactionTemplate tx;

	@BeforeEach
	void setUp() {
		recorder.clear();
		tx = new TransactionTemplate(txManager);
	}

	@Test
	void email_xac_minh_co_lien_ket_dung_va_tieng_viet() throws Exception {
		mailer.sendVerification("ngoc@gmail.com", "Ngọc", "tok123");
		var msg = recorder.awaitCount(1, ofSeconds(5)).get(0);
		assertThat(msg.getSubject()).isEqualTo("Xác minh email của bạn — Recallo");
		assertThat(msg.getFrom()[0].toString()).contains("no-reply@recallo.local");
		assertThat(msg.getAllRecipients()[0].toString()).isEqualTo("ngoc@gmail.com");
		assertThat(msg.getContent()).isInstanceOf(Multipart.class);
		assertThat(parts(msg, "text/plain")).contains("http://localhost:5173/verify-email?token=tok123",
				"Liên kết có hiệu lực trong 24 giờ.", "Ngọc", "Nếu bạn không yêu cầu, hãy bỏ qua email này.");
		assertThat(parts(msg, "text/html")).contains("http://localhost:5173/verify-email?token=tok123", "24 giờ",
				"Ngọc");
	}

	@Test
	void email_dat_lai_mat_khau_co_lien_ket_va_han_1_gio() throws Exception {
		mailer.sendPasswordReset("ngoc@gmail.com", "Ngọc", "abc-_xyz");
		var msg = recorder.awaitCount(1, ofSeconds(5)).get(0);
		assertThat(msg.getSubject()).isEqualTo("Đặt lại mật khẩu — Recallo");
		assertThat(parts(msg, "text/plain")).contains("http://localhost:5173/reset-password?token=abc-_xyz",
				"Liên kết có hiệu lực trong 1 giờ.", "Ngọc", "Nếu bạn không yêu cầu, hãy bỏ qua email này.");
		assertThat(parts(msg, "text/html")).contains("http://localhost:5173/reset-password?token=abc-_xyz",
				"1 giờ");
	}

	@Test
	void token_duoc_ma_hoa_url_va_ten_duoc_escape_trong_html() throws Exception {
		mailer.sendVerification("a@b.com", "<b>Ngọc</b>", "a+b/c=");
		var msg = recorder.awaitCount(1, ofSeconds(5)).get(0);
		assertThat(parts(msg, "text/plain")).contains("token=a%2Bb%2Fc%3D");
		assertThat(parts(msg, "text/html")).contains("token=a%2Bb%2Fc%3D").doesNotContain("<b>Ngọc</b>");
	}

	@Test
	void trong_transaction_bi_rollback_thi_khong_gui() {
		tx.execute(s -> {
			mailer.sendVerification("a@b.com", "A", "t");
			s.setRollbackOnly();
			return null;
		});
		assertThat(recorder.awaitCount(1, ofMillis(500))).isEmpty();
	}

	@Test
	void chi_gui_sau_khi_commit() {
		tx.execute(s -> {
			mailer.sendVerification("a@b.com", "A", "t");
			assertThat(recorder.awaitCount(1, ofMillis(300))).isEmpty();
			return null;
		});
		assertThat(recorder.awaitCount(1, ofSeconds(5))).hasSize(1);
	}

	@Test
	void loi_smtp_khong_nem_ra_ngoai() {
		recorder.failNext();
		assertThatCode(() -> mailer.sendVerification("a@b.com", "A", "t")).doesNotThrowAnyException();
		assertThat(recorder.awaitCount(1, ofMillis(500))).isEmpty();
		// email sau vẫn gửi được
		mailer.sendPasswordReset("a@b.com", "A", "t2");
		assertThat(recorder.awaitCount(1, ofSeconds(5))).hasSize(1);
	}

	@Test
	void hang_doi_day_thi_khong_nem_ra_ngoai_ca_trong_va_ngoai_transaction() throws Exception {
		var executor = AuthMailer.newExecutor(1, 1);
		var release = new CountDownLatch(1);
		try {
			Runnable block = () -> {
				try {
					release.await();
				}
				catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			};
			executor.execute(block); // chiếm luồng
			executor.execute(block); // chiếm hàng đợi
			var saturated = new AuthMailer(recorder, props, executor);

			assertThatCode(() -> saturated.sendVerification("a@b.com", "A", "t")).doesNotThrowAnyException();
			assertThatCode(() -> tx.execute(s -> {
				saturated.sendPasswordReset("a@b.com", "A", "t");
				return null;
			})).doesNotThrowAnyException();
			assertThat(recorder.awaitCount(1, ofMillis(300))).isEmpty();
		}
		finally {
			release.countDown();
			executor.shutdown();
		}
	}

	private static String parts(Part part, String mime) throws Exception {
		var out = new StringBuilder();
		collect(part, mime, out);
		return out.toString();
	}

	private static void collect(Part part, String mime, StringBuilder out) throws Exception {
		if (part.isMimeType("multipart/*")) {
			Multipart mp = (Multipart) part.getContent();
			for (int i = 0; i < mp.getCount(); i++) {
				BodyPart bp = mp.getBodyPart(i);
				collect(bp, mime, out);
			}
		}
		else if (part.isMimeType(mime)) {
			out.append(part.getContent());
		}
	}

}
