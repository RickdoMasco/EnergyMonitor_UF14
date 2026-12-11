package it.energymonitor.backend;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

/** Spiegazione delle anomalie senza chiave AI: sempre la spiegazione a regole. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestcontainerConfiguration.class)
class AnomalyExplanationApiTests {

	private static final String ANOMALIES = "/api/anomalies";
	private static final String IP = "10.8.0.1";
	private static final String MAC = "AA:BB:CC:00:80:01";
	private static final long UNKNOWN_ID = 999999L;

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

	private long device;

	@BeforeEach
	void prepareData() throws Exception {
		clearDatabase();
		device = createId("/api/simulators",
				"{\"ipAddress\":\"" + IP + "\",\"macAddress\":\"" + MAC + "\"}");
		createId("/api/thresholds", "{\"quantity\":\"power\",\"scopeType\":\"ALL\",\"maxValue\":5}");
	}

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
	void explainsAnAnomalyWithRulesAndLeavesDataUnchanged() throws Exception {
		sendMeasurement(4.0, "2026-12-03T07:58:00Z");
		sendMeasurement(4.5, "2026-12-03T07:59:00Z");
		long measurementId = sendMeasurement(7.5, "2026-12-03T08:00:00Z");
		long anomalyId = firstAnomalyId();
		String anomalyBefore = mvc.perform(get(ANOMALIES + "/" + anomalyId).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andReturn().getResponse().getContentAsString();

		mvc.perform(get(ANOMALIES + "/" + anomalyId + "/explanation").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.anomalyId").value(anomalyId))
				.andExpect(jsonPath("$.source").value("regole"))
				.andExpect(jsonPath("$.model").doesNotExist())
				.andExpect(jsonPath("$.generatedAt").exists())
				.andExpect(jsonPath("$.text").value(containsString("7,5 kW")))
				.andExpect(jsonPath("$.text").value(containsString("massimo consentito di 5 kW")))
				.andExpect(jsonPath("$.text").value(containsString("Nelle 2 misure precedenti")))
				.andExpect(jsonPath("$.text").value(containsString("episodio isolato")))
				.andExpect(jsonPath("$.text").value(not(containsString(IP))))
				.andExpect(jsonPath("$.text").value(not(containsString(MAC))));

		mvc.perform(get(ANOMALIES + "/" + anomalyId).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isOk())
				.andExpect(result -> assertEquals(
						anomalyBefore, result.getResponse().getContentAsString()));
		mvc.perform(get("/api/measurements").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("simulatorId", String.valueOf(device)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[2].id").value(measurementId))
				.andExpect(jsonPath("$[2].value").value(7.5));
		mvc.perform(get(ANOMALIES).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))).andExpect(jsonPath("$.length()").value(1));
	}

	@Test
	void unknownAnomalyIsNotFound() throws Exception {
		mvc.perform(get(ANOMALIES + "/" + UNKNOWN_ID + "/explanation").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.errore").value("anomalia non trovata: " + UNKNOWN_ID));
	}

	private long firstAnomalyId() throws Exception {
		String body = mvc.perform(get(ANOMALIES).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(body, "$[0].id")).longValue();
	}

	private long createId(String path, String body) throws Exception {
		String response = mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.content(body))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(response, "$.id")).longValue();
	}

	private long sendMeasurement(double value, String measuredAt) throws Exception {
		return createId("/api/measurements", "{\"simulatorId\":" + device
				+ ",\"quantity\":\"power\",\"value\":" + value + ",\"unit\":\"kW\""
				+ ",\"measuredAt\":\"" + measuredAt + "\"}");
	}
}
