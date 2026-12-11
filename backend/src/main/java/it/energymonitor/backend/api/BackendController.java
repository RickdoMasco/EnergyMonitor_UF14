package it.energymonitor.backend.api;

import it.energymonitor.backend.api.BackendRequests.CreateMeasurement;
import it.energymonitor.backend.api.BackendRequests.CreateSimulator;
import it.energymonitor.backend.api.BackendRequests.CreateUser;
import it.energymonitor.backend.domain.Measurement;
import it.energymonitor.backend.domain.Role;
import it.energymonitor.backend.domain.RoleNames;
import it.energymonitor.backend.domain.SensorSimulator;
import it.energymonitor.backend.domain.User;
import it.energymonitor.backend.domain.UserRole;
import it.energymonitor.backend.persistence.entity.UserRoleEntity;
import it.energymonitor.backend.security.RequireRole;
import it.energymonitor.backend.service.BackendService;
import java.util.List;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class BackendController {

	/**
	 * loginRequest, DTO di ingresso esclusivo solo per il login
	 * @param username
	 * @param password
	*/
	public record loginRequest(
		@Pattern(regexp = BackendRequests.EMAIL_PATTERN, message = "Formato email non valido")
		String email, 

		@Size(min = BackendRequests.MIN_SIZE_PASSWORD, max = BackendRequests.MAX_SIZE_PASSWORD, message = "La password deve essere tra 8 e 64 caratteri")
		String password
	) {};


	/**
	 * tokenResponse, il token restituito al Client dopo che le credenziali sono state validate
	 * @param accessToken
	 * @param tokenType
	*/
	public record tokenResponse(String accessToken, String tokenType, String email, List<String> roles) {};


	private final BackendService service;
	private final RequestOutcomeLogger outcomeLogger;

	@PostMapping("/simulators")
	@ResponseStatus(HttpStatus.CREATED)
	@RequireRole(RoleNames.ADMINISTRATOR)
	public SensorSimulator createSimulator(@Valid @RequestBody CreateSimulator request) {
		return service.createSimulator(request);
	}

	@GetMapping("/simulators")
	public List<SensorSimulator> getSimulators() {
		return service.getSimulators();
	}

	@PostMapping("/measurements")
	@ResponseStatus(HttpStatus.CREATED)
	public Measurement createMeasurement(
			@Valid @RequestBody CreateMeasurement request,
			HttpServletRequest httpRequest) {
		Measurement measurement = service.createMeasurement(request);
		outcomeLogger.accepted(httpRequest, HttpStatus.CREATED, measurement.simulatorId());
		return measurement;
	}
	
	@PostMapping("/user")
	@ResponseStatus(HttpStatus.CREATED)
	@RequireRole(RoleNames.ADMINISTRATOR)
	public List<UserRole> createUser (@Valid @RequestBody CreateUser request){		
		//L'oggetto request viene passato al service, il quale dopo aver fatto le sue operazioni interne, 
		//restituisce il DTO, il quale viene restituito all'utente:
		return service.createUser(request);
	} 
	
	@PostMapping("/login")
	public tokenResponse login(@Valid @RequestBody loginRequest request){
		return service.login(request);
	}
	
	@GetMapping("/roles")
	@RequireRole(RoleNames.ADMINISTRATOR)
	public List<Role> getRoles() {
		return service.getRoles(); //restituisce il vettore con i DTO da inviare al frontend
	} 
}