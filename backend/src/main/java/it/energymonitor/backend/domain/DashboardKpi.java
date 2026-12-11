package it.energymonitor.backend.domain;

/**
 * Indicatore sintetico. {@code value} è un numero, un testo (es. {@code "3 / 4"}) oppure null
 * se non ci sono dati; {@code unit} e {@code status} possono essere null.
 */
public record DashboardKpi(String label, Object value, String unit, DashboardKpiStatus status) {
}
