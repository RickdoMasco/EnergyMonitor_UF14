package it.energymonitor.backend.domain;

import java.time.Instant;

/**
 * Anomalia generata dal superamento di una soglia. {@code buildingId} è l'edificio a cui il
 * dispositivo è assegnato al momento della consultazione (nullo se non assegnato).
 */
public record Anomaly(
		Long id,
		Long measurementId,
		Long simulatorId,
		Long buildingId,
		Long thresholdId,
		String quantity,
		double measuredValue,
		String unit,
		double limitValue,
		AnomalyType type,
		Instant occurredAt,
		Instant createdAt,
		boolean acknowledged,
		String acknowledgedBy,
		Instant acknowledgedAt) {
}
