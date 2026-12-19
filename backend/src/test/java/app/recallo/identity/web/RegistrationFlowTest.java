package app.recallo.identity.web;

import static app.recallo.identity.IdentityTestSupport.json;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import app.recallo.RecordingMailSender;
import app.recallo.TestcontainersConfig;
import app.recallo.identity.UserRegistered;
import app.recallo.identity.IdentityTestSupport.CookieClient;
import app.recallo.identity.application.RegistrationService;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.identity.web.AuthDtos.RegisterRequest;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.MimeMessage;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({ TestcontainersConfig.class, RecordingMailSender.class })
@RecordApplicationEvents
// Không dùng IdentityTestSupport.as() ở đây (xem javadoc của nó).
class RegistrationFlowTest {

	private static final Pattern LINK = Pattern.compile("http://localhost:5173/verify-email\\?token=[A-Za-z0-9_-]+");

	@LocalServerPort
	int port;

	@Autowired
	RecordingMailSender recorder;

	@Autowired
	UserRepository users;

	@Autowired
	RegistrationService registration;

	@Autowired
	ApplicationEvents events;

	CookieClient client;

	@BeforeEach
	void setUp() {
		recorder.clear();
		client = new CookieClient(port);
		// Mỗi test một IP riêng để không dính giới hạn 10 lần / giờ / IP.
		client.header("X-Forwarded-For", "203.0.113." + (int) (Math.random() * 250 + 1));
	}

	static String reg(String email, String password, String name) {
		return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\",\"displayName\":\"" + name + "\"}";
	}

