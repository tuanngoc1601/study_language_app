package app.recallo;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTests {

	@Test
	void ranh_gioi_module_hop_le() {
		ApplicationModules.of(RecalloApplication.class).verify();
	}

}
