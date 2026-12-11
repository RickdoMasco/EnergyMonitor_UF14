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
import it.energymonitor.backend.persistence.repository.MeasurementRepository;
import it.energymonitor.backend.persistence.repository.SensorSimulatorRepository;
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
class SourceStatusApiTests {

	private static final int DEFAULT_OFFLINE_AFTER_SECONDS = 300;

	@Autowired
	private MockMvc mvc;

	@Autowired
	private AnomalyRepository anomalyRepository;

	@Autowired
	private MeasurementRepository measurementRepository;

	@Autowired
	private SensorSimulatorRepository simulatorRepository;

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
		auditRepository.deleteAll();
	}

	@Test
	void distinguishesOnlineNeverSeenAndDisabledSources() throws Exception {
		long online = createSimulator("10.2.0.1", "AA:BB:CC:00:02:01");
		long neverSeen = createSimulator("10.2.0.2", "AA:BB:CC:00:02:02");
		long disabled = createSimulator("10.2.0.3", "AA:BB:CC:00:02:03");

		mvc.perform(post("/api/measurements").contentType(MediaType.APPLICATION_JSON)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.content("{\"simulatorId\":" + online
								+ ",\"quantity\":\"power\",\"value\":3.2,\"unit\":\"kW\"}"))
				.andExpect(status().isCreated());
		mvc.perform(put("/api/simulators/" + disabled + "/functioning")
						.contentType(MediaType.APPLICATION_JSON)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.content("{\"functioning\":false}"))
				.andExpect(status().isOk());

		mvc.perform(get("/api/sources/status").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.checkedAt").exists())
				.andExpect(jsonPath("$.offlineAfterSeconds").value(DEFAULT_OFFLINE_AFTER_SECONDS))
				.andExpect(jsonPath("$.online").value(1))
				.andExpect(jsonPath("$.offline").value(0))
				.andExpect(jsonPath("$.neverSeen").value(1))
				.andExpect(jsonPath("$.disabled").value(1))
				.andExpect(jsonPath("$.sources.length()").value(3))
				.andExpect(jsonPath("$.sources[0].simulatorId").value(online))
				.andExpect(jsonPath("$.sources[0].status").value("ONLINE"))
				.andExpect(jsonPath("$.sources[0].lastOutcome").value("ACCEPTED"))
				.andExpect(jsonPath("$.sources[0].secondsSinceLastContact").isNumber())
				.andExpect(jsonPath("$.sources[1].simulatorId").value(neverSeen))
				.andExpect(jsonPath("$.sources[1].status").value("NEVER_SEEN"))
				.andExpect(jsonPath("$.sources[1].lastContactAt").isEmpty())
				.andExpect(jsonPath("$.sources[1].secondsSinceLastContact").isEmpty())
				.andExpect(jsonPath("$.sources[2].simulatorId").value(disabled))
				.andExpect(jsonPath("$.sources[2].status").value("DISABLED"));
	}

	@Test
	void emptyRegistryGivesEmptyReport() throws Exception {
		mvc.perform(get("/api/sources/status").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.online").value(0))
				.andExpect(jsonPath("$.sources.length()").value(0));
	}

	private long createSimulator(String ipAddress, String macAddress) throws Exception {
		String body = mvc.perform(post("/api/simulators").contentType(MediaType.APPLICATION_JSON)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.content("{\"ipAddress\":\"" + ipAddress + "\",\"macAddress\":\"" + macAddress + "\"}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(body, "$.id")).longValue();
	}
}
