package it.energymonitor.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import it.energymonitor.backend.domain.Anomaly;
import it.energymonitor.backend.domain.AnomalyType;
import it.energymonitor.backend.domain.ThresholdScope;
import it.energymonitor.backend.persistence.entity.AnomalyEntity;
import it.energymonitor.backend.persistence.entity.MeasurementEntity;
import it.energymonitor.backend.persistence.entity.QuantityEntity;
import it.energymonitor.backend.persistence.entity.SensorSimulatorEntity;
import it.energymonitor.backend.persistence.entity.ThresholdEntity;
import it.energymonitor.backend.persistence.repository.AnomalyRepository;
import it.energymonitor.backend.persistence.repository.BuildingRepository;
import it.energymonitor.backend.persistence.repository.SensorSimulatorRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Generazione, filtri e presa visione delle anomalie, senza Spring né database. */
@ExtendWith(MockitoExtension.class)
class AnomalyServiceTests {

	private static final Instant NOW = Instant.parse("2026-12-03T09:00:00Z");
	private static final Instant MEASURED_AT = Instant.parse("2026-12-03T08:59:30Z");
	private static final long ANOMALY_ID = 11L;
	private static final String AUTHOR = "mario.rossi";
	private static final String POWER = "power";

	@Mock
	private AnomalyRepository anomalyRepository;

	@Mock
	private ThresholdService thresholdService;

	@Mock
	private SensorSimulatorRepository simulatorRepository;

	@Mock
	private BuildingRepository buildingRepository;

	@Mock
	private AuditService auditService;

	private AnomalyService service;

	@BeforeEach
	void setUp() {
		service = new AnomalyService(anomalyRepository, thresholdService, simulatorRepository,
				buildingRepository, auditService, Clock.fixed(NOW, ZoneOffset.UTC));
	}

	@Test
	void valueAboveMaxCreatesAboveMaxAnomalyWithMaxAsLimit() {
		MeasurementEntity measurement = measurement(7.5);
		when(thresholdService.findApplicable(measurement)).thenReturn(List.of(threshold(1.0, 5.0)));
		when(anomalyRepository.save(any())).thenAnswer(call -> call.getArgument(0));

		List<Anomaly> anomalies = service.evaluate(measurement);

		assertEquals(1, anomalies.size());
		Anomaly anomaly = anomalies.get(0);
		assertEquals(AnomalyType.ABOVE_MAX, anomaly.type());
		assertEquals(5.0, anomaly.limitValue());
		assertEquals(7.5, anomaly.measuredValue());
		assertEquals(POWER, anomaly.quantity());
		assertEquals("kW", anomaly.unit());
		assertEquals(MEASURED_AT, anomaly.occurredAt());
		assertEquals(NOW, anomaly.createdAt());
		assertFalse(anomaly.acknowledged());
		assertEquals(7.5, measurement.getValue());
	}

	@Test
	void valueBelowMinCreatesBelowMinAnomalyWithMinAsLimit() {
		MeasurementEntity measurement = measurement(0.5);
		when(thresholdService.findApplicable(measurement)).thenReturn(List.of(threshold(1.0, 5.0)));
		when(anomalyRepository.save(any())).thenAnswer(call -> call.getArgument(0));

		Anomaly anomaly = service.evaluate(measurement).get(0);

		assertEquals(AnomalyType.BELOW_MIN, anomaly.type());
		assertEquals(1.0, anomaly.limitValue());
	}

	@Test
	void valueWithinLimitsOrOnTheLimitCreatesNoAnomaly() {
		MeasurementEntity onTheLimit = measurement(5.0);
		MeasurementEntity withinLimits = measurement(3.0);
		when(thresholdService.findApplicable(onTheLimit)).thenReturn(List.of(threshold(1.0, 5.0)));
		when(thresholdService.findApplicable(withinLimits)).thenReturn(List.of(threshold(1.0, 5.0)));

		assertTrue(service.evaluate(onTheLimit).isEmpty());
		assertTrue(service.evaluate(withinLimits).isEmpty());
		verify(anomalyRepository, never()).save(any());
	}

