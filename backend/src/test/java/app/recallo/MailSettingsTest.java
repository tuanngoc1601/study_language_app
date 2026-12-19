package app.recallo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/** Dùng JavaMailSender thật (không import RecordingMailSender). */
@SpringBootTest
@Import(TestcontainersConfig.class)
class MailSettingsTest {

	@Autowired
	JavaMailSender mailSender;

	@Test
	void smtp_co_timeout_de_luong_gui_mail_khong_treo_mai() {
		assertThat(mailSender).isInstanceOf(JavaMailSenderImpl.class);
		var props = ((JavaMailSenderImpl) mailSender).getJavaMailProperties();
		assertThat(props).containsEntry("mail.smtp.connectiontimeout", "10000")
			.containsEntry("mail.smtp.timeout", "10000")
			.containsEntry("mail.smtp.writetimeout", "10000");
	}

	@Test
	void smtp_mac_dinh_khong_auth_khong_starttls_cho_mailpit() {
		var impl = (JavaMailSenderImpl) mailSender;
		assertThat(impl.getJavaMailProperties()).containsEntry("mail.smtp.auth", "false")
			.containsEntry("mail.smtp.starttls.enable", "false");
		assertThat(impl.getUsername()).isNullOrEmpty();
	}

}
