package it.energymonitor.backend.domain;

import java.time.Instant;

public record Threshold(
		Long id,
		String quantity,
		ThresholdScope scopeType,
		Long scopeId,
		Double minValue,
		Double maxValue,
		boolean active,
		Instant createdAt,
		Instant updatedAt) {
}
