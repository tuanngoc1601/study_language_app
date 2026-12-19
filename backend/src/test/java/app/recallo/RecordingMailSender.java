package app.recallo;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.io.InputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Primary;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * Thay {@link JavaMailSender} thật trong test: ghi lại {@link MimeMessage} thay vì gửi.
 * Dùng: {@code @Import({TestcontainersConfig.class, RecordingMailSender.class})}.
 */
@TestConfiguration(proxyBeanMethods = false)
@Primary
public class RecordingMailSender implements JavaMailSender {

	private final Session session = Session.getInstance(new Properties());

	private final List<MimeMessage> messages = new CopyOnWriteArrayList<>();

	private volatile boolean failNext;

	public List<MimeMessage> messages() {
		return List.copyOf(messages);
	}

	public void clear() {
		messages.clear();
		failNext = false;
	}

	/** Lần gửi kế tiếp ném {@link MailSendException} (giả lập SMTP lỗi). */
	public void failNext() {
		failNext = true;
	}

	/** Chờ tới khi có ít nhất {@code n} email hoặc hết {@code timeout}; luôn trả về danh sách hiện có. */
	public List<MimeMessage> awaitCount(int n, Duration timeout) {
		long deadline = System.nanoTime() + timeout.toNanos();
		while (messages.size() < n && System.nanoTime() < deadline) {
			try {
				Thread.sleep(20);
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				break;
			}
		}
		return messages();
	}

	@Override
	public MimeMessage createMimeMessage() {
		return new MimeMessage(session);
	}

	@Override
	public MimeMessage createMimeMessage(InputStream contentStream) throws MailException {
		try {
			return new MimeMessage(session, contentStream);
		}
		catch (Exception e) {
			throw new MailSendException("Không đọc được email", e);
		}
	}

	@Override
	public void send(MimeMessage mimeMessage) throws MailException {
		if (failNext) {
			failNext = false;
			throw new MailSendException("SMTP lỗi (giả lập)");
		}
		try {
			mimeMessage.saveChanges(); // như transport thật: chốt header Content-Type
		}
		catch (Exception e) {
			throw new MailSendException("Không chốt được email", e);
		}
		messages.add(mimeMessage);
	}

	@Override
	public void send(MimeMessage... mimeMessages) throws MailException {
		for (MimeMessage m : mimeMessages) {
			send(m);
		}
	}

	@Override
	public void send(SimpleMailMessage simpleMessage) throws MailException {
		throw new UnsupportedOperationException();
	}

	@Override
	public void send(SimpleMailMessage... simpleMessages) throws MailException {
		throw new UnsupportedOperationException();
	}

}
