package it.energymonitor.backend.service;

import it.energymonitor.backend.domain.Anomaly;
import it.energymonitor.backend.domain.AnomalyType;
import it.energymonitor.backend.persistence.entity.AnomalyEntity;
import it.energymonitor.backend.persistence.entity.BuildingEntity;
import it.energymonitor.backend.persistence.entity.MeasurementEntity;
import it.energymonitor.backend.persistence.entity.ThresholdEntity;
import it.energymonitor.backend.persistence.repository.AnomalyRepository;
import it.energymonitor.backend.persistence.repository.BuildingRepository;
import it.energymonitor.backend.persistence.repository.SensorSimulatorRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Generazione delle anomalie al superamento delle soglie, consultazione e presa visione.
 * La semantica del superamento è quella di {@link ThresholdService#isViolated}; la misura
 * originale non viene mai modificata.
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class AnomalyService {

	public static final String STATUS_OPEN = "open";
	public static final String STATUS_ACKNOWLEDGED = "acknowledged";
	public static final String STATUS_ALL = "all";
	private static final List<String> STATUSES = List.of(STATUS_OPEN, STATUS_ACKNOWLEDGED, STATUS_ALL);

	static final String ANOMALY = "anomalia";
	private static final String NOT_FOUND = "anomalia non trovata: ";
	static final String ACKNOWLEDGEMENT = "presa visione";
	static final String NOT_ACKNOWLEDGED = "presa in visione=no";
	static final String ACKNOWLEDGED = "presa in visione=sì";

	private static final String ID = "id";
	private static final String MEASUREMENT = "measurement";
	private static final String SIMULATOR = "simulator";
	private static final String BUILDING = "building";
	private static final String OCCURRED_AT = "occurredAt";
	private static final String ACKNOWLEDGED_AT = "acknowledgedAt";

	private final AnomalyRepository anomalyRepository;
	private final ThresholdService thresholdService;
	private final SensorSimulatorRepository simulatorRepository;
	private final BuildingRepository buildingRepository;
	private final AuditService auditService;
	private final Clock clock;

	/**
	 * Crea un'anomalia per ogni soglia applicabile violata dalla misura: una misura può quindi
	 * generarne più di una. Restituisce le anomalie create (lista vuota se nessuna soglia è violata).
	 */
	public List<Anomaly> evaluate(MeasurementEntity measurement) {
		double value = measurement.getValue();
		return thresholdService.findApplicable(measurement).stream()
				.filter(threshold -> ThresholdService.isViolated(threshold, value))
				.map(threshold -> anomalyRepository.save(toAnomalyEntity(measurement, threshold)))
				.map(AnomalyService::logGenerated)
				.map(AnomalyService::toAnomaly)
				.toList();
	}

	/**
	 * Anomalie filtrate per stato ({@code open}, {@code acknowledged}, {@code all}; nullo vale
	 * {@code all}), dispositivo, edificio e periodo, dalla più recente.
	 */
	@Transactional(readOnly = true)
	public List<Anomaly> getAnomalies(String status, Long simulatorId, Long buildingId,
			Instant from, Instant to) {
		String normalizedStatus = normalizeStatus(status);
		if (from != null && to != null && from.isAfter(to)) {
			throw new IllegalArgumentException("from non può essere successivo a to");
		}
		if (simulatorId != null && !simulatorRepository.existsById(simulatorId)) {
			throw new UnknownReferenceException("dispositivo non trovato: " + simulatorId);
		}
		if (buildingId != null && !buildingRepository.existsById(buildingId)) {
			throw new UnknownReferenceException("edificio non trovato: " + buildingId);
		}
		Sort newestFirst = Sort.by(Sort.Order.desc(OCCURRED_AT), Sort.Order.desc(ID));
		return anomalyRepository
				.findAll(toSpecification(normalizedStatus, simulatorId, buildingId, from, to), newestFirst)
				.stream()
				.map(AnomalyService::toAnomaly)
				.toList();
	}

	@Transactional(readOnly = true)
	public Anomaly get(Long id) {
		return toAnomaly(find(id));
	}

	/**
	 * Registra la presa visione con autore e istante corrente. La presa visione è unica: una
	 * seconda richiesta è un conflitto. L'operazione compare nel registro delle modifiche.
	 */
	public Anomaly acknowledge(Long id, String author) {
		AnomalyEntity anomaly = anomalyRepository.findByIdForUpdate(id)
				.orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND + id));
		if (anomaly.isAcknowledged()) {
			throw new AnomalyAlreadyAcknowledgedException("anomalia già presa in visione da "
					+ anomaly.getAcknowledgedBy() + " il " + anomaly.getAcknowledgedAt());
		}
		String normalizedAuthor = AuditService.normalizeAuthor(author);
		anomaly.acknowledge(normalizedAuthor, clock.instant());
		auditService.record(normalizedAuthor, ACKNOWLEDGEMENT, ANOMALY, id, NOT_ACKNOWLEDGED, ACKNOWLEDGED);
		return toAnomaly(anomaly);
	}

	private AnomalyEntity find(Long id) {
		return anomalyRepository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND + id));
	}

	/** Sotto il minimo se il minimo è indicato e superato, altrimenti sopra il massimo. */
	private AnomalyEntity toAnomalyEntity(MeasurementEntity measurement, ThresholdEntity threshold) {
		Double min = threshold.getMinValue();
		boolean belowMin = min != null && measurement.getValue() < min;
		AnomalyType type = belowMin ? AnomalyType.BELOW_MIN : AnomalyType.ABOVE_MAX;
		double limit = belowMin ? min : threshold.getMaxValue();
		return new AnomalyEntity(measurement, threshold, type, limit, clock.instant());
	}

	private static String normalizeStatus(String status) {
		if (status == null || status.isBlank()) {
			return STATUS_ALL;
		}
		String normalized = status.trim().toLowerCase(Locale.ROOT);
		if (!STATUSES.contains(normalized)) {
			throw new IllegalArgumentException(
					"status deve essere uno tra " + String.join(", ", STATUSES));
		}
		return normalized;
	}

	private static Specification<AnomalyEntity> toSpecification(String status, Long simulatorId,
			Long buildingId, Instant from, Instant to) {
		Specification<AnomalyEntity> spec = Specification.unrestricted();
		if (STATUS_OPEN.equals(status)) {
			spec = spec.and((root, query, cb) -> cb.isNull(root.get(ACKNOWLEDGED_AT)));
		}
		if (STATUS_ACKNOWLEDGED.equals(status)) {
			spec = spec.and((root, query, cb) -> cb.isNotNull(root.get(ACKNOWLEDGED_AT)));
		}
		if (simulatorId != null) {
			spec = spec.and((root, query, cb) ->
					cb.equal(root.get(MEASUREMENT).get(SIMULATOR).get(ID), simulatorId));
		}
		if (buildingId != null) {
			spec = spec.and((root, query, cb) ->
					cb.equal(root.get(MEASUREMENT).get(SIMULATOR).get(BUILDING).get(ID), buildingId));
		}
		if (from != null) {
			spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get(OCCURRED_AT), from));
		}
		if (to != null) {
			spec = spec.and((root, query, cb) -> cb.lessThanOrEqualTo(root.get(OCCURRED_AT), to));
		}
		return spec;
	}

	private static AnomalyEntity logGenerated(AnomalyEntity anomaly) {
		log.info("anomalia generata id={} simulatorId={} grandezza={} valore={} limite={}",
				anomaly.getId(), anomaly.getMeasurement().getSimulator().getId(), anomaly.getQuantity(),
				anomaly.getMeasuredValue(), anomaly.getLimitValue());
		return anomaly;
	}

	private static Anomaly toAnomaly(AnomalyEntity entity) {
		MeasurementEntity measurement = entity.getMeasurement();
		BuildingEntity building = measurement.getSimulator().getBuilding();
		return new Anomaly(
				entity.getId(),
				measurement.getId(),
				measurement.getSimulator().getId(),
				building == null ? null : building.getId(),
				entity.getThreshold().getId(),
				entity.getQuantity(),
				entity.getMeasuredValue(),
				entity.getUnit(),
				entity.getLimitValue(),
				entity.getType(),
				entity.getOccurredAt(),
				entity.getCreatedAt(),
				entity.isAcknowledged(),
				entity.getAcknowledgedBy(),
				entity.getAcknowledgedAt());
	}
}
