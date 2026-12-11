package it.energymonitor.backend.domain;

/** Punto del trend: {@code label} è l'ora nel formato {@code HH:00}. */
public record DashboardTrendPoint(String label, double value, String unit) {
}
