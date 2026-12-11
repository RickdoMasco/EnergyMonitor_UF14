package it.energymonitor.backend.api;

import it.energymonitor.backend.domain.ValidationLimits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class BuildingRequests {

	private BuildingRequests() {
	}

	public record CreateBuilding(
			@NotBlank(message = "name è obbligatorio")
			@Size(max = ValidationLimits.NAME_MAX_LENGTH,
					message = "name supera la lunghezza massima di {max} caratteri")
			String name,

			@Size(max = ValidationLimits.ADDRESS_MAX_LENGTH,
					message = "address supera la lunghezza massima di {max} caratteri")
			String address) {
	}

	public record CreateGroup(
			@NotBlank(message = "name è obbligatorio")
			@Size(max = ValidationLimits.NAME_MAX_LENGTH,
					message = "name supera la lunghezza massima di {max} caratteri")
			String name) {
	}

	/** buildingId e groupId nulli tolgono l'assegnazione. */
	public record AssignSimulator(Long buildingId, Long groupId) {
	}

	public record ChangeFunctioning(
			@NotNull(message = "functioning è obbligatorio")
			Boolean functioning) {
	}
}
