package it.energymonitor.backend.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

/** Livello di attenzione di un indicatore, serializzato in minuscolo come atteso dal frontend. */
public enum DashboardKpiStatus {
	NORMAL,
	WARNING,
	CRITICAL;

	@JsonValue
	public String json() {
		return name().toLowerCase(Locale.ROOT);
	}
}
