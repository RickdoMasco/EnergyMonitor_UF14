package it.energymonitor.backend;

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
import it.energymonitor.backend.persistence.repository.ThresholdRepository;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestcontainerConfiguration.class)
class ThresholdApiTests {

	private static final String THRESHOLDS = "/api/thresholds";
	private static final String AUTHOR = "laura.bianchi";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private AnomalyRepository anomalyRepository;

	@Autowired
	private ThresholdRepository thresholdRepository;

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
		thresholdRepository.deleteAll();
		measurementRepository.deleteAll();
		simulatorRepository.deleteAll();
		buildingRepository.deleteAll();
		groupRepository.deleteAll();
		auditRepository.deleteAll();
	}

	@Test
	void createsReadsAndUpdatesThresholds() throws Exception {
		long buildingId = createBuilding();

		String body = save(post(THRESHOLDS), "{\"quantity\":\" Power \",\"scopeType\":\"BUILDING\","
				+ "\"scopeId\":" + buildingId + ",\"maxValue\":5.0}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.quantity").value("power"))
				.andExpect(jsonPath("$.scopeType").value("BUILDING"))
				.andExpect(jsonPath("$.scopeId").value(buildingId))
				.andExpect(jsonPath("$.minValue").doesNotExist())
				.andExpect(jsonPath("$.maxValue").value(5.0))
				.andExpect(jsonPath("$.active").value(true))
				.andExpect(jsonPath("$.createdAt").exists())
				.andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(body, "$.id")).longValue();

		mvc.perform(get(THRESHOLDS + "/" + id).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.quantity").value("power"));

		save(put(THRESHOLDS + "/" + id),
				"{\"quantity\":\"power\",\"scopeType\":\"ALL\",\"minValue\":1,\"maxValue\":8,\"active\":false}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.scopeType").value("ALL"))
				.andExpect(jsonPath("$.scopeId").doesNotExist())
				.andExpect(jsonPath("$.active").value(false));

		mvc.perform(get(THRESHOLDS).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));
		mvc.perform(get(THRESHOLDS)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.param("active", "true"))
				.andExpect(jsonPath("$.length()").value(0));
		mvc.perform(get(THRESHOLDS)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.param("active", "false"))
				.andExpect(jsonPath("$[0].id").value(id));
	}

	@Test
	void auditShowsCreationAndChangeWithAuthorFromHeader() throws Exception {
		String body = save(post(THRESHOLDS),
				"{\"quantity\":\"temperature\",\"scopeType\":\"ALL\",\"minValue\":15,\"maxValue\":28}")
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(body, "$.id")).longValue();
		save(put(THRESHOLDS + "/" + id),
				"{\"quantity\":\"temperature\",\"scopeType\":\"ALL\",\"minValue\":15,\"maxValue\":30}")
				.andExpect(status().isOk());

		mvc.perform(get("/api/audit").param("entityType", "soglia").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].author").value(AUTHOR))
				.andExpect(jsonPath("$[0].action").value("modifica"))
				.andExpect(jsonPath("$[0].entityId").value(id))
				.andExpect(jsonPath("$[0].previousValue")
						.value("grandezza=temperature, ambito=ALL, min=15.0, max=28.0, attiva=true"))
				.andExpect(jsonPath("$[0].newValue")
						.value("grandezza=temperature, ambito=ALL, min=15.0, max=30.0, attiva=true"))
				.andExpect(jsonPath("$[1].action").value("creazione"))
				.andExpect(jsonPath("$[1].previousValue").doesNotExist());
	}

	@Test
	void rejectsInvalidLimitsAndScopeWithBadRequest() throws Exception {
		save(post(THRESHOLDS), "{\"quantity\":\"power\",\"scopeType\":\"ALL\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errore").value("indicare almeno uno tra minValue e maxValue"));
		save(post(THRESHOLDS),
				"{\"quantity\":\"power\",\"scopeType\":\"ALL\",\"minValue\":9,\"maxValue\":3}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errore").value("minValue deve essere minore di maxValue"));
		save(post(THRESHOLDS), "{\"quantity\":\"power\",\"scopeType\":\"DEVICE\",\"maxValue\":3}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errore").value("scopeId è obbligatorio per l'ambito DEVICE"));
		save(post(THRESHOLDS),
				"{\"quantity\":\"power\",\"scopeType\":\"ALL\",\"scopeId\":1,\"maxValue\":3}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errore").value("scopeId non va indicato per l'ambito ALL"));
		save(post(THRESHOLDS), "{\"quantity\":\"power\",\"scopeType\":\"EDIFICIO\",\"maxValue\":3}")
				.andExpect(status().isBadRequest());
	}

	@Test
	void rejectsMissingFieldsAndUnknownReferences() throws Exception {
		save(post(THRESHOLDS), "{\"quantity\":\" \",\"maxValue\":3}")
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.campi.quantity").value("quantity è obbligatorio"))
				.andExpect(jsonPath("$.campi.scopeType").value("scopeType è obbligatorio"));
		save(post(THRESHOLDS),
				"{\"quantity\":\"power\",\"scopeType\":\"BUILDING\",\"scopeId\":999999,\"maxValue\":3}")
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.errore").value("edificio non trovato: 999999"));
		save(post(THRESHOLDS),
				"{\"quantity\":\"power\",\"scopeType\":\"DEVICE\",\"scopeId\":999999,\"maxValue\":3}")
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.errore").value("dispositivo non trovato: 999999"));
	}

	@Test
	void unknownThresholdIsNotFound() throws Exception {
		mvc.perform(get(THRESHOLDS + "/999999").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isNotFound());
		save(put(THRESHOLDS + "/999999"), "{\"quantity\":\"power\",\"scopeType\":\"ALL\",\"maxValue\":3}")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.errore").value("soglia non trovata: 999999"));
	}

	private ResultActions save(
			MockHttpServletRequestBuilder request,
			String json) throws Exception {
		return mvc.perform(request.header(AuditService.AUTHOR_HEADER, AUTHOR)
				.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
				.contentType(MediaType.APPLICATION_JSON)
				.content(json));
	}

	private long createBuilding() throws Exception {
		String body = mvc.perform(post("/api/buildings").contentType(MediaType.APPLICATION_JSON)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.content("{\"name\":\"Sede nord\"}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(body, "$.id")).longValue();
	}
}
