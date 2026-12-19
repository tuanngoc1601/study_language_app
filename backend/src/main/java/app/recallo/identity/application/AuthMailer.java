package app.recallo.identity.application;

import app.recallo.identity.IdentityProperties;
import jakarta.annotation.PreDestroy;
import jakarta.mail.internet.MimeMessage;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/**
 * Gửi email xác minh / đặt lại mật khẩu bằng tiếng Việt. Chỉ gửi sau khi transaction commit, trên executor riêng;
 * lỗi gửi chỉ log WARN. Cố ý không dùng sự kiện Modulith: token gốc sẽ bị lưu vào bảng {@code event_publication}.
 */
@Component
public class AuthMailer {

	private static final Logger log = LoggerFactory.getLogger(AuthMailer.class);

	private final JavaMailSender mailSender;

	private final IdentityProperties properties;

	private final SpringTemplateEngine templates = new SpringTemplateEngine();

	private final ThreadPoolTaskExecutor executor;

	@Autowired
	public AuthMailer(JavaMailSender mailSender, IdentityProperties properties) {
		this(mailSender, properties, newExecutor(2, 100));
	}

	/** Cho test: truyền executor nhỏ để mô phỏng hàng đợi đầy. */
	AuthMailer(JavaMailSender mailSender, IdentityProperties properties, ThreadPoolTaskExecutor executor) {
		this.mailSender = mailSender;
		this.properties = properties;
		this.executor = executor;
		templates.addTemplateResolver(resolver(TemplateMode.HTML, "*.html"));
		templates.addTemplateResolver(resolver(TemplateMode.TEXT, "*.txt"));
	}

	static ThreadPoolTaskExecutor newExecutor(int threads, int queue) {
		var executor = new ThreadPoolTaskExecutor();
		executor.setThreadNamePrefix("mail-");
		executor.setCorePoolSize(threads);
		executor.setMaxPoolSize(threads);
		executor.setQueueCapacity(queue);
		executor.initialize();
		return executor;
	}

	private static ClassLoaderTemplateResolver resolver(TemplateMode mode, String pattern) {
		var resolver = new ClassLoaderTemplateResolver();
		resolver.setPrefix("templates/mail/");
		resolver.setTemplateMode(mode);
		resolver.setCharacterEncoding("UTF-8");
		resolver.setResolvablePatterns(java.util.Set.of(pattern));
		resolver.setCheckExistence(true);
		return resolver;
	}

	public void sendVerification(String email, String displayName, String rawToken) {
		dispatch(email, "Xác minh email của bạn — Recallo", "verify-email", displayName,
				link("/verify-email", rawToken));
	}

	public void sendPasswordReset(String email, String displayName, String rawToken) {
		dispatch(email, "Đặt lại mật khẩu — Recallo", "reset-password", displayName,
				link("/reset-password", rawToken));
	}

	private String link(String path, String rawToken) {
		String base = properties.baseUrl();
		if (base.endsWith("/")) {
			base = base.substring(0, base.length() - 1);
		}
		return base + path + "?token=" + URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
	}

	private void dispatch(String email, String subject, String template, String displayName, String link) {
		Runnable task = () -> {
			try {
				executor.execute(() -> send(email, subject, template, displayName, link));
			}
			catch (RuntimeException e) {
				// Hàng đợi đầy (SMTP chậm/lỗi): bỏ email, không làm hỏng request hay commit.
				log.warn("Không xếp được email '{}' vào hàng đợi: {}", template, e.getClass().getSimpleName());
			}
		};
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					task.run();
				}
			});
		}
		else {
			task.run();
		}
	}

	private void send(String email, String subject, String template, String displayName, String link) {
		try {
			var ctx = new Context();
			ctx.setVariable("displayName", displayName);
			ctx.setVariable("link", link);
			String text = templates.process(template + ".txt", ctx);
			String html = templates.process(template + ".html", ctx);
			MimeMessage message = mailSender.createMimeMessage();
			var helper = new MimeMessageHelper(message, true, "UTF-8");
			helper.setFrom(properties.mail().from());
			helper.setTo(email);
			helper.setSubject(subject);
			helper.setText(text, html);
			mailSender.send(message);
		}
		catch (Exception e) {
			// Chỉ log tên lớp lỗi: thông điệp có thể chứa địa chỉ email.
			log.warn("Không gửi được email '{}': {}", template, e.getClass().getSimpleName());
		}
	}

	@PreDestroy
	void shutdown() {
		executor.shutdown();
	}

}
