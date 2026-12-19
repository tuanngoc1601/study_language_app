package app.recallo.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.AuthUser;
import app.recallo.identity.IdentityTestSupport;
import app.recallo.identity.UserRegistered;
import app.recallo.identity.domain.TokenPurpose;
import app.recallo.identity.domain.User;
import app.recallo.identity.persistence.UserIdentityRepository;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.shared.web.ApiException;

@SpringBootTest
@Import(TestcontainersConfig.class)
@RecordApplicationEvents
class GoogleAccountServiceTest {

	@Autowired
	GoogleAccountService google;

	@Autowired
	UserRepository users;

	@Autowired
	UserIdentityRepository identities;

	@Autowired
	PasswordEncoder encoder;

	@Autowired
	TokenService tokens;

	@Autowired
	LoginService loginService;

	@Autowired
	ApplicationEvents events;

	static String unique(String prefix) {
		return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
	}

	@Test
	void lan_dau_tao_tai_khoan_da_xac_minh_khong_mat_khau_va_phat_su_kien() {
		String email = unique("moi") + "@gmail.com";
		String subject = unique("sub");

		// Email Google khác hoa / thường, có khoảng trắng → vẫn lưu dạng chuẩn hóa.
		AuthUser user = google.signIn(new GoogleProfile(subject, "  " + email.toUpperCase() + " ", true, "  Ngọc Trần  "));

		assertThat(user.email()).isEqualTo(email);
		assertThat(user.displayName()).isEqualTo("Ngọc Trần");
		User saved = users.findById(user.id()).orElseThrow();
		assertThat(saved.isEmailVerified()).isTrue();
		assertThat(saved.hasPassword()).isFalse();
		assertThat(identities.findByProviderAndSubject("google", subject)).get()
			.extracting(i -> i.getUserId())
			.isEqualTo(user.id());
		assertThat(events.stream(UserRegistered.class).toList()).containsExactly(new UserRegistered(user.id()));
	}

	@Test
	void dang_nhap_lai_bang_subject_da_lien_ket() {
		String subject = unique("sub");
		AuthUser first = google.signIn(new GoogleProfile(subject, unique("lai") + "@gmail.com", true, "Ngọc"));

		// Lần sau Google trả email khác (người dùng đổi email Google) → vẫn là tài khoản cũ nhờ subject.
		AuthUser again = google.signIn(new GoogleProfile(subject, unique("doi") + "@gmail.com", true, "Ngọc"));

		assertThat(again.id()).isEqualTo(first.id());
		assertThat(identities.findByUserId(first.id())).hasSize(1);
		assertThat(events.stream(UserRegistered.class).toList()).containsExactly(new UserRegistered(first.id()));
	}

	@Test
	void email_da_xac_minh_thi_lien_ket_giu_mat_khau() {
		String email = unique("cu") + "@gmail.com";
		AuthUser existing = IdentityTestSupport.verifiedUser(users, encoder, email, "matkhau123");
		String subject = unique("sub");

		AuthUser user = google.signIn(new GoogleProfile(subject, email, true, "Tên Google"));

		assertThat(user.id()).isEqualTo(existing.id());
		User saved = users.findById(existing.id()).orElseThrow();
		assertThat(saved.hasPassword()).isTrue();
		assertThat(saved.getDisplayName()).isEqualTo(IdentityTestSupport.DEFAULT_DISPLAY_NAME);
		assertThat(identities.findByProviderAndSubject("google", subject)).isPresent();
		assertThat(loginService.login(email, "matkhau123").id()).isEqualTo(existing.id());
		assertThat(events.stream(UserRegistered.class).toList()).isEmpty();
	}

	@Test
	void email_chua_xac_minh_bi_xoa_mat_khau_roi_lien_ket() { // chặn chiếm tài khoản
		// Kẻ xấu đăng ký trước bằng email của nạn nhân (chưa xác minh được) và đặt mật khẩu của hắn.
		String email = unique("nannhan") + "@gmail.com";
		User attacker = User.register(email, encoder.encode("matkhaukexau"), "Kẻ xấu", Instant.now());
		users.saveAndFlush(attacker);
		String pendingToken = tokens.issue(attacker.getId(), TokenPurpose.VERIFY_EMAIL);
		String subject = unique("sub");

		AuthUser user = google.signIn(new GoogleProfile(subject, email, true, "Nạn nhân"));

		assertThat(user.id()).isEqualTo(attacker.getId());
		User saved = users.findById(attacker.getId()).orElseThrow();
		assertThat(saved.hasPassword()).isFalse();
		assertThat(saved.isEmailVerified()).isTrue();
		assertThat(identities.findByProviderAndSubject("google", subject)).isPresent();
		assertThatThrownBy(() -> loginService.login(email, "matkhaukexau")).isInstanceOfSatisfying(ApiException.class,
				ex -> {
					assertThat(ex.status().value()).isEqualTo(401);
					assertThat(ex.code()).isEqualTo("INVALID_CREDENTIALS");
				});
		// Liên kết xác minh cũ (gửi tới hộp thư nạn nhân trước đó) không còn dùng được.
		assertThatThrownBy(() -> tokens.consume(pendingToken, TokenPurpose.VERIFY_EMAIL))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.code()).isEqualTo("TOKEN_INVALID"));
	}

	@Test
	void email_google_chua_xac_minh_bi_tu_choi() {
		String email = unique("chuaxm") + "@gmail.com";

		assertThatThrownBy(() -> google.signIn(new GoogleProfile(unique("sub"), email, false, "Ngọc")))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.status().value()).isEqualTo(403);
				assertThat(ex.code()).isEqualTo("GOOGLE_EMAIL_NOT_VERIFIED");
				assertThat(ex.getMessage()).isEqualTo("Email Google chưa được xác minh");
			});
		assertThat(users.findByEmail(email)).isEmpty();
	}

	@Test
	void ten_rong_dung_phan_truoc_a_cong() {
		AuthUser blank = google.signIn(new GoogleProfile(unique("sub"), "Ngoc.Tran@gmail.com".replace("Ngoc",
				unique("Ngoc")), true, "   "));
		assertThat(blank.displayName()).startsWith("ngoc-").endsWith(".tran");

		AuthUser missing = google.signIn(new GoogleProfile(unique("sub"), unique("khongten") + "@gmail.com", true, null));
		assertThat(missing.displayName()).startsWith("khongten-").doesNotContain("@");

		AuthUser longName = google.signIn(new GoogleProfile(unique("sub"), unique("dai") + "@gmail.com", true, "a".repeat(80)));
		assertThat(longName.displayName()).hasSize(60);
	}

	@Test
	void hai_lan_dang_nhap_dau_tien_song_song_cung_mot_tai_khoan() throws Exception {
		String email = unique("songsong") + "@gmail.com";
		String subject = unique("sub");
		var pool = Executors.newFixedThreadPool(2);
		var start = new CountDownLatch(1);
		try {
			List<Future<AuthUser>> results = new ArrayList<>();
			for (int i = 0; i < 2; i++) {
				results.add(pool.submit(() -> {
					start.await();
					return google.signIn(new GoogleProfile(subject, email, true, "Ngọc"));
				}));
			}
			start.countDown();
			UUID a = results.get(0).get(20, TimeUnit.SECONDS).id();
			UUID b = results.get(1).get(20, TimeUnit.SECONDS).id();
			assertThat(a).isEqualTo(b);
			assertThat(identities.findByUserId(a)).hasSize(1);
		}
		finally {
			pool.shutdownNow();
		}
	}

}
