package it.energymonitor.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import it.energymonitor.backend.api.BackendRequests.CreateMeasurement;
import it.energymonitor.backend.api.BackendRequests.CreateSimulator;
import it.energymonitor.backend.domain.IngestionOutcome;
import it.energymonitor.backend.domain.Measurement;
import it.energymonitor.backend.persistence.entity.QuantityEntity;
import it.energymonitor.backend.persistence.entity.SensorSimulatorEntity;
import it.energymonitor.backend.persistence.repository.MeasurementRepository;
import it.energymonitor.backend.persistence.repository.QuantityRepository;
import it.energymonitor.backend.persistence.repository.RoleRepository;
import it.energymonitor.backend.persistence.repository.SensorSimulatorRepository;
import it.energymonitor.backend.persistence.repository.UserRepository;
import it.energymonitor.backend.persistence.repository.UserRoleRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Logica di registrazione e acquisizione, senza Spring né database. */
@ExtendWith(MockitoExtension.class)
class BackendServiceTests {

	@Mock
	private SensorSimulatorRepository simulatorRepository;

	@Mock
	private QuantityRepository quantityRepository;

	@Mock
	private MeasurementRepository measurementRepository;

	@Mock
	private AnomalyService anomalyService;

	@Mock
	private UserRepository userRepository;

	@Mock
	private RoleRepository roleRepository;

	@Mock
	private UserRoleRepository userRoleRepository;

	@Mock
	private JwtService jwtService;

	@Mock
	private PasswordEncoder passwordEncoder;

	private BackendService service;

	@BeforeEach
	void setUp() {
		service = new BackendService(simulatorRepository, quantityRepository, measurementRepository, 
			userRepository, roleRepository, userRoleRepository, jwtService, passwordEncoder, anomalyService);
	}

	@Test
	void savesMacAddressInCanonicalForm() {
		when(simulatorRepository.save(any())).thenAnswer(call -> call.getArgument(0));

		String saved = service.createSimulator(new CreateSimulator("192.168.1.10", "aa-bb-cc-dd-ee-ff"))
				.macAddress();

		assertEquals("AA:BB:CC:DD:EE:FF", saved);
	}

	@Test
	void checksDuplicateMacAddressInCanonicalForm() {
		when(simulatorRepository.existsByMacAddressIgnoreCase("AA:BB:CC:DD:EE:FF")).thenReturn(true);

		assertThrows(DuplicateResourceException.class,
				() -> service.createSimulator(new CreateSimulator("192.168.1.11", "aa-bb-cc-dd-ee-ff")));
		verify(simulatorRepository, never()).save(any());
	}

	@Test
	void rejectsMeasurementFromUnknownDevice() {
		when(simulatorRepository.findById(99L)).thenReturn(Optional.empty());

		UnknownDeviceException error = assertThrows(UnknownDeviceException.class,
				() -> service.createMeasurement(measurement(99L, 21.5, null)));

		assertEquals("simulatore non trovato: 99", error.getMessage());
		verify(measurementRepository, never()).save(any());
	}

	@Test
	void rejectsNonFiniteValue() {
		when(simulatorRepository.findById(1L)).thenReturn(Optional.of(simulator()));

		InvalidMeasurementException error = assertThrows(InvalidMeasurementException.class,
				() -> service.createMeasurement(measurement(1L, Double.NaN, null)));

		assertEquals("value deve essere un numero finito", error.getMessage());
		verify(measurementRepository, never()).save(any());
	}

	@Test
	void reusesExistingQuantityIgnoringCase() {
		when(simulatorRepository.findById(1L)).thenReturn(Optional.of(simulator()));
		when(quantityRepository.findByNameIgnoreCase("Temperature"))
				.thenReturn(Optional.of(new QuantityEntity("temperature")));
		when(measurementRepository.save(any())).thenAnswer(call -> call.getArgument(0));

		Measurement saved = service.createMeasurement(new CreateMeasurement(1L, "Temperature", 21.5, "C", null));

		assertEquals("temperature", saved.quantity());
		verify(quantityRepository, never()).save(any());
	}

	@Test
	void usesReceptionTimeWhenMeasuredAtIsMissingAndRecordsAcceptedContact() {
		SensorSimulatorEntity simulator = simulator();
		when(simulatorRepository.findById(1L)).thenReturn(Optional.of(simulator));
		when(quantityRepository.findByNameIgnoreCase("temperature"))
				.thenReturn(Optional.of(new QuantityEntity("temperature")));
		when(measurementRepository.save(any())).thenAnswer(call -> call.getArgument(0));
		Instant before = Instant.now();

		Measurement saved = service.createMeasurement(measurement(1L, 21.5, null));

		assertFalse(saved.measuredAt().isBefore(before));
		assertEquals(saved.measuredAt(), simulator.getLastContactAt());
		assertEquals(IngestionOutcome.ACCEPTED, simulator.getLastOutcome());
	}

	@Test
	void keepsMeasuredAtSentByTheDevice() {
		Instant measuredAt = Instant.parse("2026-11-30T10:00:00Z");
		when(simulatorRepository.findById(1L)).thenReturn(Optional.of(simulator()));
		when(quantityRepository.findByNameIgnoreCase("temperature"))
				.thenReturn(Optional.of(new QuantityEntity("temperature")));
		when(measurementRepository.save(any())).thenAnswer(call -> call.getArgument(0));

		assertEquals(measuredAt, service.createMeasurement(measurement(1L, 21.5, measuredAt)).measuredAt());
	}

	@Test
	void evaluatesThresholdsOnTheAcceptedMeasurement() {
		when(simulatorRepository.findById(1L)).thenReturn(Optional.of(simulator()));
		when(quantityRepository.findByNameIgnoreCase("temperature"))
				.thenReturn(Optional.of(new QuantityEntity("temperature")));
		when(measurementRepository.save(any())).thenAnswer(call -> call.getArgument(0));

		service.createMeasurement(measurement(1L, 21.5, null));

		verify(anomalyService).evaluate(any());
	}

	private static CreateMeasurement measurement(Long simulatorId, double value, Instant measuredAt) {
		return new CreateMeasurement(simulatorId, "temperature", value, "C", measuredAt);
	}

	private static SensorSimulatorEntity simulator() {
		return new SensorSimulatorEntity("192.168.1.10", "AA:BB:CC:DD:EE:FF");
	}
}
