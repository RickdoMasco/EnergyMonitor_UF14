package it.energymonitor.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Con la chiave vuota il generatore resta disattivato e non crea il client: nessuna rete. */
class AnthropicTextGeneratorTests {

	private static final String MODEL = "claude-opus-5-5";
	private static final long TIMEOUT_SECONDS = 10;

	@Test
	void blankKeyDisablesTheGenerator() {
		AnthropicTextGenerator generator = new AnthropicTextGenerator("  ", MODEL, TIMEOUT_SECONDS);

		assertFalse(generator.isEnabled());
		assertEquals(MODEL, generator.model());
		assertTrue(generator.generate("istruzioni", "dati").isEmpty());
	}

	@Test
	void missingKeyDisablesTheGenerator() {
		assertFalse(new AnthropicTextGenerator(null, MODEL, TIMEOUT_SECONDS).isEnabled());
	}
}
