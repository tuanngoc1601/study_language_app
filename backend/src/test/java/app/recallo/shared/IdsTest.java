package app.recallo.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class IdsTest {

	@Test
	void sinh_uuid_version_7() {
		assertThat(Ids.newId().version()).isEqualTo(7);
	}

	@Test
	void uuid_tang_dan_theo_thoi_gian() {
		UUID a = Ids.newId();
		UUID b = Ids.newId();
		assertThat(a.toString().compareTo(b.toString())).isLessThan(0);
	}

}
