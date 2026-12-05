package it.energymonitor.backend.config;

import it.energymonitor.backend.domain.RoleNames;
import it.energymonitor.backend.persistence.entity.RoleEntity;
import it.energymonitor.backend.persistence.entity.UserEntity;
import it.energymonitor.backend.persistence.entity.UserRoleEntity;
import it.energymonitor.backend.persistence.repository.RoleRepository;
import it.energymonitor.backend.persistence.repository.UserRepository;
import it.energymonitor.backend.persistence.repository.UserRoleRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * All'avvio crea, se configurato, il primo amministratore: senza di lui nessuno potrebbe creare
 * gli altri utenti, perché la creazione richiede il ruolo Administrator. I ruoli sono inseriti
 * da data.sql prima che questo componente venga eseguito.
 */
@Slf4j
@Component
public class InitialAdministratorInitializer implements ApplicationRunner {

	private static final String INITIAL_ADMIN_NAME = "Amministratore";
	private static final String INITIAL_ADMIN_SURNAME = "Iniziale";

	private final RoleRepository roleRepository;
	private final UserRepository userRepository;
	private final UserRoleRepository userRoleRepository;
	private final PasswordEncoder passwordEncoder;
	private final String adminEmail;
	private final String adminPassword;

	public InitialAdministratorInitializer(
			RoleRepository roleRepository,
			UserRepository userRepository,
			UserRoleRepository userRoleRepository,
			PasswordEncoder passwordEncoder,
			@Value("${energymonitor.admin.email}") String adminEmail,
			@Value("${energymonitor.admin.password}") String adminPassword) {
		this.roleRepository = roleRepository;
		this.userRepository = userRepository;
		this.userRoleRepository = userRoleRepository;
		this.passwordEncoder = passwordEncoder;
		this.adminEmail = adminEmail == null ? "" : adminEmail.trim();
		this.adminPassword = adminPassword == null ? "" : adminPassword;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		if (adminEmail.isEmpty() || adminPassword.isBlank()) {
			log.warn("ADMIN_EMAIL/ADMIN_PASSWORD non impostati: nessun amministratore iniziale creato");
			return;
		}
		if (userRepository.findByEmail(adminEmail).isPresent()) {
			return;
		}
		RoleEntity administrator = roleRepository.findByName(RoleNames.ADMINISTRATOR).orElseThrow();
		UserEntity user = userRepository.save(new UserEntity(
				INITIAL_ADMIN_NAME,
				INITIAL_ADMIN_SURNAME,
				adminEmail,
				passwordEncoder.encode(adminPassword)));
		userRoleRepository.save(new UserRoleEntity(user, administrator));
		log.info("amministratore iniziale creato utenteId={}", user.getId());
	}
}
