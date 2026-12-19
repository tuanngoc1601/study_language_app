package app.recallo.identity.web;

import static app.recallo.identity.IdentityTestSupport.json;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;

import app.recallo.RecordingMailSender;
import app.recallo.TestcontainersConfig;
import app.recallo.identity.IdentityTestSupport;
import app.recallo.identity.IdentityTestSupport.CookieClient;
import app.recallo.identity.persistence.UserRepository;
import jakarta.mail.internet.MimeMessage;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({ TestcontainersConfig.class, RecordingMailSender.class })
// Không dùng IdentityTestSupport.as() ở đây (xem javadoc của nó).
class PasswordResetFlowTest {

	private static final Pattern LINK = Pattern.compile("http://localhost:5173/reset-password\\?token=[A-Za-z0-9_-]+");

	@LocalServerPort
	int port;

	@Autowired
	RecordingMailSender recorder;

	@Autowired
	UserRepository users;

	@Autowired
	PasswordEncoder encoder;

	@BeforeEach
	void setUp() {
		recorder.clear();
	}

	CookieClient device() {
		var client = new CookieClient(port);
		client.header("X-Forwarded-For", "198.51.100." + (int) (Math.random() * 250 + 1));
		return client;
	}

	static String emailBody(String email) {
		return "{\"email\":\"" + email + "\"}";
	}

	static String resetBody(String token, String password) {
		return "{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}";
	}

	static String loginBody(String email, String password) {
		return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
	}

	MimeMessage mailTo(String email, int nth) throws Exception {
		long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
		while (System.nanoTime() < deadline) {
			List<MimeMessage> found = new ArrayList<>();
			for (MimeMessage m : recorder.messages()) {
				if (m.getAllRecipients()[0].toString().equals(email)) {
					found.add(m);
				}
			}
			if (found.size() >= nth) {
				return found.get(nth - 1);
			}
			Thread.sleep(20);
		}
		throw new AssertionError("Không thấy email gửi tới " + email);
	}

	String tokenFromMail(String email, int nth) throws Exception {
		Matcher m = LINK.matcher(RegistrationFlowTest.text(mailTo(email, nth)));
		assertThat(m.find()).isTrue();
		String link = m.group();
		return link.substring(link.indexOf("token=") + 6);
	}

	String verifiedAccount(String email, String password) {
		IdentityTestSupport.verifiedUser(users, encoder, email, password);
		return email;
	}

	String requestToken(CookieClient client, String email) throws Exception {
		return requestToken(client, email, 1);
	}

	/** {@code nth}: thứ tự email trong hộp thư (email đăng ký đã chiếm thư đầu). */
	String requestToken(CookieClient client, String email, int nth) throws Exception {
		assertThat(client.post("/api/v1/auth/password/forgot", emailBody(email)).getStatusCode().value())
			.isEqualTo(202);
		return tokenFromMail(email, nth);
	}

	@Test
	void quen_mat_khau_luon_202_va_chi_gui_khi_ton_tai() throws Exception {
		var client = device();
		assertThat(client.post("/api/v1/auth/password/forgot", emailBody("khongco-forgot@gmail.com"))
			.getStatusCode().value()).isEqualTo(202);
		verifiedAccount("co-forgot@gmail.com", "matkhau123");
		assertThat(client.post("/api/v1/auth/password/forgot", emailBody(" Co-Forgot@Gmail.com "))
			.getStatusCode().value()).isEqualTo(202);
		assertThat(tokenFromMail("co-forgot@gmail.com", 1)).isNotBlank();
		Thread.sleep(500);
		assertThat(recorder.messages()).filteredOn(m -> {
			try {
				return m.getAllRecipients()[0].toString().equals("khongco-forgot@gmail.com");
			}
			catch (Exception e) {
				throw new IllegalStateException(e);
			}
		}).isEmpty();
		assertThat(client.post("/api/v1/auth/password/forgot", emailBody("khong-phai")).getStatusCode().value())
			.isEqualTo(400);
	}

