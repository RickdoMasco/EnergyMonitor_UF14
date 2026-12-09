package it.energymonitor.backend.service;

import it.energymonitor.backend.api.ThresholdRequests.SaveThreshold;
import it.energymonitor.backend.domain.Threshold;
import it.energymonitor.backend.domain.ThresholdScope;
import it.energymonitor.backend.persistence.entity.BuildingEntity;
import it.energymonitor.backend.persistence.entity.MeasurementEntity;
import it.energymonitor.backend.persistence.entity.SensorSimulatorEntity;
import it.energymonitor.backend.persistence.entity.ThresholdEntity;
import it.energymonitor.backend.persistence.repository.BuildingRepository;
import it.energymonitor.backend.persistence.repository.SensorSimulatorRepository;
import it.energymonitor.backend.persistence.repository.ThresholdRepository;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Configurazione delle soglie per grandezza e ambito, con audit di ogni creazione e modifica.
 * Le soglie non si cancellano: si disattivano, così lo storico resta consultabile.
 */
@Service
@Transactional
@RequiredArgsConstructor
public class ThresholdService {

	static final String THRESHOLD = "soglia";
	static final String CREATION = "creazione";
	static final String CHANGE = "modifica";

	private final ThresholdRepository thresholdRepository;
	private final BuildingRepository buildingRepository;
	private final SensorSimulatorRepository simulatorRepository;
	private final AuditService auditService;

	public Threshold create(SaveThreshold request, String author) {
		String quantity = validate(request);
		ThresholdEntity threshold = thresholdRepository.save(new ThresholdEntity(quantity,
				request.scopeType(), request.scopeId(), request.minValue(), request.maxValue(),
				isActive(request), Instant.now()));
		auditService.record(author, CREATION, THRESHOLD, threshold.getId(), null, describe(threshold));
		return toThreshold(threshold);
	}

	public Threshold update(Long id, SaveThreshold request, String author) {
		ThresholdEntity threshold = find(id);
		String quantity = validate(request);
		String before = describe(threshold);
		threshold.update(quantity, request.scopeType(), request.scopeId(), request.minValue(),
				request.maxValue(), isActive(request), Instant.now());
		auditService.record(author, CHANGE, THRESHOLD, id, before, describe(threshold));
		return toThreshold(threshold);
	}

	/** Tutte le soglie se {@code active} è nullo, altrimenti solo quelle attive o disattivate. */
	@Transactional(readOnly = true)
	public List<Threshold> getAll(Boolean active) {
		List<ThresholdEntity> thresholds = active == null
				? thresholdRepository.findAllByOrderByIdAsc()
				: thresholdRepository.findByActiveOrderByIdAsc(active);
		return thresholds.stream().map(ThresholdService::toThreshold).toList();
	}

	@Transactional(readOnly = true)
	public Threshold get(Long id) {
		return toThreshold(find(id));
	}

	/**
	 * Soglie attive che valgono per una misura: stessa grandezza e ambito {@code ALL}, oppure
	 * {@code DEVICE} uguale al dispositivo della misura, oppure {@code BUILDING} uguale all'edificio
	 * a cui il dispositivo è assegnato. Più soglie possono valere insieme e vengono restituite tutte.
	 */
	@Transactional(readOnly = true)
	public List<ThresholdEntity> findApplicable(MeasurementEntity measurement) {
		return findApplicable(measurement.getSimulator(), measurement.getQuantity().getName());
	}

	/** Come {@link #findApplicable(MeasurementEntity)}, partendo da dispositivo e nome grandezza. */
	@Transactional(readOnly = true)
	public List<ThresholdEntity> findApplicable(SensorSimulatorEntity simulator, String quantity) {
		return thresholdRepository.findByQuantityIgnoreCaseAndActiveTrue(normalizeQuantity(quantity))
				.stream()
				.filter(threshold -> appliesTo(threshold, simulator))
				.toList();
	}

