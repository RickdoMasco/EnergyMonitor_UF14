package it.energymonitor.backend.service;

import it.energymonitor.backend.api.BackendController.loginRequest;
import it.energymonitor.backend.api.BackendController.tokenResponse;
import it.energymonitor.backend.api.BackendRequests.CreateMeasurement;
import it.energymonitor.backend.api.BackendRequests.CreateSimulator;
import it.energymonitor.backend.api.BackendRequests.CreateUser;
import it.energymonitor.backend.domain.IngestionOutcome;
import it.energymonitor.backend.domain.MacAddress;
import it.energymonitor.backend.domain.Measurement;
import it.energymonitor.backend.domain.SensorSimulator;
import it.energymonitor.backend.domain.User;
import it.energymonitor.backend.domain.UserRole;
import it.energymonitor.backend.domain.Role;


import it.energymonitor.backend.persistence.entity.MeasurementEntity;
import it.energymonitor.backend.persistence.entity.QuantityEntity;
import it.energymonitor.backend.persistence.entity.RoleEntity;
import it.energymonitor.backend.persistence.entity.SensorSimulatorEntity;
import it.energymonitor.backend.persistence.entity.UserEntity;
import it.energymonitor.backend.persistence.entity.UserRoleEntity;

import it.energymonitor.backend.persistence.repository.MeasurementRepository;
import it.energymonitor.backend.persistence.repository.QuantityRepository;
import it.energymonitor.backend.persistence.repository.RoleRepository;
import it.energymonitor.backend.persistence.repository.SensorSimulatorRepository;
import it.energymonitor.backend.persistence.repository.UserRepository;
import it.energymonitor.backend.persistence.repository.UserRoleRepository;


import lombok.RequiredArgsConstructor;

import java.lang.System.Logger;
import java.security.Key;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.ListIterator;
import java.util.Objects;

// import org.hibernate.engine.jdbc.env.internal.LobCreationLogging_.logger;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
@RequiredArgsConstructor 
public class BackendService {

    private final SensorSimulatorRepository simulatorRepository;
	private final QuantityRepository quantityRepository;
	private final MeasurementRepository measurementRepository;
	private final UserRepository userRepo;
	private final RoleRepository roleRepo; 
	private final UserRoleRepository userRoleRepo; 

	private final JwtService JWT;
	private final PasswordEncoder passwordEncoder;
	private final AnomalyService anomalyService;


    
	public SensorSimulator createSimulator(CreateSimulator request) {
		requireRequest(request);
		String ipAddress = normalizeRequired(request.ipAddress(), "ipAddress");
		String macAddress = MacAddress.normalize(normalizeRequired(request.macAddress(), "macAddress"));
		if (simulatorRepository.existsByIpAddressIgnoreCase(ipAddress)) {
			throw new DuplicateResourceException("sensore già registrato con ipAddress: " + ipAddress);
		}
		if (simulatorRepository.existsByMacAddressIgnoreCase(macAddress)) {
			throw new DuplicateResourceException("sensore già registrato con macAddress: " + macAddress);
		}
		SensorSimulatorEntity simulator = simulatorRepository.save(
				new SensorSimulatorEntity(ipAddress, macAddress));
		return toSimulator(simulator);
	}

	@Transactional(readOnly = true)
	public List<SensorSimulator> getSimulators() {
		return simulatorRepository.findAllByOrderByIdAsc().stream()
				.map(this::toSimulator)
				.toList();
	}


	public List<Role> getRoles(){ //Mapper da Entity a DTO per i ruoli
		return roleRepo.findAll().stream().
			map(this::toRole) 
			.toList(); 
	}


