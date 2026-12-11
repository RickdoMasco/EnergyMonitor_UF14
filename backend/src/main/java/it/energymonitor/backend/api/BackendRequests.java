package it.energymonitor.backend.api;

import it.energymonitor.backend.domain.ValidationLimits;
import java.time.Instant;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;



public final class BackendRequests {

	public static final String IP_ADDRESS_PATTERN =
			"^(25[0-5]|2[0-4]\\d|1\\d{2}|[1-9]?\\d)(\\.(25[0-5]|2[0-4]\\d|1\\d{2}|[1-9]?\\d)){3}$";
	public static final String MAC_ADDRESS_PATTERN =
			"^([0-9A-Fa-f]{2}([:-])){5}[0-9A-Fa-f]{2}$";
			
	/**
	 * Controllo sul formato dell'Email e sulla dimensione della password 
	 * (usati durante la creazione di un nuovo utente (POST /api/user) e durante il login(/api/login))
	 */
	public static final String EMAIL_PATTERN = "^[A-Za-z0-9]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,6}$";
	public static final int MIN_SIZE_PASSWORD = 8;
	public static final int MAX_SIZE_PASSWORD = 64;
	public static final int MIN_ROLES_QUANTITY = 1;
	public static final int MAX_ROLES_QUANTITY = 3;



	private BackendRequests() {
	}

	public record CreateSimulator(
		@NotBlank(message = "ipAddress è obbligatorio")
		@Pattern(
				regexp = IP_ADDRESS_PATTERN,
				message = "ipAddress non valido: usare il formato IPv4 (es. 192.168.1.10)")
		String ipAddress,

		@NotBlank(message = "macAddress è obbligatorio")
		@Pattern(
				regexp = MAC_ADDRESS_PATTERN,
				message = "macAddress non valido: usare il formato MAC (es. AA:BB:CC:DD:EE:FF)")
		String macAddress
	) {
		public CreateSimulator {
			if (ipAddress != null) {
				ipAddress = ipAddress.trim();
			}
			if (macAddress != null) {
				macAddress = macAddress.trim();
			}
		}
	}

	public record CreateMeasurement(
			@NotNull(message = "simulatorId è obbligatorio")
			Long simulatorId,

			@NotBlank(message = "quantity è obbligatorio")
			@Size(max = ValidationLimits.QUANTITY_MAX_LENGTH,
					message = "quantity supera la lunghezza massima di {max} caratteri")
			String quantity,

			@NotNull(message = "value è obbligatorio")
			Double value,

			@NotBlank(message = "unit è obbligatorio")
			@Size(max = ValidationLimits.UNIT_MAX_LENGTH,
					message = "unit supera la lunghezza massima di {max} caratteri")
			String unit,

			Instant measuredAt) {
	}

	public record CreateUser(
		@NotNull String nome,
		@NotNull String cognome,
		
		@NotBlank (message = "l'email dell'utente è obbligatoria")
		@Pattern (regexp = EMAIL_PATTERN, message = "Formato email non valido")
		@NotNull String email,

		@NotBlank (message = "la password dell'utente è obbligatoria")
		@Size(min = MIN_SIZE_PASSWORD, max = MAX_SIZE_PASSWORD, message = "La password deve essere di lunghezza compresa tra 8 e 64 caratteri")
		@NotNull String password,

		//Un'utente deve necessariamente avere almeno un ruolo e massimo 3 ruoli. Questo campo contiente tutti i possibili ruoli che un utente può assumere
		@Size(min = MIN_ROLES_QUANTITY, max = MAX_ROLES_QUANTITY, message = "Un'utente dev'essere creato con almeno 1 e massimo 3 ruoli.")
		List<Long> roleIds 	
	){}
}
