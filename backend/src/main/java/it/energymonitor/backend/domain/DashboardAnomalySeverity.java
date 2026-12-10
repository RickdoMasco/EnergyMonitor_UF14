package it.energymonitor.backend.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

/** Gravità di un'anomalia nella dashboard, serializzata in minuscolo come atteso dal frontend. */
public enum DashboardAnomalySeverity {
	LOW,
	MEDIUM,
	HIGH,
	CRITICAL;

	@JsonValue
	public String json() {
		return name().toLowerCase(Locale.ROOT);
	}
}
