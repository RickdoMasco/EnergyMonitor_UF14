package it.energymonitor.backend;

import static org.hamcrest.Matchers.startsWith;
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

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestcontainerConfiguration.class)
class AnomalyApiTests {

	private static final String ANOMALIES = "/api/anomalies";
	private static final String AUTHOR = "giulia.verdi";
	private static final String MEASURED_AT = "2026-12-03T08:00:00Z";
	private static final String LATER = "2026-12-03T08:01:00Z";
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
	private AuditLogRepository auditRepository;

	@Autowired
	private JwtService jwtService;

	private String bearer(String role) {
		return "Bearer " + jwtService.CreateJWT("test@test.local", List.of(role));
	}

	private long north;
	private long south;
	private long northDevice;
	private long southDevice;
	private long thresholdId;

	@BeforeEach
	void prepareData() throws Exception {
		clearDatabase();
		north = createId("/api/buildings", "{\"name\":\"Sede nord\"}");
		south = createId("/api/buildings", "{\"name\":\"Sede sud\"}");
		northDevice = createId("/api/simulators",
				"{\"ipAddress\":\"10.6.0.1\",\"macAddress\":\"AA:BB:CC:00:60:01\"}");
		southDevice = createId("/api/simulators",
				"{\"ipAddress\":\"10.6.0.2\",\"macAddress\":\"AA:BB:CC:00:60:02\"}");
		assign(northDevice, north);
		assign(southDevice, south);
		thresholdId = createId("/api/thresholds",
				"{\"quantity\":\"power\",\"scopeType\":\"ALL\",\"maxValue\":5}");
	}

	@AfterEach
	void clearDatabase() {
		anomalyRepository.deleteAll();
		thresholdRepository.deleteAll();
		measurementRepository.deleteAll();
		simulatorRepository.deleteAll();
		buildingRepository.deleteAll();
		auditRepository.deleteAll();
	}

	@Test
	void exceedingAThresholdGeneratesAVisibleAnomalyAndKeepsTheMeasurement() throws Exception {
		sendMeasurement(northDevice, 3.0, MEASURED_AT);
		mvc.perform(get(ANOMALIES).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("status", "open"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));

		long measurementId = sendMeasurement(northDevice, 7.5, LATER);

		String body = mvc.perform(get(ANOMALIES).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("status", "open"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].measurementId").value(measurementId))
				.andExpect(jsonPath("$[0].thresholdId").value(thresholdId))
				.andExpect(jsonPath("$[0].simulatorId").value(northDevice))
				.andExpect(jsonPath("$[0].buildingId").value(north))
				.andExpect(jsonPath("$[0].quantity").value("power"))
				.andExpect(jsonPath("$[0].measuredValue").value(7.5))
				.andExpect(jsonPath("$[0].unit").value("kW"))
				.andExpect(jsonPath("$[0].limitValue").value(5.0))
				.andExpect(jsonPath("$[0].type").value("ABOVE_MAX"))
				.andExpect(jsonPath("$[0].occurredAt").value(LATER))
				.andExpect(jsonPath("$[0].acknowledged").value(false))
				.andExpect(jsonPath("$[0].acknowledgedBy").doesNotExist())
				.andReturn().getResponse().getContentAsString();
		long anomalyId = ((Number) JsonPath.read(body, "$[0].id")).longValue();

		mvc.perform(get(ANOMALIES + "/" + anomalyId).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(anomalyId));
		mvc.perform(get("/api/measurements").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("simulatorId", String.valueOf(northDevice)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[1].id").value(measurementId))
				.andExpect(jsonPath("$[1].value").value(7.5));
	}

	@Test
	void acknowledgementIsRecordedOnceAndTracedInTheAudit() throws Exception {
		sendMeasurement(northDevice, 7.5, MEASURED_AT);
		long anomalyId = firstAnomalyId();

		mvc.perform(post(ANOMALIES + "/" + anomalyId + "/acknowledgement").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.header(AuditService.AUTHOR_HEADER, AUTHOR))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.acknowledged").value(true))
				.andExpect(jsonPath("$.acknowledgedBy").value(AUTHOR))
				.andExpect(jsonPath("$.acknowledgedAt").exists());

		mvc.perform(post(ANOMALIES + "/" + anomalyId + "/acknowledgement").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.header(AuditService.AUTHOR_HEADER, "altro.utente"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.errore").value(
						startsWith("anomalia già presa in visione da " + AUTHOR)));

		mvc.perform(get(ANOMALIES).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("status", "acknowledged"))
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].id").value(anomalyId));
		mvc.perform(get(ANOMALIES).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("status", "open"))
				.andExpect(jsonPath("$.length()").value(0));
		mvc.perform(get(ANOMALIES).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(jsonPath("$.length()").value(1));

		mvc.perform(get("/api/audit").param("entityType", "anomalia").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].author").value(AUTHOR))
				.andExpect(jsonPath("$[0].action").value("presa visione"))
				.andExpect(jsonPath("$[0].entityId").value(anomalyId))
				.andExpect(jsonPath("$[0].previousValue").value("presa in visione=no"))
				.andExpect(jsonPath("$[0].newValue").value("presa in visione=sì"));
	}

	@Test
	void filtersByBuildingAndDeviceFromTheNewest() throws Exception {
		sendMeasurement(northDevice, 7.5, MEASURED_AT);
		sendMeasurement(southDevice, 9.0, LATER);

		mvc.perform(get(ANOMALIES).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].simulatorId").value(southDevice))
				.andExpect(jsonPath("$[1].simulatorId").value(northDevice));
		mvc.perform(get(ANOMALIES).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("buildingId", String.valueOf(north)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].simulatorId").value(northDevice));
		mvc.perform(get(ANOMALIES).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("simulatorId", String.valueOf(southDevice)))
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].buildingId").value(south));
		mvc.perform(get(ANOMALIES).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("from", LATER))
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].simulatorId").value(southDevice));
	}

	@Test
	void rejectsInvalidFiltersAndUnknownAnomalies() throws Exception {
		mvc.perform(get(ANOMALIES).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("status", "chiuse"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errore").value("status deve essere uno tra open, acknowledged, all"));
		mvc.perform(get(ANOMALIES).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("buildingId", String.valueOf(UNKNOWN_ID)))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.errore").value("edificio non trovato: " + UNKNOWN_ID));
		mvc.perform(get(ANOMALIES + "/" + UNKNOWN_ID).header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.errore").value("anomalia non trovata: " + UNKNOWN_ID));
		mvc.perform(post(ANOMALIES + "/" + UNKNOWN_ID + "/acknowledgement").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isNotFound());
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

	private void assign(long simulatorId, long buildingId) throws Exception {
		mvc.perform(put("/api/simulators/" + simulatorId + "/assignment")
						.contentType(MediaType.APPLICATION_JSON)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.content("{\"buildingId\":" + buildingId + ",\"groupId\":null}"))
				.andExpect(status().isOk());
	}

	private long sendMeasurement(long simulatorId, double value, String measuredAt) throws Exception {
		return createId("/api/measurements", "{\"simulatorId\":" + simulatorId
				+ ",\"quantity\":\"power\",\"value\":" + value + ",\"unit\":\"kW\""
				+ ",\"measuredAt\":\"" + measuredAt + "\"}");
	}
}
