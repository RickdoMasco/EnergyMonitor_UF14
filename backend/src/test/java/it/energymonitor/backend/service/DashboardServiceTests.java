package it.energymonitor.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import it.energymonitor.backend.domain.AnomalyType;
import it.energymonitor.backend.domain.DashboardAnomaly;
import it.energymonitor.backend.domain.DashboardAnomalySeverity;
import it.energymonitor.backend.domain.DashboardData;
import it.energymonitor.backend.domain.DashboardKpi;
import it.energymonitor.backend.domain.DashboardKpiStatus;
import it.energymonitor.backend.domain.DashboardScope;
import it.energymonitor.backend.domain.DashboardScopes;
import it.energymonitor.backend.domain.DashboardTrendPoint;
import it.energymonitor.backend.domain.IngestionOutcome;
import it.energymonitor.backend.domain.Measurement;
import it.energymonitor.backend.domain.ThresholdScope;
import it.energymonitor.backend.persistence.entity.AnomalyEntity;
import it.energymonitor.backend.persistence.entity.BuildingEntity;
import it.energymonitor.backend.persistence.entity.DeviceGroupEntity;
import it.energymonitor.backend.persistence.entity.MeasurementEntity;
import it.energymonitor.backend.persistence.entity.QuantityEntity;
import it.energymonitor.backend.persistence.entity.SensorSimulatorEntity;
import it.energymonitor.backend.persistence.entity.ThresholdEntity;
import it.energymonitor.backend.persistence.repository.AnomalyRepository;
import it.energymonitor.backend.persistence.repository.BuildingRepository;
import it.energymonitor.backend.persistence.repository.DeviceGroupRepository;
import it.energymonitor.backend.persistence.repository.SensorSimulatorRepository;
import it.energymonitor.backend.service.MeasurementQueryService.HistoryFilter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

/** Indicatori, trend, anomalie e validazioni della dashboard, senza Spring né database. */
@ExtendWith(MockitoExtension.class)
class DashboardServiceTests {

	private static final long OFFLINE_AFTER_SECONDS = 300;
	/** 10:30 UTC = 11:30 a Roma (ora solare, UTC+1). */
	private static final Instant NOW = Instant.parse("2026-12-03T10:30:00Z");
	private static final Instant RECENT = NOW.minusSeconds(60);
	private static final long BUILDING_ID = 7L;
	private static final long GROUP_ID = 4L;
	private static final long UNKNOWN_ID = 999L;
	private static final String BUILDING = "building";
	private static final String GROUP = "group";

	@Mock
	private BuildingRepository buildingRepository;

	@Mock
	private DeviceGroupRepository groupRepository;

	@Mock
	private SensorSimulatorRepository simulatorRepository;

	@Mock
	private AnomalyRepository anomalyRepository;

	@Mock
	private MeasurementQueryService measurementQueryService;

