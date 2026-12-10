package it.energymonitor.backend.domain;

import java.time.Instant;
import java.util.List;

/**
 * Dashboard di un ambito. {@code lastUpdatedAt} è l'istante della misura più recente (null se
 * nessuna); {@code stale} è vero se non ci sono misure o l'ultima è più vecchia della soglia offline.
 */
public record DashboardData(
		List<DashboardKpi> kpis,
		List<DashboardTrendPoint> trend,
		List<DashboardAnomaly> anomalies,
		Instant lastUpdatedAt,
		boolean stale) {
}
