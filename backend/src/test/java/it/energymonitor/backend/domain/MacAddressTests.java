package it.energymonitor.backend.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MacAddressTests {

	@Test
	void normalizesSeparatorsAndCase() {
		assertEquals("AA:BB:CC:DD:EE:FF", MacAddress.normalize("aa-bb-cc-dd-ee-ff"));
		assertEquals("AA:BB:CC:DD:EE:FF", MacAddress.normalize("Aa:bB-cc:DD-ee:ff"));
	}

	@Test
	void leavesCanonicalFormUnchanged() {
		assertEquals("AA:BB:CC:DD:EE:FF", MacAddress.normalize("AA:BB:CC:DD:EE:FF"));
	}

	@Test
	void trimsSurroundingSpaces() {
		assertEquals("AA:BB:CC:DD:EE:FF", MacAddress.normalize("  aa:bb:cc:dd:ee:ff "));
	}
}
