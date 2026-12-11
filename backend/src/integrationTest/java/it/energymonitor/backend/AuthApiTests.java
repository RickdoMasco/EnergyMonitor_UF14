package it.energymonitor.backend;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import it.energymonitor.backend.domain.RoleNames;
import it.energymonitor.backend.persistence.entity.UserEntity;
import it.energymonitor.backend.persistence.repository.RoleRepository;
import it.energymonitor.backend.persistence.repository.SensorSimulatorRepository;
import it.energymonitor.backend.persistence.repository.UserRepository;
import it.energymonitor.backend.persistence.repository.UserRoleRepository;
import it.energymonitor.backend.service.JwtService;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Login, ruoli e protezione degli endpoint, su PostgreSQL reale. */
@SpringBootTest
@Import(PostgresTestcontainerConfiguration.class)
@AutoConfigureMockMvc
class AuthApiTests {

	private static final String ADMIN_EMAIL = "admin@test.local";
	private static final String ADMIN_PASSWORD = "password-admin-di-test";
	private static final String NEW_USER_EMAIL = "operatore@test.local";
	private static final String NEW_USER_PASSWORD = "password-operatore";
	private static final List<String> ALL_ROLES =
			List.of(RoleNames.ADMINISTRATOR, RoleNames.MANAGER, RoleNames.OPERATOR);

	@DynamicPropertySource
	static void configureInitialAdministrator(DynamicPropertyRegistry registry) {
		registry.add("energymonitor.admin.email", () -> ADMIN_EMAIL);
		registry.add("energymonitor.admin.password", () -> ADMIN_PASSWORD);
	}

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JwtService jwtService;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private UserRoleRepository userRoleRepository;

	@Autowired
	private RoleRepository roleRepository;

	@Autowired
	private SensorSimulatorRepository simulatorRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@AfterEach
	void removeCreatedData() {
		simulatorRepository.deleteAll();
		for (UserEntity user : userRepository.findAll()) {
			if (!ADMIN_EMAIL.equals(user.getEmail())) {
				userRoleRepository.findByUser(user).forEach(userRoleRepository::delete);
				userRepository.delete(user);
			}
		}
	}

	@Test
	void startupCreatesRolesAndInitialAdministratorWithHashedPassword() {
		for (String roleName : ALL_ROLES) {
			assertTrue(roleRepository.findByName(roleName).isPresent());
		}
		UserEntity admin = userRepository.findByEmail(ADMIN_EMAIL).orElseThrow();
		assertNotEquals(ADMIN_PASSWORD, admin.getPasswordHash());
		assertTrue(passwordEncoder.matches(ADMIN_PASSWORD, admin.getPasswordHash()));
	}

	@Test
	void loginReturnsTokenAndRole() throws Exception {
		mvc.perform(login(ADMIN_EMAIL, ADMIN_PASSWORD))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accessToken").isNotEmpty())
				.andExpect(jsonPath("$.tokenType").value("Bearer"))
				.andExpect(jsonPath("$.email").value(ADMIN_EMAIL))
				.andExpect(jsonPath("$.roles").value(RoleNames.ADMINISTRATOR));
	}

