package it.energymonitor.backend.service;

import it.energymonitor.backend.domain.SensorSimulator;
import it.energymonitor.backend.persistence.entity.SensorSimulatorEntity;

/** Conversione entità → risposta API del dispositivo, condivisa dai servizi. */
final class SimulatorMapper {

	private SimulatorMapper() {
	}

	static SensorSimulator toSimulator(SensorSimulatorEntity entity) {
		return new SensorSimulator(
				entity.getId(),
				entity.getIpAddress(),
				entity.getMacAddress(),
				entity.isFunctioning(),
				entity.getLastContactAt(),
				entity.getLastOutcome(),
				entity.getLastOutcomeReason(),
				entity.getBuilding() == null ? null : entity.getBuilding().getId(),
				entity.getGroup() == null ? null : entity.getGroup().getId());
	}
}
