package it.energymonitor.backend.domain;

import java.util.Locale;

/**
 * Forma canonica dei MAC address: maiuscolo, separatore ':'.
 * Senza normalizzazione "aa-bb-cc-dd-ee-ff" e "AA:BB:CC:DD:EE:FF" risultano
 * due dispositivi diversi (bug-report-01).
 */
public final class MacAddress {

	private MacAddress() {
	}

	public static String normalize(String macAddress) {
		return macAddress.trim().replace('-', ':').toUpperCase(Locale.ROOT);
	}
}
