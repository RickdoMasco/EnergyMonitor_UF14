package it.energymonitor.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import it.energymonitor.backend.api.ThresholdRequests.SaveThreshold;
import it.energymonitor.backend.domain.Threshold;
import it.energymonitor.backend.domain.ThresholdScope;
import it.energymonitor.backend.persistence.entity.BuildingEntity;
import it.energymonitor.backend.persistence.entity.MeasurementEntity;
import it.energymonitor.backend.persistence.entity.QuantityEntity;
import it.energymonitor.backend.persistence.entity.SensorSimulatorEntity;
import it.energymonitor.backend.persistence.entity.ThresholdEntity;
import it.energymonitor.backend.persistence.repository.BuildingRepository;
import it.energymonitor.backend.persistence.repository.SensorSimulatorRepository;
import it.energymonitor.backend.persistence.repository.ThresholdRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ThresholdServiceTests {

	private static final long THRESHOLD_ID = 7L;
	private static final long BUILDING_ID = 3L;
	private static final long OTHER_BUILDING_ID = 4L;
	private static final long DEVICE_ID = 5L;
	private static final long OTHER_DEVICE_ID = 6L;
	private static final String POWER = "power";

	@Mock
	private ThresholdRepository thresholdRepository;

	@Mock
	private BuildingRepository buildingRepository;

	@Mock
	private SensorSimulatorRepository simulatorRepository;

	@Mock
	private AuditService auditService;

	private ThresholdService service;

	@BeforeEach
	void setUp() {
		service = new ThresholdService(thresholdRepository, buildingRepository, simulatorRepository,
				auditService);
	}

	@Test
	void rejectsThresholdWithoutLimits() {
		assertInvalid(request(ThresholdScope.ALL, null, null, null),
				"indicare almeno uno tra minValue e maxValue");
	}

	@Test
	void rejectsMinNotLowerThanMax() {
		assertInvalid(request(ThresholdScope.ALL, null, 5.0, 5.0),
				"minValue deve essere minore di maxValue");
		assertInvalid(request(ThresholdScope.ALL, null, 6.0, 5.0),
				"minValue deve essere minore di maxValue");
	}

	@Test
	void rejectsNonFiniteLimits() {
		assertInvalid(request(ThresholdScope.ALL, null, Double.NaN, null),
				"minValue deve essere un numero finito");
		assertInvalid(request(ThresholdScope.ALL, null, null, Double.POSITIVE_INFINITY),
				"maxValue deve essere un numero finito");
	}

	@Test
	void requiresScopeIdForBuildingAndDevice() {
		assertInvalid(request(ThresholdScope.BUILDING, null, null, 5.0),
				"scopeId è obbligatorio per l'ambito BUILDING");
		assertInvalid(request(ThresholdScope.DEVICE, null, null, 5.0),
				"scopeId è obbligatorio per l'ambito DEVICE");
	}

	@Test
	void rejectsScopeIdForAllDevices() {
		assertInvalid(request(ThresholdScope.ALL, BUILDING_ID, null, 5.0),
				"scopeId non va indicato per l'ambito ALL");
	}

	@Test
	void rejectsUnknownBuildingOrDevice() {
		when(buildingRepository.existsById(BUILDING_ID)).thenReturn(false);
		when(simulatorRepository.existsById(DEVICE_ID)).thenReturn(false);

		UnknownReferenceException building = assertThrows(UnknownReferenceException.class,
				() -> service.create(request(ThresholdScope.BUILDING, BUILDING_ID, null, 5.0), "anna"));
		UnknownReferenceException device = assertThrows(UnknownReferenceException.class,
				() -> service.create(request(ThresholdScope.DEVICE, DEVICE_ID, null, 5.0), "anna"));

		assertEquals("edificio non trovato: " + BUILDING_ID, building.getMessage());
		assertEquals("dispositivo non trovato: " + DEVICE_ID, device.getMessage());
		verify(thresholdRepository, never()).save(any());
	}

	@Test
	void createNormalizesQuantityDefaultsToActiveAndIsAudited() {
		when(buildingRepository.existsById(BUILDING_ID)).thenReturn(true);
		when(thresholdRepository.save(any(ThresholdEntity.class))).thenAnswer(invocation -> {
			ThresholdEntity saved = invocation.getArgument(0);
			ReflectionTestUtils.setField(saved, "id", THRESHOLD_ID);
			return saved;
		});

		Threshold result = service.create(
				new SaveThreshold("  Power ", ThresholdScope.BUILDING, BUILDING_ID, null, 5.0, null),
				"anna");

		assertEquals(POWER, result.quantity());
		assertTrue(result.active());
		verify(auditService).record("anna", "creazione", "soglia", THRESHOLD_ID, null,
				"grandezza=power, ambito=BUILDING 3, min=null, max=5.0, attiva=true");
	}

	@Test
	void updateIsAuditedWithPreviousAndNewValue() {
		ThresholdEntity existing = threshold(ThresholdScope.ALL, null, 1.0, 5.0, true);
		when(thresholdRepository.findById(THRESHOLD_ID)).thenReturn(Optional.of(existing));

		Threshold result = service.update(THRESHOLD_ID,
				new SaveThreshold(POWER, ThresholdScope.ALL, null, null, 8.0, false), "anna");

		assertFalse(result.active());
		assertEquals(8.0, result.maxValue());
		verify(auditService).record("anna", "modifica", "soglia", THRESHOLD_ID,
				"grandezza=power, ambito=ALL, min=1.0, max=5.0, attiva=true",
				"grandezza=power, ambito=ALL, min=null, max=8.0, attiva=false");
	}

	@Test
	void updateOfUnknownThresholdIsNotFound() {
		when(thresholdRepository.findById(THRESHOLD_ID)).thenReturn(Optional.empty());

		assertThrows(ResourceNotFoundException.class, () -> service.update(THRESHOLD_ID,
				request(ThresholdScope.ALL, null, null, 5.0), "anna"));
		verify(auditService, never()).record(any(), any(), any(), any(), any(), any());
	}

	@Test
	void violationIsStrictlyBelowMinOrAboveMax() {
		ThresholdEntity both = threshold(ThresholdScope.ALL, null, 10.0, 20.0, true);

		assertTrue(ThresholdService.isViolated(both, 9.9));
		assertTrue(ThresholdService.isViolated(both, 20.1));
		assertFalse(ThresholdService.isViolated(both, 15.0));
		assertFalse(ThresholdService.isViolated(both, 10.0));
		assertFalse(ThresholdService.isViolated(both, 20.0));
	}

	@Test
	void violationChecksOnlyTheLimitsThatArePresent() {
		ThresholdEntity onlyMin = threshold(ThresholdScope.ALL, null, 10.0, null, true);
		ThresholdEntity onlyMax = threshold(ThresholdScope.ALL, null, null, 20.0, true);

		assertTrue(ThresholdService.isViolated(onlyMin, 9.0));
		assertFalse(ThresholdService.isViolated(onlyMin, 1_000_000.0));
		assertTrue(ThresholdService.isViolated(onlyMax, 21.0));
		assertFalse(ThresholdService.isViolated(onlyMax, -1_000_000.0));
	}

	@Test
	void applicableThresholdsIncludeAllDeviceAndBuildingOfTheDevice() {
		ThresholdEntity all = threshold(ThresholdScope.ALL, null, null, 5.0, true);
		ThresholdEntity sameDevice = threshold(ThresholdScope.DEVICE, DEVICE_ID, null, 5.0, true);
		ThresholdEntity otherDevice = threshold(ThresholdScope.DEVICE, OTHER_DEVICE_ID, null, 5.0, true);
		ThresholdEntity sameBuilding = threshold(ThresholdScope.BUILDING, BUILDING_ID, null, 5.0, true);
		ThresholdEntity otherBuilding =
				threshold(ThresholdScope.BUILDING, OTHER_BUILDING_ID, null, 5.0, true);
		when(thresholdRepository.findByQuantityIgnoreCaseAndActiveTrue(POWER))
				.thenReturn(List.of(all, sameDevice, otherDevice, sameBuilding, otherBuilding));

		List<ThresholdEntity> result = service.findApplicable(measurement(device(building())));

		assertEquals(List.of(all, sameDevice, sameBuilding), result);
	}

	@Test
	void buildingThresholdsDoNotApplyToUnassignedDevice() {
		ThresholdEntity all = threshold(ThresholdScope.ALL, null, null, 5.0, true);
		ThresholdEntity building = threshold(ThresholdScope.BUILDING, BUILDING_ID, null, 5.0, true);
		when(thresholdRepository.findByQuantityIgnoreCaseAndActiveTrue(POWER))
				.thenReturn(List.of(all, building));

		assertEquals(List.of(all), service.findApplicable(device(null), " Power "));
	}

	@Test
	void inactiveThresholdsAreExcludedByTheQuery() {
		when(thresholdRepository.findByQuantityIgnoreCaseAndActiveTrue(POWER)).thenReturn(List.of());

		assertTrue(service.findApplicable(measurement(device(building()))).isEmpty());
		verify(thresholdRepository).findByQuantityIgnoreCaseAndActiveTrue(POWER);
	}

	private void assertInvalid(SaveThreshold request, String expectedMessage) {
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> service.create(request, "anna"));
		assertEquals(expectedMessage, error.getMessage());
		verify(thresholdRepository, never()).save(any());
	}

	private static SaveThreshold request(ThresholdScope scope, Long scopeId, Double min, Double max) {
		return new SaveThreshold(POWER, scope, scopeId, min, max, true);
	}

	private static ThresholdEntity threshold(ThresholdScope scope, Long scopeId, Double min, Double max,
			boolean active) {
		return new ThresholdEntity(POWER, scope, scopeId, min, max, active, Instant.EPOCH);
	}

	private static BuildingEntity building() {
		BuildingEntity building = new BuildingEntity("Sede nord", null);
		ReflectionTestUtils.setField(building, "id", BUILDING_ID);
		return building;
	}

	private static SensorSimulatorEntity device(BuildingEntity building) {
		SensorSimulatorEntity device = new SensorSimulatorEntity("10.1.0.1", "AA:BB:CC:00:00:01");
		ReflectionTestUtils.setField(device, "id", DEVICE_ID);
		device.assign(building, null);
		return device;
	}

	private static MeasurementEntity measurement(SensorSimulatorEntity device) {
		return new MeasurementEntity(device, new QuantityEntity(POWER), 1.0, "kW", Instant.EPOCH);
	}
}
