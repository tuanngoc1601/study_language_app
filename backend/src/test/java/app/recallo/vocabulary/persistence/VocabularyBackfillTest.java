package app.recallo.vocabulary.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class VocabularyBackfillTest {

	@Container
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:18"));

	@Test
	void backfillCreatesDefaultDeckForExistingUsers() {
		DriverManagerDataSource dataSource =
				new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
		Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").target("2").load().migrate();
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		jdbc.update("""
				insert into users (id, email, display_name, created_at, updated_at)
				values (gen_random_uuid(), 'old@gmail.com', 'Cũ', now(), now())
				""");

		Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();

		List<String> names = jdbc.queryForList("""
				select d.name from decks d join users u on u.id = d.user_id where u.email = 'old@gmail.com'
				""", String.class);
		assertThat(names).containsExactly("Từ của tôi");
	}

}
