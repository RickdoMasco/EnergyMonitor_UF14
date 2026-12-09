package it.energymonitor.backend.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Orologio dell'applicazione in UTC. I servizi che devono conoscere l'istante corrente
 * possono iniettare questo bean invece di chiamare {@code Instant.now()}: nei test
 * si sostituisce con {@code Clock.fixed(...)} e i calcoli sul tempo diventano ripetibili.
 */
@Configuration
public class ClockConfiguration {

	@Bean
	public Clock clock() {
		return Clock.systemUTC();
	}
}
