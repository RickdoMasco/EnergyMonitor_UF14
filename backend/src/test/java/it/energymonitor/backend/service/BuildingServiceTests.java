package it.energymonitor.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import it.energymonitor.backend.api.BuildingRequests.AssignSimulator;
import it.energymonitor.backend.api.BuildingRequests.CreateBuilding;
import it.energymonitor.backend.domain.SensorSimulator;
import it.energymonitor.backend.persistence.entity.SensorSimulatorEntity;
import it.energymonitor.backend.persistence.repository.BuildingRepository;
import it.energymonitor.backend.persistence.repository.DeviceGroupRepository;
import it.energymonitor.backend.persistence.repository.SensorSimulatorRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BuildingServiceTests {

	@Mock
	private BuildingRepository buildingRepository;

	@Mock
	private DeviceGroupRepository groupRepository;

	@Mock
	private SensorSimulatorRepository simulatorRepository;

	@Mock
	private AuditService auditService;

	private BuildingService service;

	@BeforeEach
	void setUp() {
		service = new BuildingService(buildingRepository, groupRepository, simulatorRepository, auditService);
	}

	@Test
	void rejectsDuplicateBuildingNameIgnoringCase() {
		when(buildingRepository.existsByNameIgnoreCase("Sede nord")).thenReturn(true);

		assertThrows(DuplicateResourceException.class,
				() -> service.createBuilding(new CreateBuilding(" Sede nord ", null), "admin"));
		verify(buildingRepository, never()).save(any());
	}

	@Test
	void rejectsAssignmentToUnknownBuilding() {
		when(simulatorRepository.findById(1L)).thenReturn(Optional.of(simulator()));
		when(buildingRepository.findById(9L)).thenReturn(Optional.empty());

		UnknownReferenceException error = assertThrows(UnknownReferenceException.class,
				() -> service.assignSimulator(1L, new AssignSimulator(9L, null), "admin"));
		assertEquals("edificio non trovato: 9", error.getMessage());
		verify(auditService, never()).record(any(), any(), any(), any(), any(), any());
	}

	@Test
	void removesAssignmentWhenIdsAreNull() {
		when(simulatorRepository.findById(1L)).thenReturn(Optional.of(simulator()));

		SensorSimulator result = service.assignSimulator(1L, new AssignSimulator(null, null), "admin");

		assertNull(result.buildingId());
		assertNull(result.groupId());
	}

	@Test
	void deactivationIsAuditedWithPreviousAndNewValue() {
		when(simulatorRepository.findById(1L)).thenReturn(Optional.of(simulator()));

		SensorSimulator result = service.changeFunctioning(1L, false, "admin");

		assertEquals(false, result.functioning());
		verify(auditService).record(eq("admin"), eq("disattivazione"), eq(BuildingService.DEVICE),
				eq(1L), eq("functioning=true"), eq("functioning=false"));
	}

	@Test
	void unknownSimulatorIsNotFound() {
		when(simulatorRepository.findById(anyLong())).thenReturn(Optional.empty());

		assertThrows(ResourceNotFoundException.class, () -> service.changeFunctioning(5L, true, "admin"));
		verify(auditService, never()).record(anyString(), anyString(), anyString(), any(), any(), any());
	}

	private static SensorSimulatorEntity simulator() {
		return new SensorSimulatorEntity("10.1.0.1", "AA:BB:CC:00:00:01");
	}
}
