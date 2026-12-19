package app.recallo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfig.class)
class ApplicationTests {

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void contextStartsAndFlywayRuns() {
		Integer migrations = jdbc.queryForObject(
				"select count(*) from flyway_schema_history where success", Integer.class);
		assertThat(migrations).isGreaterThanOrEqualTo(1);
	}

	@Test
	void citextExtensionIsEnabled() {
		Integer count = jdbc.queryForObject(
				"select count(*) from pg_extension where extname = 'citext'", Integer.class);
		assertThat(count).isEqualTo(1);
	}

}
