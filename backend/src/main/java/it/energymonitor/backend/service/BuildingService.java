package it.energymonitor.backend.service;

import it.energymonitor.backend.api.BuildingRequests.AssignSimulator;
import it.energymonitor.backend.api.BuildingRequests.CreateBuilding;
import it.energymonitor.backend.api.BuildingRequests.CreateGroup;
import it.energymonitor.backend.domain.Building;
import it.energymonitor.backend.domain.DeviceGroup;
import it.energymonitor.backend.domain.SensorSimulator;
import it.energymonitor.backend.persistence.entity.BuildingEntity;
import it.energymonitor.backend.persistence.entity.DeviceGroupEntity;
import it.energymonitor.backend.persistence.entity.SensorSimulatorEntity;
import it.energymonitor.backend.persistence.repository.BuildingRepository;
import it.energymonitor.backend.persistence.repository.DeviceGroupRepository;
import it.energymonitor.backend.persistence.repository.SensorSimulatorRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Anagrafica di edifici e gruppi e loro associazione ai dispositivi. */
@Service
@Transactional
@RequiredArgsConstructor
public class BuildingService {

	static final String BUILDING = "edificio";
	static final String GROUP = "gruppo";
	static final String DEVICE = "dispositivo";

	private final BuildingRepository buildingRepository;
	private final DeviceGroupRepository groupRepository;
	private final SensorSimulatorRepository simulatorRepository;
	private final AuditService auditService;

	public Building createBuilding(CreateBuilding request, String author) {
		String name = request.name().trim();
		if (buildingRepository.existsByNameIgnoreCase(name)) {
			throw new DuplicateResourceException("edificio già registrato con nome: " + name);
		}
		BuildingEntity building = buildingRepository.save(
				new BuildingEntity(name, blankToNull(request.address())));
		auditService.record(author, "creazione", BUILDING, building.getId(), null, describe(building));
		return toBuilding(building);
	}

	@Transactional(readOnly = true)
	public List<Building> getBuildings() {
		return buildingRepository.findAllByOrderByNameAsc().stream().map(this::toBuilding).toList();
	}

	public DeviceGroup createGroup(CreateGroup request, String author) {
		String name = request.name().trim();
		if (groupRepository.existsByNameIgnoreCase(name)) {
			throw new DuplicateResourceException("gruppo già registrato con nome: " + name);
		}
		DeviceGroupEntity group = groupRepository.save(new DeviceGroupEntity(name));
		auditService.record(author, "creazione", GROUP, group.getId(), null, "nome=" + name);
		return new DeviceGroup(group.getId(), group.getName());
	}

	@Transactional(readOnly = true)
	public List<DeviceGroup> getGroups() {
		return groupRepository.findAllByOrderByNameAsc().stream()
				.map(group -> new DeviceGroup(group.getId(), group.getName()))
				.toList();
	}

	public SensorSimulator assignSimulator(Long simulatorId, AssignSimulator request, String author) {
		SensorSimulatorEntity simulator = findSimulator(simulatorId);
		BuildingEntity building = request.buildingId() == null
				? null
				: buildingRepository.findById(request.buildingId())
						.orElseThrow(() -> new UnknownReferenceException(
								"edificio non trovato: " + request.buildingId()));
		DeviceGroupEntity group = request.groupId() == null
				? null
				: groupRepository.findById(request.groupId())
						.orElseThrow(() -> new UnknownReferenceException(
								"gruppo non trovato: " + request.groupId()));
		String before = describeAssignment(simulator);
		simulator.assign(building, group);
		auditService.record(author, "assegnazione", DEVICE, simulatorId, before,
				describeAssignment(simulator));
		return SimulatorMapper.toSimulator(simulator);
	}

	public SensorSimulator changeFunctioning(Long simulatorId, boolean functioning, String author) {
		SensorSimulatorEntity simulator = findSimulator(simulatorId);
		boolean before = simulator.isFunctioning();
		simulator.changeFunctioning(functioning);
		auditService.record(author, functioning ? "attivazione" : "disattivazione", DEVICE,
				simulatorId, "functioning=" + before, "functioning=" + functioning);
		return SimulatorMapper.toSimulator(simulator);
	}

	private SensorSimulatorEntity findSimulator(Long simulatorId) {
		return simulatorRepository.findById(simulatorId)
				.orElseThrow(() -> new ResourceNotFoundException("simulatore non trovato: " + simulatorId));
	}

	private Building toBuilding(BuildingEntity entity) {
		return new Building(entity.getId(), entity.getName(), entity.getAddress());
	}

	private static String describe(BuildingEntity building) {
		return "nome=" + building.getName() + ", indirizzo=" + building.getAddress();
	}

	private static String describeAssignment(SensorSimulatorEntity simulator) {
		return "edificio=" + (simulator.getBuilding() == null ? null : simulator.getBuilding().getId())
				+ ", gruppo=" + (simulator.getGroup() == null ? null : simulator.getGroup().getId());
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}
}
