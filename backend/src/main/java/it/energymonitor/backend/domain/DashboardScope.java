package it.energymonitor.backend.domain;

/** Ambito selezionabile nella dashboard: {@code type} vale {@code building} o {@code group}. */
public record DashboardScope(Long id, String name, String type) {
}
