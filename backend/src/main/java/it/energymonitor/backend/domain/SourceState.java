package it.energymonitor.backend.domain;

import java.time.Instant;

/** Stato di una singola sorgente; {@code secondsSinceLastContact} è null se mai contattata. */
public record SourceState(
		Long simulatorId,
		String ipAddress,
		String macAddress,
		Long buildingId,
		Long groupId,
		SourceStatus status,
		Instant lastContactAt,
		IngestionOutcome lastOutcome,
		String lastOutcomeReason,
		Long secondsSinceLastContact) {
}
