package it.energymonitor.backend.api;

import it.energymonitor.backend.domain.ThresholdScope;
import it.energymonitor.backend.domain.ValidationLimits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ThresholdRequests {

	private ThresholdRequests() {
	}

	/**
	 * Creazione o modifica di una soglia. {@code scopeId} è l'id dell'edificio o del dispositivo
	 * (assente per {@code ALL}); {@code active} nullo vale {@code true}. Le regole che legano più
	 * campi (limiti, ambito) sono controllate da {@code ThresholdService}.
	 */
	public record SaveThreshold(
			@NotBlank(message = "quantity è obbligatorio")
			@Size(max = ValidationLimits.QUANTITY_MAX_LENGTH,
					message = "quantity supera la lunghezza massima di {max} caratteri")
			String quantity,

			@NotNull(message = "scopeType è obbligatorio")
			ThresholdScope scopeType,

			Long scopeId,
			Double minValue,
			Double maxValue,
			Boolean active) {
	}
}
