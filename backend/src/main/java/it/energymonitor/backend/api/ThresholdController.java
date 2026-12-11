package it.energymonitor.backend.api;

import it.energymonitor.backend.api.ThresholdRequests.SaveThreshold;
import it.energymonitor.backend.domain.Threshold;
import it.energymonitor.backend.service.AuditService;
import it.energymonitor.backend.service.ThresholdService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Soglie configurabili per grandezza e ambito. Ruolo previsto con l'RBAC: Responsabile per
 * creazione e modifica, Operatore energetico per la consultazione. Non esiste DELETE: una soglia
 * si disattiva con {@code active=false} e lo storico resta. L'autore delle modifiche arriva
 * dall'header {@link AuditService#AUTHOR_HEADER}; dopo l'RBAC sarà preso dal token.
 */
@RestController
@RequestMapping("/api/thresholds")
@RequiredArgsConstructor
public class ThresholdController {

	private final ThresholdService service;

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public Threshold create(
			@Valid @RequestBody SaveThreshold request,
			@RequestHeader(value = AuditService.AUTHOR_HEADER, required = false) String author) {
		return service.create(request, author);
	}

	@PutMapping("/{id}")
	public Threshold update(
			@PathVariable Long id,
			@Valid @RequestBody SaveThreshold request,
			@RequestHeader(value = AuditService.AUTHOR_HEADER, required = false) String author) {
		return service.update(id, request, author);
	}

	@GetMapping
	public List<Threshold> getAll(@RequestParam(required = false) Boolean active) {
		return service.getAll(active);
	}

	@GetMapping("/{id}")
	public Threshold get(@PathVariable Long id) {
		return service.get(id);
	}
}
