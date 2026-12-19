package app.recallo.vocabulary.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.test.EnableScenarios;
import org.springframework.modulith.test.Scenario;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.UserRegistered;
import app.recallo.identity.domain.User;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.vocabulary.domain.Deck;
import app.recallo.vocabulary.persistence.DeckRepository;

@SpringBootTest
@EnableScenarios
@Import(TestcontainersConfig.class)
class DefaultDeckListenerTest {

	@Autowired
	UserRepository users;

	@Autowired
	DeckRepository decks;

	@Autowired
	JdbcTemplate jdbc;

	private UUID newUser() {
		String email = UUID.randomUUID() + "@gmail.com";
		return users.saveAndFlush(User.register(email, "{bcrypt}x", "Ngọc", Instant.now())).getId();
	}

	@Test
	void signUpCreatesDefaultDeck(Scenario scenario) {
		UUID userId = newUser();

		scenario.publish(new UserRegistered(userId))
				.andWaitForStateChange(() -> decks.findByUserIdOrderByCreatedAtAscIdAsc(userId), l -> !l.isEmpty())
				.andVerify(l -> assertThat(l).extracting(Deck::getName).containsExactly("Từ của tôi"));
	}

	@Test
	void repeatedEventDoesNotCreateDuplicateDeck(Scenario scenario) {
		UUID userId = newUser();
		scenario.publish(new UserRegistered(userId))
				.andWaitForStateChange(() -> decks.findByUserIdOrderByCreatedAtAscIdAsc(userId), l -> !l.isEmpty())
				.andVerify(l -> assertThat(l).hasSize(1));

		// Sự kiện thứ hai phải được xử lý xong (completion_date có giá trị) mà không tạo thêm bộ từ.
		scenario.publish(new UserRegistered(userId)).andWaitForStateChange(
				() -> jdbc.queryForObject("select count(*) from event_publication where completion_date is null", Long.class),
				pending -> pending == 0)
				.andVerify(pending -> assertThat(decks.findByUserIdOrderByCreatedAtAscIdAsc(userId)).hasSize(1));
	}

}
