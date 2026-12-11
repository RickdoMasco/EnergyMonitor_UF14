package it.energymonitor.backend;

import java.time.Duration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostgreSQL reale per i test di integrazione, stessa versione di docker/postgres.
 * Spring collega il datasource al container tramite @ServiceConnection.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestcontainerConfiguration {

	// Un solo container per tutte le classi di test: con configurazioni Spring diverse
	// ogni contesto ne avvierebbe uno nuovo, rallentando e rischiando timeout di avvio
	private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine")
			.withStartupTimeout(Duration.ofMinutes(3));

	@Bean
	@ServiceConnection
	PostgreSQLContainer postgres() {
		return POSTGRES;
	}
}
