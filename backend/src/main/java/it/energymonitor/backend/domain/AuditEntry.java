package it.energymonitor.backend.domain;

import java.time.Instant;

public record AuditEntry(
		Long id,
		Instant occurredAt,
		String author,
		String action,
		String entityType,
		Long entityId,
		String previousValue,
		String newValue) {
}