	/**
	 * Semantica del superamento (decisione del team in attesa del cliente, domanda aperta n. 6 in
	 * {@code docs/domande-cliente.md}): la soglia è violata se il valore è <b>strettamente</b>
	 * minore del minimo (quando il minimo è indicato) oppure <b>strettamente</b> maggiore del
	 * massimo (quando il massimo è indicato). Un valore uguale a un limite <b>non</b> è una
	 * violazione: il limite è l'ultimo valore ancora accettabile. Un limite nullo non viene
	 * controllato.
	 */
	public static boolean isViolated(ThresholdEntity threshold, double value) {
		Double min = threshold.getMinValue();
		Double max = threshold.getMaxValue();
		return (min != null && value < min) || (max != null && value > max);
	}

	private ThresholdEntity find(Long id) {
		return thresholdRepository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("soglia non trovata: " + id));
	}

	/** Controlla le regole che legano più campi e restituisce la grandezza normalizzata. */
	private String validate(SaveThreshold request) {
		if (request.quantity() == null || request.quantity().isBlank()) {
			throw new IllegalArgumentException("quantity è obbligatorio");
		}
		if (request.scopeType() == null) {
			throw new IllegalArgumentException("scopeType è obbligatorio");
		}
		validateLimits(request.minValue(), request.maxValue());
		validateScope(request.scopeType(), request.scopeId());
		return normalizeQuantity(request.quantity());
	}

	private static void validateLimits(Double min, Double max) {
		if (min == null && max == null) {
			throw new IllegalArgumentException("indicare almeno uno tra minValue e maxValue");
		}
		if (min != null && !Double.isFinite(min)) {
			throw new IllegalArgumentException("minValue deve essere un numero finito");
		}
		if (max != null && !Double.isFinite(max)) {
			throw new IllegalArgumentException("maxValue deve essere un numero finito");
		}
		if (min != null && max != null && min >= max) {
			throw new IllegalArgumentException("minValue deve essere minore di maxValue");
		}
	}

	private void validateScope(ThresholdScope scopeType, Long scopeId) {
		if (scopeType == ThresholdScope.ALL) {
			if (scopeId != null) {
				throw new IllegalArgumentException("scopeId non va indicato per l'ambito ALL");
			}
			return;
		}
		if (scopeId == null) {
			throw new IllegalArgumentException("scopeId è obbligatorio per l'ambito " + scopeType);
		}
		if (scopeType == ThresholdScope.BUILDING && !buildingRepository.existsById(scopeId)) {
			throw new UnknownReferenceException("edificio non trovato: " + scopeId);
		}
		if (scopeType == ThresholdScope.DEVICE && !simulatorRepository.existsById(scopeId)) {
			throw new UnknownReferenceException("dispositivo non trovato: " + scopeId);
		}
	}

	private static boolean appliesTo(ThresholdEntity threshold, SensorSimulatorEntity simulator) {
		return switch (threshold.getScopeType()) {
			case ALL -> true;
			case DEVICE -> Objects.equals(threshold.getScopeId(), simulator.getId());
			case BUILDING -> {
				BuildingEntity building = simulator.getBuilding();
				yield building != null && Objects.equals(threshold.getScopeId(), building.getId());
			}
		};
	}

	private static boolean isActive(SaveThreshold request) {
		return request.active() == null || request.active();
	}

	private static String normalizeQuantity(String quantity) {
		return quantity.trim().toLowerCase(Locale.ROOT);
	}

	/** Descrizione leggibile salvata nell'audit, es. {@code grandezza=power, ambito=BUILDING 3, ...}. */
	static String describe(ThresholdEntity threshold) {
		String scope = threshold.getScopeType() == ThresholdScope.ALL
				? threshold.getScopeType().name()
				: threshold.getScopeType().name() + " " + threshold.getScopeId();
		return "grandezza=" + threshold.getQuantity()
				+ ", ambito=" + scope
				+ ", min=" + threshold.getMinValue()
				+ ", max=" + threshold.getMaxValue()
				+ ", attiva=" + threshold.isActive();
	}

	private static Threshold toThreshold(ThresholdEntity entity) {
		return new Threshold(entity.getId(), entity.getQuantity(), entity.getScopeType(),
				entity.getScopeId(), entity.getMinValue(), entity.getMaxValue(), entity.isActive(),
				entity.getCreatedAt(), entity.getUpdatedAt());
	}
}
