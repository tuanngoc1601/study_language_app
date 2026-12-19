package app.recallo;

import org.springframework.boot.SpringApplication;

public class TestRecalloApplication {

	public static void main(String[] args) {
		SpringApplication.from(RecalloApplication::main).with(TestcontainersConfig.class).run(args);
	}

}
