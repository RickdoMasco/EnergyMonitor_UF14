package it.energymonitor.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import it.energymonitor.backend.persistence.repository.BuildingRepository;
import it.energymonitor.backend.persistence.repository.DeviceGroupRepository;
import it.energymonitor.backend.persistence.repository.MeasurementRepository;
import it.energymonitor.backend.persistence.repository.SensorSimulatorRepository;
import it.energymonitor.backend.service.MeasurementQueryService.HistoryFilter;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.jpa.domain.Specification;

@ExtendWith(MockitoExtension.class)
class MeasurementQueryServiceTests {

	private static final Long UNKNOWN_ID = 999L;
	private static final Instant EARLIER = Instant.parse("2026-01-01T00:00:00Z");
	private static final Instant LATER = Instant.parse("2026-01-02T00:00:00Z");

	@Mock
	private MeasurementRepository measurementRepository;

	@Mock
	private SensorSimulatorRepository simulatorRepository;

	@Mock
	private BuildingRepository buildingRepository;

	@Mock
	private DeviceGroupRepository groupRepository;

	private MeasurementQueryService service;

	@BeforeEach
	void setUp() {
		service = new MeasurementQueryService(
				measurementRepository, simulatorRepository, buildingRepository, groupRepository);
	}

	@Test
	void rejectsFromAfterTo() {
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> service.getHistory(new HistoryFilter(null, null, null, null, LATER, EARLIER, null)));

		assertEquals("from non può essere successivo a to", error.getMessage());
		verifyNoInteractions(measurementRepository);
	}

	@Test
	void acceptsFromEqualToTo() {
		HistoryFilter filter = new HistoryFilter(null, null, null, null, EARLIER, EARLIER, null);
		doReturn(List.of()).when(measurementRepository).findBy(any(Specification.class), any());

		assertEquals(List.of(), service.getHistory(filter));

		verify(measurementRepository).findBy(any(Specification.class), any());
	}

	@Test
	void rejectsLimitOutsideAllowedRange() {
		assertThrows(IllegalArgumentException.class,
				() -> service.getHistory(new HistoryFilter(null, null, null, null, null, null, 0)));
		assertThrows(IllegalArgumentException.class, () -> service.getHistory(new HistoryFilter(
				null, null, null, null, null, null, MeasurementQueryService.MAX_LIMIT + 1)));
		verifyNoInteractions(measurementRepository);
	}

	@Test
	void rejectsUnknownBuilding() {
		when(buildingRepository.existsById(UNKNOWN_ID)).thenReturn(false);

		UnknownReferenceException error = assertThrows(UnknownReferenceException.class,
				() -> service.getHistory(new HistoryFilter(null, UNKNOWN_ID, null, null, null, null, null)));

		assertEquals("edificio non trovato: " + UNKNOWN_ID, error.getMessage());
		verify(measurementRepository, never()).findBy(any(Specification.class), any());
	}

	@Test
	void rejectsUnknownGroupAndSimulator() {
		when(groupRepository.existsById(UNKNOWN_ID)).thenReturn(false);
		when(simulatorRepository.existsById(UNKNOWN_ID)).thenReturn(false);

		assertThrows(UnknownReferenceException.class,
				() -> service.getHistory(new HistoryFilter(null, null, UNKNOWN_ID, null, null, null, null)));
		assertThrows(UnknownReferenceException.class,
				() -> service.getHistory(new HistoryFilter(UNKNOWN_ID, null, null, null, null, null, null)));
	}

	@Test
	void latestRejectsUnknownReferences() {
		when(buildingRepository.existsById(UNKNOWN_ID)).thenReturn(false);

		assertThrows(UnknownReferenceException.class, () -> service.getLatest(null, UNKNOWN_ID, null));
		verify(measurementRepository, never()).findLatest(any(), any(), any());
	}
}