	/**
	 * Creazione di un nuovo utente e associazione con i ruoli che gli sono stati assegnati dal client.
	 * @param request -- l'oggetto che arriva dal client e che segue la struttura di BackendRequests.CreateUser
	 * @return una lista di DTO di UserRole, ovvero tutte le righe (dove compare quell'utente) nella tabella UserRole, ovvero 
	 * tutte le associazioni utente-ruolo
	 */
	@Transactional 
	public List <UserRole> createUser (CreateUser request){ 
		/**
		 * Salvataggio dell'utente:
		 */
		String nome = request.nome();
		String cognome = request.cognome();
		String email = request.email();
		String password = request.password();

		UserEntity user = userRepo.save(new UserEntity(nome, cognome, email, passwordEncoder.encode(password)));

		
		
		/**
		 * Associazione del utente ai suoi ruoli:
		 */
		
		/**
		 * List contenente gli Id dei ruoli inviati dal client
		 */
		List<Long> requestRoleIds = request.roleIds();
		
	    /**
		 * List che contiene tutte le RoleEntity che corrispondono (per id) ai ruoli associati a quell'utente dal client
		 */
		List <RoleEntity> userRoles = new ArrayList<RoleEntity>();

		/**
		 * List che contiene tutti i collegamente tra il collegamenti user e role, ovvero tutti record di UserRole associati a quell'utente
		 */
		List <UserRole> userWithRoles = new ArrayList<UserRole>();


		//ricavare tutte le RoleEntity che hanno l'id corrispondente al ruolo inviato dal client e salvare il collegamento tra user e role(j) nel DB,
		//dove j rappresenta il singolo ruolo tra la lista di ruoli dati dall'utente
		for(int i=0; i<requestRoleIds.size(); i++){

			//costante utilizzata per implementare il messaggio d'errore
			final Long currentRoleId = requestRoleIds.get(i);

			//ricerca della RoleEntity nel DB in base al suo id
			RoleEntity role = roleRepo.findById(requestRoleIds.get(i))
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Uno dei ruoli specificati non è stato trovato: " + currentRoleId + " . Gli id ammessi per i ruoli sono: 1 ; 2; 3"));
			userRoles.add(role);

			//Salvataggio nel DB di un nuovo collegamento tra l'utente ed uno dei suoi ruoli
			UserRoleEntity userRole = userRoleRepo.save(new UserRoleEntity(user, userRoles.get(i)));

			//Salvataggio di quel collegamento dentro la List da restituire all'utente
			userWithRoles.add(toUserRole(userRole));
		}

		return userWithRoles;
	}
	

	/**
	 * Gestione del login dell'utente: controllo credenziali e restituzione di un token 
	 * che gli permetterà di visitare le pagine ed effettuare le azioni che i suoi ruoli gli permettono
	 * @param request un oggetto che segue la strutta del DTO di richiesta esclusivo per il login (definito dentro BackendController.java)
	 * @return un oggetto di tipo tokenResponse che rappresenta il token restituito al client
	 */
	public tokenResponse login (loginRequest request){
		/**
		 * Controllo sull'esistenza di quell'utente
		 */
		UserEntity userExist = userRepo.findByEmail(request.email())
			.orElseThrow(() -> new ResponseStatusException(
				HttpStatus.UNAUTHORIZED, "Email o password errati"));
	
		/**
		 * Controllo sulla validità della password inserita 
		 */
		String password =  request.password();
		if (!passwordEncoder.matches(password, userExist.getPasswordHash())) {
			throw new ResponseStatusException(
					HttpStatus.UNAUTHORIZED, "Email o password errati"
        	);
   		}
		
		/**
		 * Ricerca dei ruoli dell'utente a cui deve venire generato il token:
		*/
		List <UserRoleEntity> userExistRoles = userRoleRepo.findByUser(userExist);

		/**
		 * List dei ruoli associati all'utente: questa List costituirà poi una parte dei claims del token
		 */
		List <String> userRoles = new ArrayList<String>();

		for (int i=0; i<userExistRoles.size(); i++){
			userRoles.add(userExistRoles.get(i).getRole().getName());
		}
		
		//Generazione del token per quell'utente:
		String token = JWT.CreateJWT(request.email(), userRoles);
		
		//Restituzione del token al client:
		return new tokenResponse(token, "Bearer", userExist.getEmail(), userRoles);
	}
		