	@Test
	void dat_lai_xong_dang_nhap_bang_mat_khau_moi_duoc_mat_khau_cu_khong() throws Exception {
		String email = verifiedAccount("doimk@gmail.com", "matkhaucu123");
		var client = device();
		String token = requestToken(client, email);
		var res = client.post("/api/v1/auth/password/reset", resetBody(token, "matkhaumoi123"));
		assertThat(res.getStatusCode().value()).as(res.getBody()).isEqualTo(200);
		assertThat(json(res)).containsEntry("email", email);
		assertThat(client.get("/api/v1/me").getStatusCode().value()).isEqualTo(200);

		var other = device();
		assertThat(other.post("/api/v1/auth/login", loginBody(email, "matkhaucu123")).getStatusCode().value())
			.isEqualTo(401);
		assertThat(other.post("/api/v1/auth/login", loginBody(email, "matkhaumoi123")).getStatusCode().value())
			.isEqualTo(200);
	}

	@Test
	void dat_lai_xac_minh_luon_tai_khoan_chua_xac_minh() throws Exception {
		String email = "chuaxm-reset@gmail.com";
		var client = device();
		client.post("/api/v1/auth/register", RegistrationFlowTest.reg(email, "matkhau123", "Ngọc"));
		assertThat(users.findByEmail(email).orElseThrow().isEmailVerified()).isFalse();
		String token = requestToken(client, email, 2);
		assertThat(client.post("/api/v1/auth/password/reset", resetBody(token, "matkhaumoi123")).getStatusCode()
			.value()).isEqualTo(200);
		assertThat(users.findByEmail(email).orElseThrow().isEmailVerified()).isTrue();
	}

	@Test
	void dat_lai_huy_phien_dang_nhap_o_thiet_bi_khac() throws Exception {
		String email = verifiedAccount("nhieuthietbi@gmail.com", "matkhaucu123");
		var deviceA = device();
		assertThat(deviceA.post("/api/v1/auth/login", loginBody(email, "matkhaucu123")).getStatusCode().value())
			.isEqualTo(200);
		assertThat(deviceA.get("/api/v1/me").getStatusCode().value()).isEqualTo(200);

		var deviceB = device();
		String token = requestToken(deviceB, email);
		assertThat(deviceB.post("/api/v1/auth/password/reset", resetBody(token, "matkhaumoi123")).getStatusCode()
			.value()).isEqualTo(200);

		assertThat(deviceA.get("/api/v1/me").getStatusCode().value()).isEqualTo(401);
		assertThat(deviceB.get("/api/v1/me").getStatusCode().value()).isEqualTo(200);
	}

	@Test
	void lien_ket_dat_lai_dung_lan_hai_bao_token_invalid() throws Exception {
		String email = verifiedAccount("lanhai-reset@gmail.com", "matkhaucu123");
		var client = device();
		String token = requestToken(client, email);
		assertThat(client.post("/api/v1/auth/password/reset", resetBody(token, "matkhaumoi123")).getStatusCode()
			.value()).isEqualTo(200);
		var second = device().post("/api/v1/auth/password/reset", resetBody(token, "matkhaukhac123"));
		assertThat(second.getStatusCode().value()).isEqualTo(400);
		assertThat(json(second)).containsEntry("code", "TOKEN_INVALID");
	}

	@Test
	void mat_khau_moi_qua_ngan_tra_400() throws Exception {
		String email = verifiedAccount("ngan-reset@gmail.com", "matkhaucu123");
		var client = device();
		String token = requestToken(client, email);
		var res = client.post("/api/v1/auth/password/reset", resetBody(token, "123"));
		assertThat(res.getStatusCode().value()).isEqualTo(400);
		assertThat(json(res)).containsEntry("code", "VALIDATION_FAILED");
		assertThat(res.getBody()).contains("Mật khẩu cần 8–128 ký tự");
		// Token chưa bị tiêu thụ vì validate thất bại trước.
		assertThat(client.post("/api/v1/auth/password/reset", resetBody(token, "matkhaumoi123")).getStatusCode()
			.value()).isEqualTo(200);
		var blank = client.post("/api/v1/auth/password/reset", resetBody("", "matkhaumoi123"));
		assertThat(blank.getStatusCode().value()).isEqualTo(400);
		assertThat(blank.getBody()).contains("Thiếu mã xác minh");
	}

