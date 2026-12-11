package it.energymonitor.backend.api;

import it.energymonitor.backend.domain.SourcesStatusReport;
import it.energymonitor.backend.service.SourceStatusService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stato online/offline delle singole sorgenti dati. Lo stato della piattaforma resta su
 * {@code /actuator/health}: così un dispositivo non raggiungibile si distingue da un problema generale.
 * Ruolo previsto con l'RBAC: Amministratore o Responsabile.
 */
@RestController
@RequestMapping("/api/sources")
@RequiredArgsConstructor
public class SourceStatusController {

	private final SourceStatusService service;

	@GetMapping("/status")
	public SourcesStatusReport getStatus() {
		return service.getReport();
	}
}
