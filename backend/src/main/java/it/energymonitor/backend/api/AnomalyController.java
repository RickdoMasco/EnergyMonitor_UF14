package it.energymonitor.backend.api;

import it.energymonitor.backend.domain.Anomaly;
import it.energymonitor.backend.domain.AnomalyExplanation;
import it.energymonitor.backend.service.AnomalyExplanationService;
import it.energymonitor.backend.service.AnomalyService;
import it.energymonitor.backend.service.AuditService;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Consultazione delle anomalie generate dal superamento delle soglie e presa visione.
 * Ruolo previsto con l'RBAC: Operatore energetico (consultazione e presa visione). L'autore
 * della presa visione arriva dall'header {@link AuditService#AUTHOR_HEADER}; dopo l'RBAC sarà
 * l'utente del token.
 * La spiegazione di un'anomalia (a regole, o con l'AI se configurata) è di supporto
 * all'interpretazione: non viene salvata e non modifica misure, soglie o anomalie.
 */
@RestController
@RequestMapping("/api/anomalies")
@RequiredArgsConstructor
public class AnomalyController {

	private final AnomalyService service;
	private final AnomalyExplanationService explanationService;

	@GetMapping
	public List<Anomaly> getAnomalies(
			@RequestParam(required = false) String status,
			@RequestParam(required = false) Long simulatorId,
			@RequestParam(required = false) Long buildingId,
			@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE_TIME) Instant from,
			@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE_TIME) Instant to) {
		return service.getAnomalies(status, simulatorId, buildingId, from, to);
	}

	@GetMapping("/{id}")
	public Anomaly get(@PathVariable Long id) {
		return service.get(id);
	}

	/** Breve spiegazione testuale dell'anomalia. Ruolo previsto: Operatore energetico. */
	@GetMapping("/{id}/explanation")
	public AnomalyExplanation explain(@PathVariable Long id) {
		return explanationService.explain(id);
	}

	@PostMapping("/{id}/acknowledgement")
	public Anomaly acknowledge(
			@PathVariable Long id,
			@RequestHeader(value = AuditService.AUTHOR_HEADER, required = false) String author) {
		return service.acknowledge(id, author);
	}
}
