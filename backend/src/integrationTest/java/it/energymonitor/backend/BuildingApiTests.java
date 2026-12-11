package it.energymonitor.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import it.energymonitor.backend.domain.RoleNames;
import it.energymonitor.backend.persistence.repository.AnomalyRepository;
import it.energymonitor.backend.persistence.repository.AuditLogRepository;
import it.energymonitor.backend.persistence.repository.BuildingRepository;
import it.energymonitor.backend.persistence.repository.DeviceGroupRepository;
import it.energymonitor.backend.persistence.repository.MeasurementRepository;
import it.energymonitor.backend.persistence.repository.SensorSimulatorRepository;
import it.energymonitor.backend.service.AuditService;
import it.energymonitor.backend.service.JwtService;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestcontainerConfiguration.class)
class BuildingApiTests {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private AnomalyRepository anomalyRepository;

	@Autowired
	private MeasurementRepository measurementRepository;

	@Autowired
	private SensorSimulatorRepository simulatorRepository;

	@Autowired
	private BuildingRepository buildingRepository;

	@Autowired
	private DeviceGroupRepository groupRepository;

	@Autowired
	private AuditLogRepository auditRepository;

	@Autowired
	private JwtService jwtService;

	private String bearer(String role) {
		return "Bearer " + jwtService.CreateJWT("test@test.local", List.of(role));
	}

	@BeforeEach
	@AfterEach
	void clearDatabase() {
		anomalyRepository.deleteAll();
		measurementRepository.deleteAll();
		simulatorRepository.deleteAll();
		buildingRepository.deleteAll();
		groupRepository.deleteAll();
		auditRepository.deleteAll();
	}

	@Test
	void createsAndListsBuildingsAndGroups() throws Exception {
		mvc.perform(post("/api/buildings").contentType(MediaType.APPLICATION_JSON)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.content("{\"name\":\"Sede nord\",\"address\":\"Via Roma 1\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.name").value("Sede nord"))
				.andExpect(jsonPath("$.address").value("Via Roma 1"));
		mvc.perform(post("/api/groups").contentType(MediaType.APPLICATION_JSON)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.content("{\"name\":\"Climatizzazione\"}"))
				.andExpect(status().isCreated());

		mvc.perform(get("/api/buildings").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));
		mvc.perform(get("/api/groups").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].name").value("Climatizzazione"));
	}

	@Test
	void rejectsDuplicateAndInvalidBuildings() throws Exception {
		createBuilding("Sede nord");
		mvc.perform(post("/api/buildings").contentType(MediaType.APPLICATION_JSON)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.content("{\"name\":\"sede NORD\"}"))
				.andExpect(status().isConflict());
		mvc.perform(post("/api/buildings").contentType(MediaType.APPLICATION_JSON)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.content("{\"name\":\" \"}"))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.campi.name").exists());
	}

	@Test
	void assignsSimulatorAndTracksTheChangeWithAuthor() throws Exception {
		long buildingId = createBuilding("Sede nord");
		long simulatorId = createSimulator();

		mvc.perform(put("/api/simulators/" + simulatorId + "/assignment")
						.header(AuditService.AUTHOR_HEADER, "mario.rossi")
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"buildingId\":" + buildingId + "}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.buildingId").value(buildingId))
				.andExpect(jsonPath("$.groupId").doesNotExist());

		mvc.perform(get("/api/simulators").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(jsonPath("$[0].buildingId").value(buildingId));
		mvc.perform(get("/api/audit").param("entityType", "dispositivo")
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].author").value("mario.rossi"))
				.andExpect(jsonPath("$[0].action").value("assegnazione"))
				.andExpect(jsonPath("$[0].previousValue").value("edificio=null, gruppo=null"))
				.andExpect(jsonPath("$[0].newValue").value("edificio=" + buildingId + ", gruppo=null"));
	}

	@Test
	void rejectsAssignmentToUnknownBuildingOrSimulator() throws Exception {
		long simulatorId = createSimulator();
		mvc.perform(put("/api/simulators/" + simulatorId + "/assignment")
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"buildingId\":999999}"))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.errore").value("edificio non trovato: 999999"));
		mvc.perform(put("/api/simulators/999999/assignment")
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
				.andExpect(status().isNotFound());
	}

	@Test
	void deactivatedSimulatorRejectsMeasurementsButKeepsHistory() throws Exception {
		long simulatorId = createSimulator();
		sendMeasurement(simulatorId).andExpect(status().isCreated());

		mvc.perform(put("/api/simulators/" + simulatorId + "/functioning")
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"functioning\":false}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.functioning").value(false));

		sendMeasurement(simulatorId)
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errore").value("dispositivo disattivato"));
		assertEquals(1, measurementRepository.count());
		mvc.perform(get("/api/audit").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(jsonPath("$[0].action").value("disattivazione"))
				.andExpect(jsonPath("$[0].author").value(AuditService.UNKNOWN_AUTHOR));
	}

	private long createBuilding(String name) throws Exception {
		String body = mvc.perform(post("/api/buildings").contentType(MediaType.APPLICATION_JSON)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.content("{\"name\":\"" + name + "\"}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(body, "$.id")).longValue();
	}

	private long createSimulator() throws Exception {
		String body = mvc.perform(post("/api/simulators").contentType(MediaType.APPLICATION_JSON)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.content("{\"ipAddress\":\"10.1.0.1\",\"macAddress\":\"AA:BB:CC:00:00:01\"}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(body, "$.id")).longValue();
	}

	private org.springframework.test.web.servlet.ResultActions sendMeasurement(long simulatorId)
			throws Exception {
		return mvc.perform(post("/api/measurements").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
				.content("{\"simulatorId\":" + simulatorId
						+ ",\"quantity\":\"power\",\"value\":3.2,\"unit\":\"kW\"}"));
	}
}
