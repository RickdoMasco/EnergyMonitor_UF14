package it.energymonitor.backend.api;

import it.energymonitor.backend.domain.Measurement;
import it.energymonitor.backend.service.MeasurementQueryService;
import it.energymonitor.backend.service.MeasurementQueryService.HistoryFilter;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Consultazione delle misure (storico e ultimi valori) per edificio, gruppo, dispositivo,
 * grandezza e periodo; l'acquisizione ({@code POST /api/measurements}) resta in
 * {@link BackendController}. Ruolo previsto con l'RBAC: Operatore energetico (consultazione).
 */
@RestController
@RequestMapping("/api/measurements")
@RequiredArgsConstructor
public class MeasurementQueryController {

	private final MeasurementQueryService service;

	@GetMapping
	public List<Measurement> getHistory(
			@RequestParam(required = false) Long simulatorId,
			@RequestParam(required = false) Long buildingId,
			@RequestParam(required = false) Long groupId,
			@RequestParam(required = false) String quantity,
			@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE_TIME) Instant from,
			@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE_TIME) Instant to,
			@RequestParam(required = false) Integer limit) {
		return service.getHistory(
				new HistoryFilter(simulatorId, buildingId, groupId, quantity, from, to, limit));
	}

	@GetMapping("/latest")
	public List<Measurement> getLatest(
			@RequestParam(required = false) Long simulatorId,
			@RequestParam(required = false) Long buildingId,
			@RequestParam(required = false) Long groupId) {
		return service.getLatest(simulatorId, buildingId, groupId);
	}
}
