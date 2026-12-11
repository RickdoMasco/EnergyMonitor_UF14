package it.energymonitor.backend.domain;

import java.time.Instant;

/** Anomalia in forma sintetica per la dashboard. */
public record DashboardAnomaly(
		Long id,
		String title,
		String description,
		DashboardAnomalySeverity severity,
		Instant occurredAt,
		boolean acknowledged) {
}