	public Measurement createMeasurement(CreateMeasurement request) {
		requireRequest(request);
		if (request.simulatorId() == null) {
			throw new IllegalArgumentException("simulatorId è obbligatorio");
		}

		Long simulatorId = request.simulatorId();
		SensorSimulatorEntity simulator = simulatorRepository.findById(simulatorId)
				.orElseThrow(() -> new UnknownDeviceException(simulatorId));
		if (!simulator.isFunctioning()) {
			throw new InvalidMeasurementException(simulatorId, "dispositivo disattivato");
		}

		String quantityName = requiredText(request.quantity(), "quantity", simulatorId);
		String unit = requiredText(request.unit(), "unit", simulatorId);

		if (request.value() == null || !Double.isFinite(request.value())) {
			throw new InvalidMeasurementException(simulatorId, "value deve essere un numero finito");
		}

		QuantityEntity quantity = quantityRepository.findByNameIgnoreCase(quantityName)
				.orElseGet(() -> quantityRepository.save(new QuantityEntity(quantityName)));

		Instant receivedAt = Instant.now();
		MeasurementEntity measurement = measurementRepository.save(new MeasurementEntity(
				simulator,
				quantity,
				request.value(),
				unit,
				request.measuredAt() == null ? receivedAt : request.measuredAt()));
		simulator.recordContact(IngestionOutcome.ACCEPTED, null, receivedAt);
		anomalyService.evaluate(measurement);
		return toMeasurement(measurement);
	}

	/**
	 * Registra il rifiuto sulla sorgente, se censita. Gira in una transazione propria perché
	 * la transazione dell'acquisizione rifiutata è già stata annullata.
	 */
	public void recordRejectedMeasurement(Long simulatorId, String reason) {
		if (simulatorId == null) {
			return;
		}
		simulatorRepository.findById(simulatorId)
				.ifPresent(simulator -> simulator.recordContact(
						IngestionOutcome.REJECTED, reason, Instant.now()));
	}

	private String requiredText(String value, String name, Long simulatorId) {
		if (value == null || value.isBlank()) {
			throw new InvalidMeasurementException(simulatorId, name + " è obbligatorio");
		}
		return value.trim();
	}

	private String normalizeRequired(String value, String name) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(name + " è obbligatorio");
		}
		return value.trim();
	}

	private String normalizeOptional(String value) {
		if (value == null) {
			return null;
		}
		String normalized = value.trim();
		return normalized.isEmpty() ? null : normalized;
	}

	private void requireRequest(Object request) {
		if (request == null) {
			throw new IllegalArgumentException("corpo della richiesta obbligatorio");
		}
	}

	private SensorSimulator toSimulator(SensorSimulatorEntity entity) {
		return SimulatorMapper.toSimulator(entity);
	}

	private Measurement toMeasurement(MeasurementEntity entity) {
		return new Measurement(
				entity.getId(),
				entity.getSimulator().getId(),
				entity.getQuantity().getName(),
				entity.getValue(),
				entity.getUnit(),
				entity.getMeasuredAt());
	}

	private User toUser(UserEntity Userentity){  //crea il DTO di User partendo da una User Entity data come parametro
		return new User(
			Userentity.getId(), 
			Userentity.getNome(),
			Userentity.getCognome(),
			Userentity.getEmail()
			);
	}

	private Role toRole(RoleEntity Roleentity){  //crea il DTO di Role partendo da una Role Entity data come parametro
		return new Role(
			Roleentity.getId(),
			Roleentity.getName() 
		);
	} 

	private UserRole toUserRole(UserRoleEntity userRoleEntity){  //crea il DTO di userRole partendo da una userRole Entity data come parametro
		return new UserRole(
			toUser(userRoleEntity.getUser()),
			toRole(userRoleEntity.getRole())
		);
	} 
}
