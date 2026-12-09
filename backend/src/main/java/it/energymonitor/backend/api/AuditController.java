package it.energymonitor.backend.api;

import it.energymonitor.backend.domain.AuditEntry;
import it.energymonitor.backend.service.AuditService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Registro delle modifiche. Ruolo previsto con l'RBAC: Amministratore. */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AuditController {

	private final AuditService service;

	@GetMapping("/audit")
	public List<AuditEntry> getAudit(@RequestParam(required = false) String entityType) {
		return service.getEntries(entityType);
	}
}