	private DashboardService service;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
		SourceStatusService sourceStatusService =
				new SourceStatusService(simulatorRepository, clock, OFFLINE_AFTER_SECONDS);
		service = new DashboardService(buildingRepository, groupRepository, simulatorRepository,
				anomalyRepository, sourceStatusService, measurementQueryService, clock,
				OFFLINE_AFTER_SECONDS);
	}

	@Test
	void scopesListBuildingsAndGroupsWithTheirType() {
		BuildingEntity building = new BuildingEntity("Sede centrale", null);
		ReflectionTestUtils.setField(building, "id", BUILDING_ID);
		DeviceGroupEntity group = new DeviceGroupEntity("Climatizzazione");
		ReflectionTestUtils.setField(group, "id", GROUP_ID);
		when(buildingRepository.findAllByOrderByNameAsc()).thenReturn(List.of(building));
		when(groupRepository.findAllByOrderByNameAsc()).thenReturn(List.of(group));

		DashboardScopes scopes = service.getScopes();

		assertEquals(List.of(new DashboardScope(BUILDING_ID, "Sede centrale", BUILDING)), scopes.buildings());
		assertEquals(List.of(new DashboardScope(GROUP_ID, "Climatizzazione", GROUP)), scopes.groups());
	}

	@Test
	void computesKpisOfABuilding() {
		stubBuilding(
				List.of(device(1L, RECENT), device(2L, RECENT), device(3L, NOW.minusSeconds(3600))),
				List.of(
						latest(1L, "power", 2.5),
						latest(2L, "power", 1.25),
						latest(1L, "temperature", 20.0),
						latest(2L, "temperature", 21.5),
						latest(1L, "humidity", 40.0),
						latest(2L, "humidity", 45.04)),
				2);

		DashboardData data = service.getDashboard(BUILDING, BUILDING_ID);

		assertEquals(5, data.kpis().size());
		assertKpi(data.kpis().get(0), "Dispositivi online", "2 / 3", null, DashboardKpiStatus.WARNING);
		assertKpi(data.kpis().get(1), "Anomalie da gestire", 2L, null, DashboardKpiStatus.WARNING);
		assertKpi(data.kpis().get(2), "Potenza attuale", 3.75, "kW", null);
		assertKpi(data.kpis().get(3), "Temperatura media", 20.8, "Cel", null);
		assertKpi(data.kpis().get(4), "Umidità media", 42.5, "%", null);
		assertEquals(RECENT, data.lastUpdatedAt());
		assertFalse(data.stale());
	}

	@Test
	void devicesOnlineIsNormalWhenAllOnlineAndCriticalWhenNoneOnline() {
		stubBuilding(List.of(device(1L, RECENT), device(2L, RECENT)), List.of(), 0);
		assertKpi(service.getDashboard(BUILDING, BUILDING_ID).kpis().get(0),
				"Dispositivi online", "2 / 2", null, DashboardKpiStatus.NORMAL);

		SensorSimulatorEntity disabled = device(2L, RECENT);
		disabled.changeFunctioning(false);
		stubBuilding(List.of(device(1L, null), disabled), List.of(), 0);
		assertKpi(service.getDashboard(BUILDING, BUILDING_ID).kpis().get(0),
				"Dispositivi online", "0 / 2", null, DashboardKpiStatus.CRITICAL);
	}

	@Test
	void openAnomaliesStatusFollowsTheCount() {
		stubBuilding(List.of(), List.of(), 0);
		assertEquals(DashboardKpiStatus.NORMAL, service.getDashboard(BUILDING, BUILDING_ID).kpis().get(1).status());

		stubBuilding(List.of(), List.of(), 1);
		assertEquals(DashboardKpiStatus.WARNING, service.getDashboard(BUILDING, BUILDING_ID).kpis().get(1).status());

		stubBuilding(List.of(), List.of(), DashboardService.OPEN_ANOMALIES_CRITICAL_FROM);
		DashboardKpi critical = service.getDashboard(BUILDING, BUILDING_ID).kpis().get(1);
		assertEquals(DashboardService.OPEN_ANOMALIES_CRITICAL_FROM, critical.value());
		assertEquals(DashboardKpiStatus.CRITICAL, critical.status());
	}

	@Test
	void severityDependsOnRelativeDeviationFromTheLimit() {
		assertEquals(DashboardAnomalySeverity.LOW, DashboardService.severityOf(5.2, 5.0));
		assertEquals(DashboardAnomalySeverity.LOW, DashboardService.severityOf(5.25, 5.0));
		assertEquals(DashboardAnomalySeverity.MEDIUM, DashboardService.severityOf(5.3, 5.0));
		assertEquals(DashboardAnomalySeverity.HIGH, DashboardService.severityOf(6.1, 5.0));
		assertEquals(DashboardAnomalySeverity.HIGH, DashboardService.severityOf(7.5, 5.0));
		assertEquals(DashboardAnomalySeverity.CRITICAL, DashboardService.severityOf(7.6, 5.0));
		assertEquals(DashboardAnomalySeverity.CRITICAL, DashboardService.severityOf(4.0, 10.0));
		assertEquals(DashboardAnomalySeverity.MEDIUM, DashboardService.severityOf(-10.6, -10.0));
	}

	@Test
	void severityWithZeroLimitUsesAbsoluteDeviation() {
		assertEquals(DashboardAnomalySeverity.LOW, DashboardService.severityOf(0.03, 0.0));
		assertEquals(DashboardAnomalySeverity.MEDIUM, DashboardService.severityOf(-0.1, 0.0));
		assertEquals(DashboardAnomalySeverity.HIGH, DashboardService.severityOf(0.3, 0.0));
		assertEquals(DashboardAnomalySeverity.CRITICAL, DashboardService.severityOf(-0.6, 0.0));
	}

	@Test
	void mapsRecentAnomaliesWithTitleDescriptionAndSeverity() {
		AnomalyEntity above = anomaly(3L, "power", 7.5, "kW", 5.0, AnomalyType.ABOVE_MAX);
		AnomalyEntity below = anomaly(3L, "temperature", 12.0, "Cel", 18.0, AnomalyType.BELOW_MIN);
		below.acknowledge("mario.rossi", NOW);
		stubBuilding(List.of(), List.of(), 1, List.of(above, below));

		List<DashboardAnomaly> anomalies = service.getDashboard(BUILDING, BUILDING_ID).anomalies();

		assertEquals(2, anomalies.size());
		DashboardAnomaly first = anomalies.get(0);
		assertEquals("power sopra il massimo", first.title());
		assertEquals("Valore 7.5 kW, limite 5.0 kW (dispositivo 3)", first.description());
		assertEquals(DashboardAnomalySeverity.HIGH, first.severity());
		assertEquals(RECENT, first.occurredAt());
		assertFalse(first.acknowledged());
		DashboardAnomaly second = anomalies.get(1);
		assertEquals("temperature sotto il minimo", second.title());
		assertEquals("Valore 12.0 Cel, limite 18.0 Cel (dispositivo 3)", second.description());
		assertEquals(DashboardAnomalySeverity.HIGH, second.severity());
		assertTrue(second.acknowledged());

		ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
		verify(anomalyRepository).findAll(any(Specification.class), page.capture());
		assertEquals(DashboardService.RECENT_ANOMALIES, page.getValue().getPageSize());
	}

	@Test
	void trendAveragesPowerPerHourWithRomeLabels() {
		stubBuilding(List.of(), List.of(), 0);
		Instant eightUtc = Instant.parse("2026-12-03T08:00:00Z");
		Instant tenUtc = Instant.parse("2026-12-03T10:00:00Z");
		when(measurementQueryService.getHistory(any())).thenAnswer(call -> {
			HistoryFilter filter = call.getArgument(0);
			if (filter.from().equals(eightUtc)) {
				return List.of(power(eightUtc.plusSeconds(600), 2.0), power(eightUtc.plusSeconds(3000), 3.0));
			}
			if (filter.from().equals(tenUtc)) {
				return List.of(power(tenUtc.plusSeconds(300), 4.333));
			}
			return List.of();
		});

		List<DashboardTrendPoint> trend = service.getDashboard(BUILDING, BUILDING_ID).trend();

		assertEquals(List.of(
				new DashboardTrendPoint("09:00", 2.5, "kW"),
				new DashboardTrendPoint("11:00", 4.33, "kW")), trend);
		ArgumentCaptor<HistoryFilter> filters = ArgumentCaptor.forClass(HistoryFilter.class);
		verify(measurementQueryService, times(DashboardService.TREND_HOURS)).getHistory(filters.capture());
		assertEquals(new HistoryFilter(null, BUILDING_ID, null, "power",
				Instant.parse("2026-12-02T11:00:00Z"), Instant.parse("2026-12-02T11:59:59.999999Z"),
				MeasurementQueryService.MAX_LIMIT), filters.getAllValues().get(0));
		assertEquals(new HistoryFilter(null, BUILDING_ID, null, "power", tenUtc, NOW,
				MeasurementQueryService.MAX_LIMIT), filters.getAllValues().get(DashboardService.TREND_HOURS - 1));
	}

	@Test
	void trendSumsTheHourlyAverageOfEachDevice() {
		stubBuilding(List.of(), List.of(), 0);
		Instant tenUtc = Instant.parse("2026-12-03T10:00:00Z");
		when(measurementQueryService.getHistory(any())).thenAnswer(call -> {
			HistoryFilter filter = call.getArgument(0);
			return filter.from().equals(tenUtc)
					? List.of(
							new Measurement(1L, 1L, "power", 2.0, "kW", tenUtc.plusSeconds(60)),
							new Measurement(2L, 1L, "power", 4.0, "kW", tenUtc.plusSeconds(120)),
							new Measurement(3L, 2L, "power", 1.5, "kW", tenUtc.plusSeconds(180)))
					: List.of();
		});

		assertEquals(List.of(new DashboardTrendPoint("11:00", 4.5, "kW")),
				service.getDashboard(BUILDING, BUILDING_ID).trend());
	}

	@Test
	void kpisIgnoreValuesOfDevicesThatStoppedSending() {
		Instant old = NOW.minusSeconds(OFFLINE_AFTER_SECONDS + 1);
		stubBuilding(List.of(), List.of(
				latest(1L, "power", 2.0),
				new Measurement(9L, 2L, "power", 50.0, "kW", old),
				new Measurement(10L, 2L, "temperature", 35.0, "Cel", old)), 0);

		DashboardData data = service.getDashboard(BUILDING, BUILDING_ID);

		assertKpi(data.kpis().get(2), "Potenza attuale", 2.0, "kW", null);
		assertNull(data.kpis().get(3).value());
		assertFalse(data.stale());
	}

	@Test
	void trendUsesSummerTimeOffset() {
		Instant summerNow = Instant.parse("2026-07-15T10:30:00Z");
		Clock clock = Clock.fixed(summerNow, ZoneOffset.UTC);
		service = new DashboardService(buildingRepository, groupRepository, simulatorRepository,
				anomalyRepository, new SourceStatusService(simulatorRepository, clock, OFFLINE_AFTER_SECONDS),
				measurementQueryService, clock, OFFLINE_AFTER_SECONDS);
		stubBuilding(List.of(), List.of(), 0);
		Instant tenUtc = Instant.parse("2026-07-15T10:00:00Z");
		when(measurementQueryService.getHistory(any())).thenAnswer(call -> {
			HistoryFilter filter = call.getArgument(0);
			return filter.from().equals(tenUtc) ? List.of(power(tenUtc.plusSeconds(300), 1.0)) : List.of();
		});

		assertEquals(List.of(new DashboardTrendPoint("12:00", 1.0, "kW")),
				service.getDashboard(BUILDING, BUILDING_ID).trend());
	}

	@Test
	void dataOlderThanOfflineThresholdIsStale() {
		Instant old = NOW.minusSeconds(OFFLINE_AFTER_SECONDS + 1);
		stubBuilding(List.of(), List.of(new Measurement(1L, 1L, "power", 1.0, "kW", old)), 0);
		DashboardData data = service.getDashboard(BUILDING, BUILDING_ID);
		assertEquals(old, data.lastUpdatedAt());
		assertTrue(data.stale());

		Instant atThreshold = NOW.minusSeconds(OFFLINE_AFTER_SECONDS);
		stubBuilding(List.of(), List.of(new Measurement(1L, 1L, "power", 1.0, "kW", atThreshold)), 0);
		assertFalse(service.getDashboard(BUILDING, BUILDING_ID).stale());
	}

	@Test
	void emptyGroupHasNoDataAndIsStale() {
		when(groupRepository.existsById(GROUP_ID)).thenReturn(true);
		when(simulatorRepository.findByGroupIdOrderByIdAsc(GROUP_ID)).thenReturn(List.of());
		when(measurementQueryService.getLatest(null, null, GROUP_ID)).thenReturn(List.of());
		when(anomalyRepository.count(any(Specification.class))).thenReturn(0L);
		when(anomalyRepository.findAll(any(Specification.class), any(Pageable.class)))
				.thenReturn(new PageImpl<>(List.of()));

		DashboardData data = service.getDashboard(" Group ", GROUP_ID);

		assertKpi(data.kpis().get(0), "Dispositivi online", "0 / 0", null, DashboardKpiStatus.NORMAL);
		assertKpi(data.kpis().get(1), "Anomalie da gestire", 0L, null, DashboardKpiStatus.NORMAL);
		assertNull(data.kpis().get(2).value());
		assertNull(data.kpis().get(3).value());
		assertNull(data.kpis().get(4).value());
		assertTrue(data.trend().isEmpty());
		assertTrue(data.anomalies().isEmpty());
		assertNull(data.lastUpdatedAt());
		assertTrue(data.stale());
	}

	@Test
	void rejectsUnknownScopeType() {
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> service.getDashboard("room", BUILDING_ID));
		assertEquals("scopeType deve essere uno tra building, group", error.getMessage());
		assertThrows(IllegalArgumentException.class, () -> service.getDashboard(null, BUILDING_ID));
		verifyNoInteractions(buildingRepository, groupRepository, measurementQueryService, anomalyRepository);
	}

	@Test
	void rejectsUnknownBuildingAndGroup() {
		when(buildingRepository.existsById(UNKNOWN_ID)).thenReturn(false);
		when(groupRepository.existsById(UNKNOWN_ID)).thenReturn(false);

		UnknownReferenceException building = assertThrows(UnknownReferenceException.class,
				() -> service.getDashboard(BUILDING, UNKNOWN_ID));
		UnknownReferenceException group = assertThrows(UnknownReferenceException.class,
				() -> service.getDashboard(GROUP, UNKNOWN_ID));

		assertEquals("edificio non trovato: " + UNKNOWN_ID, building.getMessage());
		assertEquals("gruppo non trovato: " + UNKNOWN_ID, group.getMessage());
		verifyNoInteractions(measurementQueryService, anomalyRepository);
	}

	private void stubBuilding(List<SensorSimulatorEntity> devices, List<Measurement> latest, long openAnomalies) {
		stubBuilding(devices, latest, openAnomalies, List.of());
	}

	private void stubBuilding(List<SensorSimulatorEntity> devices, List<Measurement> latest,
			long openAnomalies, List<AnomalyEntity> recent) {
		when(buildingRepository.existsById(BUILDING_ID)).thenReturn(true);
		when(simulatorRepository.findByBuildingIdOrderByIdAsc(BUILDING_ID)).thenReturn(devices);
		when(measurementQueryService.getLatest(null, BUILDING_ID, null)).thenReturn(latest);
		when(anomalyRepository.count(any(Specification.class))).thenReturn(openAnomalies);
		when(anomalyRepository.findAll(any(Specification.class), any(Pageable.class)))
				.thenReturn(new PageImpl<>(recent));
	}

	private static void assertKpi(DashboardKpi kpi, String label, Object value, String unit,
			DashboardKpiStatus status) {
		assertEquals(label, kpi.label());
		assertEquals(value, kpi.value());
		assertEquals(unit, kpi.unit());
		assertEquals(status, kpi.status());
	}

	private static SensorSimulatorEntity device(long id, Instant lastContactAt) {
		SensorSimulatorEntity simulator = new SensorSimulatorEntity("10.0.0." + id, "AA:BB:CC:00:00:0" + id);
		ReflectionTestUtils.setField(simulator, "id", id);
		if (lastContactAt != null) {
			simulator.recordContact(IngestionOutcome.ACCEPTED, null, lastContactAt);
		}
		return simulator;
	}

	private static Measurement latest(long simulatorId, String quantity, double value) {
		return new Measurement(simulatorId, simulatorId, quantity, value, "", RECENT);
	}

	private static Measurement power(Instant measuredAt, double value) {
		return new Measurement(1L, 1L, "power", value, "kW", measuredAt);
	}

	private static AnomalyEntity anomaly(long simulatorId, String quantity, double value, String unit,
			double limit, AnomalyType type) {
		MeasurementEntity measurement = new MeasurementEntity(
				device(simulatorId, RECENT), new QuantityEntity(quantity), value, unit, RECENT);
		ThresholdEntity threshold = new ThresholdEntity(quantity, ThresholdScope.ALL, null, null, null, true, NOW);
		return new AnomalyEntity(measurement, threshold, type, limit, NOW);
	}
}