	@Test
	void loginRejectsWrongPasswordAndUnknownEmailWithTheSameMessage() throws Exception {
		mvc.perform(login(ADMIN_EMAIL, "password-sbagliata"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.errore").value("Email o password errati"));
		mvc.perform(login("sconosciuto@test.local", ADMIN_PASSWORD))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.errore").value("Email o password errati"));
	}

	@Test
	void loginWithoutCredentialsIsRejectedWithoutServerError() throws Exception {
		mvc.perform(post("/api/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isUnauthorized());
		mvc.perform(post("/api/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email":"%s"}
						""".formatted(ADMIN_EMAIL)))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void protectedEndpointsRequireValidToken() throws Exception {
		mvc.perform(get("/api/simulators"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.errore").value("autenticazione richiesta"));
		mvc.perform(get("/api/simulators").header(HttpHeaders.AUTHORIZATION, "Bearer non-un-token"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.errore").value("token non valido o scaduto"));
		mvc.perform(get("/api/roles"))
				.andExpect(status().isUnauthorized());
		mvc.perform(post("/api/user").contentType(MediaType.APPLICATION_JSON).content(newUserBody()))
				.andExpect(status().isUnauthorized());
		mvc.perform(get("/api/measurements"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.errore").value("autenticazione richiesta"));
		mvc.perform(get("/api/measurements/latest"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void everyRoleCanListDevices() throws Exception {
		for (String role : ALL_ROLES) {
			mvc.perform(get("/api/simulators").header(HttpHeaders.AUTHORIZATION, bearer(role)))
					.andExpect(status().isOk());
		}
	}

	@Test
	void onlyAdministratorCanRegisterDevice() throws Exception {
		String body = """
				{"ipAddress":"192.168.1.10","macAddress":"AA:BB:CC:DD:EE:FF"}
				""";
		for (String role : List.of(RoleNames.OPERATOR, RoleNames.MANAGER)) {
			mvc.perform(post("/api/simulators")
					.header(HttpHeaders.AUTHORIZATION, bearer(role))
					.contentType(MediaType.APPLICATION_JSON)
					.content(body))
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.errore").value("ruolo non autorizzato per questa operazione"));
		}
		assertTrue(simulatorRepository.findAll().isEmpty());

		mvc.perform(post("/api/simulators")
				.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
				.contentType(MediaType.APPLICATION_JSON)
				.content(body))
				.andExpect(status().isCreated());
	}

	@Test
	void onlyAdministratorCanManageUsers() throws Exception {
		for (String role : List.of(RoleNames.OPERATOR, RoleNames.MANAGER)) {
			mvc.perform(createUser(newUserBody(), bearer(role)))
					.andExpect(status().isForbidden());
			mvc.perform(get("/api/roles").header(HttpHeaders.AUTHORIZATION, bearer(role)))
					.andExpect(status().isForbidden());
		}
		assertTrue(userRepository.findByEmail(NEW_USER_EMAIL).isEmpty());

		mvc.perform(get("/api/roles").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(ALL_ROLES.size()));
	}

	@Test
	void administratorCreatesUserWhoCanThenLogIn() throws Exception {
		mvc.perform(createUser(newUserBody(), adminTokenFromLogin()))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$[0].user.email").value(NEW_USER_EMAIL))
				.andExpect(jsonPath("$[0].role.name").value(RoleNames.OPERATOR))
				.andExpect(jsonPath("$[0].user.password").doesNotExist())
				.andExpect(jsonPath("$[0].user.passwordHash").doesNotExist());

		UserEntity saved = userRepository.findByEmail(NEW_USER_EMAIL).orElseThrow();
		assertNotEquals(NEW_USER_PASSWORD, saved.getPasswordHash());
		assertTrue(passwordEncoder.matches(NEW_USER_PASSWORD, saved.getPasswordHash()));

		mvc.perform(login(NEW_USER_EMAIL, NEW_USER_PASSWORD))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.roles[0]").value(RoleNames.OPERATOR));
	}

	@Test
	void rejectsDuplicateEmail() throws Exception {
		String adminToken = bearer(RoleNames.ADMINISTRATOR);
		mvc.perform(createUser(newUserBody(), adminToken))
				.andExpect(status().isCreated());

		mvc.perform(createUser(newUserBody(), adminToken))
				.andExpect(status().isConflict());
	}

	@Test
	void ingestionStaysOutsideUserAuthentication() throws Exception {
		String body = """
				{"simulatorId":999999,"quantity":"temperatura","value":21.5,"unit":"C"}
				""";

		// Senza token la richiesta arriva alla validazione: il rifiuto riguarda il dispositivo, non l'utente
		mvc.perform(post("/api/measurements").contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isUnprocessableContent());
	}

	private MockHttpServletRequestBuilder login(String email, String password) {
		return post("/api/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email":"%s","password":"%s"}
						""".formatted(email, password));
	}

	private MockHttpServletRequestBuilder createUser(String body, String authorization) {
		return post("/api/user")
				.header(HttpHeaders.AUTHORIZATION, authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body);
	}

	private String adminTokenFromLogin() throws Exception {
		String response = mvc.perform(login(ADMIN_EMAIL, ADMIN_PASSWORD))
				.andReturn().getResponse().getContentAsString();
		return "Bearer " + JsonPath.<String>read(response, "$.accessToken");
	}

	private String bearer(String role) {
		return "Bearer " + jwtService.CreateJWT(role.toLowerCase() + "@test.local", List.of(role));
	}

	private String newUserBody() {
		Long operatorRoleId = roleRepository.findByName(RoleNames.OPERATOR).orElseThrow().getId();
		return """
				{"nome":"Mario","cognome":"Rossi","email":"%s","password":"%s","roleIds":[%d]}
				""".formatted(NEW_USER_EMAIL, NEW_USER_PASSWORD, operatorRoleId);
	}
}
