package app.recallo.practice.application;

import java.security.SecureRandom;
import java.util.random.RandomGenerator;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class PracticeConfig {

	@Bean
	RandomGenerator practiceRandom() {
		return new SecureRandom();
	}

}
