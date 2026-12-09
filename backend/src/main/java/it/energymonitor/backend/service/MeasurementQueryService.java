package it.energymonitor.backend.service;

import it.energymonitor.backend.domain.Measurement;
import it.energymonitor.backend.persistence.entity.MeasurementEntity;
import it.energymonitor.backend.persistence.repository.BuildingRepository;
import it.energymonitor.backend.persistence.repository.DeviceGroupRepository;
import it.energymonitor.backend.persistence.repository.MeasurementRepository;
import it.energymonitor.backend.persistence.repository.SensorSimulatorRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consultazione delle misure memorizzate: storico filtrato e ultimi valori. */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class MeasurementQueryService {

	public static final int DEFAULT_LIMIT = 1000;
	public static final int MAX_LIMIT = 10000;
	private static final int MIN_LIMIT = 1;

	private static final String ID = "id";
	private static final String SIMULATOR = "simulator";
	private static final String MEASURED_AT = "measuredAt";

	private final MeasurementRepository measurementRepository;
	private final SensorSimulatorRepository simulatorRepository;
	private final BuildingRepository buildingRepository;
	private final DeviceGroupRepository groupRepository;

	/** Filtri dello storico; i campi nulli non filtrano, limit nullo vale {@link #DEFAULT_LIMIT}. */
	public record HistoryFilter(
			Long simulatorId,
			Long buildingId,
			Long groupId,
			String quantity,
			Instant from,
			Instant to,
			Integer limit) {
	}

	/**
	 * Le misure più recenti che rispettano i filtri, entro il limite, ordinate per istante
	 * crescente (adatte ai grafici).
	 */
	public List<Measurement> getHistory(HistoryFilter filter) {
		int limit = filter.limit() == null ? DEFAULT_LIMIT : filter.limit();
		if (limit < MIN_LIMIT || limit > MAX_LIMIT) {
			throw new IllegalArgumentException(
					"limit deve essere compreso tra " + MIN_LIMIT + " e " + MAX_LIMIT);
		}
		if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
			throw new IllegalArgumentException("from non può essere successivo a to");
		}
		requireReferences(filter.simulatorId(), filter.buildingId(), filter.groupId());

		Sort newestFirst = Sort.by(Sort.Order.desc(MEASURED_AT), Sort.Order.desc(ID));
		List<MeasurementEntity> newest = measurementRepository.findBy(toSpecification(filter),
				query -> query.sortBy(newestFirst).limit(limit).all());
		List<Measurement> result = new ArrayList<>(
				newest.stream().map(MeasurementQueryService::toMeasurement).toList());
		Collections.reverse(result);
		return result;
	}

	/**
	 * Ultimo valore per ogni coppia (dispositivo, grandezza), ordinato per dispositivo e grandezza.
	 * A parità di istante massimo resta la misura registrata per ultima.
	 */
	public List<Measurement> getLatest(Long simulatorId, Long buildingId, Long groupId) {
		requireReferences(simulatorId, buildingId, groupId);
		Set<String> seenPairs = new HashSet<>();
		return measurementRepository.findLatest(simulatorId, buildingId, groupId).stream()
				.filter(entity -> seenPairs.add(
						entity.getSimulator().getId() + "|" + entity.getQuantity().getId()))
				.map(MeasurementQueryService::toMeasurement)
				.toList();
	}

	private void requireReferences(Long simulatorId, Long buildingId, Long groupId) {
		if (simulatorId != null && !simulatorRepository.existsById(simulatorId)) {
			throw new UnknownReferenceException("dispositivo non trovato: " + simulatorId);
		}
		if (buildingId != null && !buildingRepository.existsById(buildingId)) {
			throw new UnknownReferenceException("edificio non trovato: " + buildingId);
		}
		if (groupId != null && !groupRepository.existsById(groupId)) {
			throw new UnknownReferenceException("gruppo non trovato: " + groupId);
		}
	}

	private static Specification<MeasurementEntity> toSpecification(HistoryFilter filter) {
		Specification<MeasurementEntity> spec = Specification.unrestricted();
		if (filter.simulatorId() != null) {
			spec = spec.and((root, query, cb) ->
					cb.equal(root.get(SIMULATOR).get(ID), filter.simulatorId()));
		}
		if (filter.buildingId() != null) {
			spec = spec.and((root, query, cb) ->
					cb.equal(root.get(SIMULATOR).get("building").get(ID), filter.buildingId()));
		}
		if (filter.groupId() != null) {
			spec = spec.and((root, query, cb) ->
					cb.equal(root.get(SIMULATOR).get("group").get(ID), filter.groupId()));
		}
		if (filter.quantity() != null && !filter.quantity().isBlank()) {
			String quantity = filter.quantity().trim().toLowerCase(Locale.ROOT);
			spec = spec.and((root, query, cb) ->
					cb.equal(cb.lower(root.get("quantity").get("name")), quantity));
		}
		if (filter.from() != null) {
			spec = spec.and((root, query, cb) ->
					cb.greaterThanOrEqualTo(root.get(MEASURED_AT), filter.from()));
		}
		if (filter.to() != null) {
			spec = spec.and((root, query, cb) ->
					cb.lessThanOrEqualTo(root.get(MEASURED_AT), filter.to()));
		}
		return spec;
	}

	private static Measurement toMeasurement(MeasurementEntity entity) {
		return new Measurement(
				entity.getId(),
				entity.getSimulator().getId(),
				entity.getQuantity().getName(),
				entity.getValue(),
				entity.getUnit(),
				entity.getMeasuredAt());
	}
}