	@Test
	void noApplicableThresholdCreatesNoAnomaly() {
		MeasurementEntity measurement = measurement(100.0);
		when(thresholdService.findApplicable(measurement)).thenReturn(List.of());

		assertTrue(service.evaluate(measurement).isEmpty());
		verify(anomalyRepository, never()).save(any());
	}

	@Test
	void everyViolatedThresholdCreatesItsOwnAnomaly() {
		MeasurementEntity measurement = measurement(7.5);
		when(thresholdService.findApplicable(measurement)).thenReturn(List.of(
				threshold(null, 5.0), threshold(null, 6.0), threshold(null, 10.0)));
		when(anomalyRepository.save(any())).thenAnswer(call -> call.getArgument(0));

		List<Anomaly> anomalies = service.evaluate(measurement);

		assertEquals(List.of(5.0, 6.0), anomalies.stream().map(Anomaly::limitValue).toList());
	}

	@Test
	void invalidStatusFilterIsRejected() {
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> service.getAnomalies("chiuse", null, null, null, null));

		assertEquals("status deve essere uno tra open, acknowledged, all", error.getMessage());
	}

	@Test
	void unknownBuildingFilterIsAnUnknownReference() {
		when(buildingRepository.existsById(99L)).thenReturn(false);

		assertThrows(UnknownReferenceException.class,
				() -> service.getAnomalies("open", null, 99L, null, null));
	}

	@Test
	void acknowledgeRecordsAuthorAndClockInstantAndAudit() {
		AnomalyEntity anomaly = anomaly();
		when(anomalyRepository.findByIdForUpdate(ANOMALY_ID)).thenReturn(Optional.of(anomaly));

		Anomaly result = service.acknowledge(ANOMALY_ID, "  " + AUTHOR + " ");

		assertTrue(result.acknowledged());
		assertEquals(AUTHOR, result.acknowledgedBy());
		assertEquals(NOW, result.acknowledgedAt());
		verify(auditService).record(AUTHOR, "presa visione", "anomalia", ANOMALY_ID,
				"presa in visione=no", "presa in visione=sì");
	}

	@Test
	void acknowledgeWithoutAuthorUsesUnknownAuthor() {
		when(anomalyRepository.findByIdForUpdate(ANOMALY_ID)).thenReturn(Optional.of(anomaly()));

		assertEquals(AuditService.UNKNOWN_AUTHOR, service.acknowledge(ANOMALY_ID, null).acknowledgedBy());
	}

	@Test
	void secondAcknowledgementIsAConflict() {
		AnomalyEntity anomaly = anomaly();
		anomaly.acknowledge(AUTHOR, NOW);
		when(anomalyRepository.findByIdForUpdate(ANOMALY_ID)).thenReturn(Optional.of(anomaly));

		DuplicateResourceException error = assertThrows(DuplicateResourceException.class,
				() -> service.acknowledge(ANOMALY_ID, "altro.utente"));

		assertEquals("anomalia già presa in visione da " + AUTHOR + " il " + NOW, error.getMessage());
		verify(auditService, never()).record(anyString(), anyString(), anyString(), any(), any(), any());
	}

	@Test
	void unknownAnomalyIsNotFound() {
		when(anomalyRepository.findById(ANOMALY_ID)).thenReturn(Optional.empty());

		assertThrows(ResourceNotFoundException.class, () -> service.get(ANOMALY_ID));
	}

	private static MeasurementEntity measurement(double value) {
		SensorSimulatorEntity simulator = new SensorSimulatorEntity("192.168.1.10", "AA:BB:CC:DD:EE:FF");
		return new MeasurementEntity(simulator, new QuantityEntity(POWER), value, "kW", MEASURED_AT);
	}

	private static ThresholdEntity threshold(Double min, Double max) {
		return new ThresholdEntity(POWER, ThresholdScope.ALL, null, min, max, true, NOW);
	}

	private static AnomalyEntity anomaly() {
		return new AnomalyEntity(measurement(7.5), threshold(null, 5.0), AnomalyType.ABOVE_MAX, 5.0, NOW);
	}
}