	static String text(Part part) throws Exception {
		Object content = part.getContent();
		if (content instanceof Multipart multipart) {
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < multipart.getCount(); i++) {
				sb.append(text(multipart.getBodyPart(i)));
			}
			return sb.toString();
		}
		return content.toString();
	}

	static String linkIn(MimeMessage message) throws Exception {
		Matcher m = LINK.matcher(text(message));
		assertThat(m.find()).isTrue();
		return m.group();
	}

	static String tokenOf(String link) {
		return link.substring(link.indexOf("token=") + 6);
	}

	/** Email gửi bất đồng bộ nên có thể lẫn thư của test khác: luôn lọc theo người nhận. */
	MimeMessage mailTo(String email, int nth) throws Exception {
		long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
		while (System.nanoTime() < deadline) {
			List<MimeMessage> found = new java.util.ArrayList<>();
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

	String registerAndGetToken(String email) throws Exception {
		assertThat(client.post("/api/v1/auth/register", reg(email, "matkhau123", "Ngọc")).getStatusCode().value())
			.isEqualTo(201);
		return tokenOf(linkIn(mailTo(email, 1)));
	}

	String verifyBody(String token) {
		return "{\"token\":\"" + token + "\"}";
	}

	@Test
	void dang_ky_gui_email_xac_minh_chua_dang_nhap() throws Exception {
		var res = client.post("/api/v1/auth/register", reg("Ngoc.Reg@Gmail.com", "matkhau123", " Ngọc "));
		assertThat(res.getStatusCode().value()).as(res.getBody()).isEqualTo(201);
		assertThat(json(res)).containsEntry("email", "ngoc.reg@gmail.com");
		assertThat(linkIn(mailTo("ngoc.reg@gmail.com", 1)))
			.startsWith("http://localhost:5173/verify-email?token=");
		var user = users.findByEmail("ngoc.reg@gmail.com").orElseThrow();
		assertThat(user.getDisplayName()).isEqualTo("Ngọc");
		assertThat(user.isEmailVerified()).isFalse();
		assertThat(client.sessionId()).isNull();
		assertThat(client.get("/api/v1/me").getStatusCode().value()).isEqualTo(401);
	}

	@Test
	void dang_ky_phat_su_kien_user_registered() {
		events.clear();
		registration.register(new RegisterRequest("event@gmail.com", "matkhau123", "Sự kiện"));
		var id = users.findByEmail("event@gmail.com").orElseThrow().getId();
		assertThat(events.stream(UserRegistered.class).toList()).containsExactly(new UserRegistered(id));
	}

	@Test
	void dang_ky_trung_email_khac_hoa_tra_409() {
		client.post("/api/v1/auth/register", reg("trung@gmail.com", "matkhau123", "A"));
		var res = client.post("/api/v1/auth/register", reg(" TRUNG@Gmail.com ", "matkhau123", "B"));
		assertThat(res.getStatusCode().value()).isEqualTo(409);
		assertThat(json(res)).containsEntry("code", "EMAIL_TAKEN").containsEntry("detail", "Email này đã được đăng ký");
	}

	@Test
	@SuppressWarnings("unchecked")
	void du_lieu_sai_tra_400_kem_loi_tung_truong() {
		var res = client.post("/api/v1/auth/register", reg("abc", "123", ""));
		assertThat(res.getStatusCode().value()).isEqualTo(400);
		assertThat(json(res)).containsEntry("code", "VALIDATION_FAILED");
		var errors = (List<Map<String, Object>>) json(res).get("errors");
		assertThat(errors).extracting(e -> e.get("field") + "=" + e.get("message"))
			.contains("email=Email không hợp lệ", "password=Mật khẩu cần 8–128 ký tự",
					"displayName=Tên hiển thị cần 1–60 ký tự");
		// Tên chỉ toàn khoảng trắng cũng không hợp lệ sau khi strip.
		assertThat(client.post("/api/v1/auth/register", reg("blank@gmail.com", "matkhau123", "   ")).getStatusCode()
			.value()).isEqualTo(400);
	}

	@Test
	void xac_minh_dang_nhap_luon_va_lan_hai_bao_token_invalid() throws Exception {
		String token = registerAndGetToken("xacminh@gmail.com");
		var ok = client.post("/api/v1/auth/verify-email", verifyBody(token));
		assertThat(ok.getStatusCode().value()).as(ok.getBody()).isEqualTo(200);
		assertThat(json(ok)).containsEntry("email", "xacminh@gmail.com");
		assertThat(users.findByEmail("xacminh@gmail.com").orElseThrow().isEmailVerified()).isTrue();
		assertThat(client.get("/api/v1/me").getStatusCode().value()).isEqualTo(200);

		var again = new CookieClient(port);
		var second = again.post("/api/v1/auth/verify-email", verifyBody(token));
		assertThat(second.getStatusCode().value()).isEqualTo(400);
		assertThat(json(second)).containsEntry("code", "TOKEN_INVALID");
		var missing = again.post("/api/v1/auth/verify-email", "{\"token\":\"\"}");
		assertThat(missing.getStatusCode().value()).isEqualTo(400);
		assertThat(json(missing)).containsEntry("code", "VALIDATION_FAILED");
	}

	@Test
	void sau_xac_minh_dang_nhap_bang_mat_khau_duoc() throws Exception {
		String email = "sauxm@gmail.com";
		String before = client.post("/api/v1/auth/register", reg(email, "matkhau123", "Ngọc")).getBody();
		assertThat(before).isNotNull();
		var denied = client.post("/api/v1/auth/login", "{\"email\":\"" + email + "\",\"password\":\"matkhau123\"}");
		assertThat(denied.getStatusCode().value()).isEqualTo(403);
		String token = tokenOf(linkIn(mailTo(email, 1)));
		var verified = client.post("/api/v1/auth/verify-email", verifyBody(token));
		assertThat(verified.getStatusCode().value()).as(verified.getBody()).isEqualTo(200);
		client.post("/api/v1/auth/logout", null);
		var login = client.post("/api/v1/auth/login", "{\"email\":\"" + email + "\",\"password\":\"matkhau123\"}");
		assertThat(login.getStatusCode().value()).as(login.getBody()).isEqualTo(200);
	}

	@Test
	void gui_lai_luon_202_ke_ca_email_khong_ton_tai_va_khong_gui_mail() throws Exception {
		ResponseEntity<String> res = client.post("/api/v1/auth/verify-email/resend",
				"{\"email\":\"khongco-resend@gmail.com\"}");
		assertThat(res.getStatusCode().value()).isEqualTo(202);
		// Người dùng đã xác minh cũng không nhận mail.
		String token = registerAndGetToken("daxm-resend@gmail.com");
		client.post("/api/v1/auth/verify-email", verifyBody(token));
		assertThat(client.post("/api/v1/auth/verify-email/resend", "{\"email\":\"daxm-resend@gmail.com\"}")
			.getStatusCode().value()).isEqualTo(202);
		Thread.sleep(600);
		assertThat(recorder.messages()).filteredOn(m -> {
			try {
				return m.getAllRecipients()[0].toString().equals("daxm-resend@gmail.com");
			}
			catch (Exception e) {
				throw new IllegalStateException(e);
			}
		}).hasSize(1);
		assertThat(client.post("/api/v1/auth/verify-email/resend", "{\"email\":\"khong-phai\"}").getStatusCode()
			.value()).isEqualTo(400);
	}

	@Test
	void gui_lai_lan_hai_trong_mot_phut_tra_429() throws Exception {
		registerAndGetToken("resend2@gmail.com");
		var first = client.post("/api/v1/auth/verify-email/resend", "{\"email\":\"resend2@gmail.com\"}");
		assertThat(first.getStatusCode().value()).isEqualTo(202);
		mailTo("resend2@gmail.com", 2);
		var second = client.post("/api/v1/auth/verify-email/resend", "{\"email\":\" Resend2@gmail.com\"}");
		assertThat(second.getStatusCode().value()).isEqualTo(429);
		assertThat(json(second)).containsEntry("code", "RATE_LIMITED");
		// Email không tồn tại cũng bị giới hạn, để phản hồi không lộ sự tồn tại.
		client.post("/api/v1/auth/verify-email/resend", "{\"email\":\"ghost-resend@gmail.com\"}");
		assertThat(client.post("/api/v1/auth/verify-email/resend", "{\"email\":\"ghost-resend@gmail.com\"}")
			.getStatusCode().value()).isEqualTo(429);
	}

	@Test
	void gui_lai_qua_20_lan_mot_ip_voi_email_khac_nhau_tra_429() {
		client.header("X-Forwarded-For", "192.0.2.87");
		for (int i = 0; i < 20; i++) {
			assertThat(client.post("/api/v1/auth/verify-email/resend", "{\"email\":\"ipresend" + i + "@gmail.com\"}")
				.getStatusCode().value()).isEqualTo(202);
		}
		var blocked = client.post("/api/v1/auth/verify-email/resend", "{\"email\":\"ipresend-moi@gmail.com\"}");
		assertThat(blocked.getStatusCode().value()).isEqualTo(429);
		assertThat(json(blocked)).containsEntry("code", "RATE_LIMITED");
		assertThat(Long.parseLong(blocked.getHeaders().getFirst("Retry-After"))).isPositive();
	}

	@Test
	void gui_lai_lam_token_cu_het_hieu_luc() throws Exception {
		String oldToken = registerAndGetToken("resend3@gmail.com");
		client.post("/api/v1/auth/verify-email/resend", "{\"email\":\"resend3@gmail.com\"}");
		String newToken = tokenOf(linkIn(mailTo("resend3@gmail.com", 2)));
		assertThat(newToken).isNotEqualTo(oldToken);
		var old = client.post("/api/v1/auth/verify-email", verifyBody(oldToken));
		assertThat(old.getStatusCode().value()).isEqualTo(400);
		assertThat(json(old)).containsEntry("code", "TOKEN_INVALID");
		assertThat(client.post("/api/v1/auth/verify-email", verifyBody(newToken)).getStatusCode().value())
			.isEqualTo(200);
	}

	@Test
	void mat_khau_qua_72_byte_tra_400_con_dung_72_thi_chap_nhan() {
		var res = client.post("/api/v1/auth/register", reg("dai1@gmail.com", "a".repeat(73), "A"));
		assertThat(res.getStatusCode().value()).as(res.getBody()).isEqualTo(400);
		assertThat(json(res)).containsEntry("code", "VALIDATION_FAILED");
		assertThat(res.getBody()).contains("Mật khẩu quá dài");
		assertThat(client.post("/api/v1/auth/register", reg("dai2@gmail.com", "ệ".repeat(37), "A")).getStatusCode()
			.value()).isEqualTo(400);
		assertThat(client.post("/api/v1/auth/register", reg("dai3@gmail.com", "a".repeat(72), "A")).getStatusCode()
			.value()).isEqualTo(201);
	}
}
