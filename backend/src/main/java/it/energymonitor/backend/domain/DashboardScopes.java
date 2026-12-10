package it.energymonitor.backend.domain;

import java.util.List;

/** Edifici e gruppi disponibili come ambito della dashboard, ciascuno ordinato per nome. */
public record DashboardScopes(List<DashboardScope> buildings, List<DashboardScope> groups) {
}
