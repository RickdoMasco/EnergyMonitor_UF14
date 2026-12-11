package it.energymonitor.backend.api;

import it.energymonitor.backend.api.BuildingRequests.AssignSimulator;
import it.energymonitor.backend.api.BuildingRequests.ChangeFunctioning;
import it.energymonitor.backend.api.BuildingRequests.CreateBuilding;
import it.energymonitor.backend.api.BuildingRequests.CreateGroup;
import it.energymonitor.backend.domain.Building;
import it.energymonitor.backend.domain.DeviceGroup;
import it.energymonitor.backend.domain.SensorSimulator;
import it.energymonitor.backend.service.AuditService;
import it.energymonitor.backend.service.BuildingService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Anagrafica edifici e gruppi. Ruolo previsto con l'RBAC: Amministratore per le modifiche. */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class BuildingController {

	private final BuildingService service;

	@PostMapping("/buildings")
	@ResponseStatus(HttpStatus.CREATED)
	public Building createBuilding(
			@Valid @RequestBody CreateBuilding request,
			@RequestHeader(value = AuditService.AUTHOR_HEADER, required = false) String author) {
		return service.createBuilding(request, author);
	}

	@GetMapping("/buildings")
	public List<Building> getBuildings() {
		return service.getBuildings();
	}

	@PostMapping("/groups")
	@ResponseStatus(HttpStatus.CREATED)
	public DeviceGroup createGroup(
			@Valid @RequestBody CreateGroup request,
			@RequestHeader(value = AuditService.AUTHOR_HEADER, required = false) String author) {
		return service.createGroup(request, author);
	}

	@GetMapping("/groups")
	public List<DeviceGroup> getGroups() {
		return service.getGroups();
	}

	@PutMapping("/simulators/{simulatorId}/assignment")
	public SensorSimulator assignSimulator(
			@PathVariable Long simulatorId,
			@RequestBody AssignSimulator request,
			@RequestHeader(value = AuditService.AUTHOR_HEADER, required = false) String author) {
		return service.assignSimulator(simulatorId, request, author);
	}

	@PutMapping("/simulators/{simulatorId}/functioning")
	public SensorSimulator changeFunctioning(
			@PathVariable Long simulatorId,
			@Valid @RequestBody ChangeFunctioning request,
			@RequestHeader(value = AuditService.AUTHOR_HEADER, required = false) String author) {
		return service.changeFunctioning(simulatorId, request.functioning(), author);
	}
}