	@Test
	void quen_mat_khau_lan_hai_trong_mot_phut_tra_429() throws Exception {
		verifiedAccount("limit-forgot@gmail.com", "matkhau123");
		var client = device();
		assertThat(client.post("/api/v1/auth/password/forgot", emailBody("limit-forgot@gmail.com")).getStatusCode()
			.value()).isEqualTo(202);
		var second = client.post("/api/v1/auth/password/forgot", emailBody(" LIMIT-forgot@gmail.com"));
		assertThat(second.getStatusCode().value()).isEqualTo(429);
		assertThat(json(second)).containsEntry("code", "RATE_LIMITED");
		assertThat(second.getHeaders().getFirst("Retry-After")).isNotNull();
	}

	@Test
	void quen_mat_khau_qua_20_lan_mot_ip_voi_email_khac_nhau_tra_429() {
		var client = new CookieClient(port);
		client.header("X-Forwarded-For", "192.0.2.77");
		for (int i = 0; i < 20; i++) {
			assertThat(client.post("/api/v1/auth/password/forgot", emailBody("ipforgot" + i + "@gmail.com"))
				.getStatusCode().value()).isEqualTo(202);
		}
		var blocked = client.post("/api/v1/auth/password/forgot", emailBody("ipforgot-moi@gmail.com"));
		assertThat(blocked.getStatusCode().value()).isEqualTo(429);
		assertThat(json(blocked)).containsEntry("code", "RATE_LIMITED");
		assertThat(Long.parseLong(blocked.getHeaders().getFirst("Retry-After"))).isPositive();
		// IP khác vẫn dùng được.
		client.header("X-Forwarded-For", "192.0.2.78");
		assertThat(client.post("/api/v1/auth/password/forgot", emailBody("ipforgot-moi@gmail.com"))
			.getStatusCode().value()).isEqualTo(202);
	}

	@Test
	void dat_lai_tu_trinh_duyet_da_dang_nhap_cung_tai_khoan_van_giu_phien_hien_tai() throws Exception {
		String email = verifiedAccount("cungtk-reset@gmail.com", "matkhaucu123");
		var deviceA = device();
		deviceA.post("/api/v1/auth/login", loginBody(email, "matkhaucu123"));
		var deviceB = device();
		deviceB.post("/api/v1/auth/login", loginBody(email, "matkhaucu123"));
		String token = requestToken(deviceB, email);
		assertThat(deviceB.post("/api/v1/auth/password/reset", resetBody(token, "matkhaumoi123")).getStatusCode()
			.value()).isEqualTo(200);
		assertThat(deviceB.get("/api/v1/me").getStatusCode().value()).isEqualTo(200);
		assertThat(deviceA.get("/api/v1/me").getStatusCode().value()).isEqualTo(401);
	}

	@Test
	void dat_lai_mat_khau_qua_72_byte_tra_400_va_token_van_dung_duoc() throws Exception {
		String email = verifiedAccount("dai-reset@gmail.com", "matkhaucu123");
		var client = device();
		String token = requestToken(client, email);
		var res = client.post("/api/v1/auth/password/reset", resetBody(token, "a".repeat(73)));
		assertThat(res.getStatusCode().value()).as(res.getBody()).isEqualTo(400);
		assertThat(json(res)).containsEntry("code", "VALIDATION_FAILED");
		assertThat(res.getBody()).contains("Mật khẩu quá dài");
		var vi = client.post("/api/v1/auth/password/reset", resetBody(token, "ệ".repeat(25)));
		assertThat(vi.getStatusCode().value()).isEqualTo(400);
		assertThat(client.post("/api/v1/auth/password/reset", resetBody(token, "a".repeat(72))).getStatusCode()
			.value()).isEqualTo(200);
	}
}
