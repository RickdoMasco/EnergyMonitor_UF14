package it.energymonitor.backend.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class RequiredConfigurationCheckTests {

	@Test
	void acceptsCompleteConfiguration() {
		MockEnvironment environment = new MockEnvironment()
				.withProperty("POSTGRES_DB", "energymonitor")
				.withProperty("POSTGRES_USER", "energymonitor")
				.withProperty("POSTGRES_PASSWORD", "x")
				.withProperty("JWT_SECRET", "x");

		assertDoesNotThrow(() -> RequiredConfigurationCheck.verify(environment));
	}

	@Test
	void namesEveryMissingVariable() {
		MockEnvironment environment = new MockEnvironment()
				.withProperty("POSTGRES_DB", "energymonitor");

		IllegalStateException error = assertThrows(IllegalStateException.class,
				() -> RequiredConfigurationCheck.verify(environment));

		assertEquals("Configurazione mancante: POSTGRES_USER, POSTGRES_PASSWORD, JWT_SECRET. "
				+ "Impostare le variabili o il file config/<profilo>.env (vedi docs/configuration.md)",
				error.getMessage());
	}

	@Test
	void treatsBlankValueAsMissing() {
		MockEnvironment environment = new MockEnvironment()
				.withProperty("POSTGRES_DB", "energymonitor")
				.withProperty("POSTGRES_USER", "energymonitor")
				.withProperty("POSTGRES_PASSWORD", "  ")
				.withProperty("JWT_SECRET", "x");

		IllegalStateException error = assertThrows(IllegalStateException.class,
				() -> RequiredConfigurationCheck.verify(environment));

		assertTrue(error.getMessage().startsWith("Configurazione mancante: POSTGRES_PASSWORD."));
	}
}
