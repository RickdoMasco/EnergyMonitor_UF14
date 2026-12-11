package it.energymonitor.backend.api;

import it.energymonitor.backend.domain.DashboardData;
import it.energymonitor.backend.domain.DashboardScopes;
import it.energymonitor.backend.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dashboard di sintesi per edificio o gruppo di dispositivi (sola lettura), usata dalla pagina
 * Angular {@code dashboard}. Ruolo previsto con l'RBAC: Responsabile (indicatori aggregati) e
 * Operatore energetico (consultazione).
 */
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

	private final DashboardService service;

	@GetMapping("/scopes")
	public DashboardScopes getScopes() {
		return service.getScopes();
	}

	@GetMapping
	public DashboardData getDashboard(@RequestParam String scopeType, @RequestParam Long scopeId) {
		return service.getDashboard(scopeType, scopeId);
	}
}
