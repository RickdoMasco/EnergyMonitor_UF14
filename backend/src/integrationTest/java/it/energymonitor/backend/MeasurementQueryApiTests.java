package it.energymonitor.backend;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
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
class MeasurementQueryApiTests {

	private static final String T1 = "2026-01-10T08:00:00Z";
	private static final String T2 = "2026-01-10T09:00:00Z";
	private static final String T3 = "2026-01-10T10:00:00Z";
	private static final long UNKNOWN_ID = 999999L;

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
	private JwtService jwtService;

	private String bearer(String role) {
		return "Bearer " + jwtService.CreateJWT("test@test.local", List.of(role));
	}

	@Autowired
	private AuditLogRepository auditRepository;

	private long north;
	private long south;
	private long hvac;
	private long first;
	private long second;
	private long third;

	@BeforeEach
	void prepareData() throws Exception {
		clearDatabase();
		north = createId("/api/buildings", "{\"name\":\"Sede nord\"}");
		south = createId("/api/buildings", "{\"name\":\"Sede sud\"}");
		hvac = createId("/api/groups", "{\"name\":\"Climatizzazione\"}");
		first = createSimulator("10.2.0.1", "AA:BB:CC:00:10:01");
		second = createSimulator("10.2.0.2", "AA:BB:CC:00:10:02");
		third = createSimulator("10.2.0.3", "AA:BB:CC:00:10:03");
		assign(first, north, hvac);
		assign(second, north, null);
		assign(third, south, hvac);

		sendMeasurement(first, "power", 1.0, "kW", T1);
		sendMeasurement(first, "power", 2.0, "kW", T3);
		sendMeasurement(first, "power", 1.5, "kW", T2);
		sendMeasurement(first, "temperature", 20.5, "Cel", T2);
		sendMeasurement(second, "power", 5.0, "kW", T1);
		sendMeasurement(third, "power", 7.0, "kW", T2);
	}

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
	void returnsWholeHistoryInAscendingOrder() throws Exception {
		mvc.perform(get("/api/measurements").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(6))
				.andExpect(jsonPath("$[*].measuredAt", contains(
						"2026-01-10T08:00:00Z", "2026-01-10T08:00:00Z",
						"2026-01-10T09:00:00Z", "2026-01-10T09:00:00Z", "2026-01-10T09:00:00Z",
						"2026-01-10T10:00:00Z")));
	}

	@Test
	void filtersBySimulatorAndQuantityIgnoringCase() throws Exception {
		mvc.perform(get("/api/measurements").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.param("simulatorId", String.valueOf(first))
						.param("quantity", "POWER"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].value", contains(1.0, 1.5, 2.0)))
				.andExpect(jsonPath("$[*].quantity", everyItem(is("power"))));
	}

	@Test
	void filtersByBuildingAndGroup() throws Exception {
		mvc.perform(get("/api/measurements").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("buildingId", String.valueOf(south)))
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].simulatorId").value(third));
		mvc.perform(get("/api/measurements").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("buildingId", String.valueOf(north)))
				.andExpect(jsonPath("$.length()").value(5));
		mvc.perform(get("/api/measurements").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.param("groupId", String.valueOf(hvac))
						.param("quantity", "power"))
				.andExpect(jsonPath("$[*].value", contains(1.0, 1.5, 7.0, 2.0)));
	}

	@Test
	void filtersByPeriodWithInclusiveBounds() throws Exception {
		mvc.perform(get("/api/measurements").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("from", T2).param("to", T2))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[*].measuredAt", everyItem(is(T2))));
		mvc.perform(get("/api/measurements").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("from", T3))
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].value").value(2.0));
	}

	@Test
	void limitKeepsTheMostRecentMeasurementsInAscendingOrder() throws Exception {
		mvc.perform(get("/api/measurements").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.param("simulatorId", String.valueOf(first))
						.param("quantity", "power")
						.param("limit", "2"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].value", contains(1.5, 2.0)));
	}

	@Test
	void latestReturnsOneValuePerSimulatorAndQuantity() throws Exception {
		mvc.perform(get("/api/measurements/latest").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(4))
				.andExpect(jsonPath("$[0].simulatorId").value(first))
				.andExpect(jsonPath("$[0].quantity").value("power"))
				.andExpect(jsonPath("$[0].value").value(2.0))
				.andExpect(jsonPath("$[1].quantity").value("temperature"))
				.andExpect(jsonPath("$[2].simulatorId").value(second))
				.andExpect(jsonPath("$[3].simulatorId").value(third));
		mvc.perform(get("/api/measurements/latest").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("groupId", String.valueOf(hvac)))
				.andExpect(jsonPath("$.length()").value(3));
		mvc.perform(get("/api/measurements/latest").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.param("buildingId", String.valueOf(north))
						.param("simulatorId", String.valueOf(second)))
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].value").value(5.0));
	}

	@Test
	void rejectsInvalidParameters() throws Exception {
		mvc.perform(get("/api/measurements").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("from", T3).param("to", T1))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errore").value("from non può essere successivo a to"));
		mvc.perform(get("/api/measurements").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("limit", "0"))
				.andExpect(status().isBadRequest());
		mvc.perform(get("/api/measurements").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("limit", "10001"))
				.andExpect(status().isBadRequest());
		mvc.perform(get("/api/measurements").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("from", "ieri"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void rejectsUnknownReferences() throws Exception {
		mvc.perform(get("/api/measurements").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("buildingId", String.valueOf(UNKNOWN_ID)))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.errore").value("edificio non trovato: " + UNKNOWN_ID));
		mvc.perform(get("/api/measurements").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("groupId", String.valueOf(UNKNOWN_ID)))
				.andExpect(status().isUnprocessableEntity());
		mvc.perform(get("/api/measurements/latest").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)).param("simulatorId", String.valueOf(UNKNOWN_ID)))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.errore").value("dispositivo non trovato: " + UNKNOWN_ID));
	}

	private long createId(String path, String body) throws Exception {
		String response = mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.content(body))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(response, "$.id")).longValue();
	}

	private long createSimulator(String ip, String mac) throws Exception {
		return createId("/api/simulators",
				"{\"ipAddress\":\"" + ip + "\",\"macAddress\":\"" + mac + "\"}");
	}

	private void assign(long simulatorId, Long buildingId, Long groupId) throws Exception {
		mvc.perform(put("/api/simulators/" + simulatorId + "/assignment")
						.contentType(MediaType.APPLICATION_JSON)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.content("{\"buildingId\":" + buildingId + ",\"groupId\":" + groupId + "}"))
				.andExpect(status().isOk());
	}

	private void sendMeasurement(long simulatorId, String quantity, double value, String unit,
			String measuredAt) throws Exception {
		mvc.perform(post("/api/measurements").contentType(MediaType.APPLICATION_JSON)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.content("{\"simulatorId\":" + simulatorId + ",\"quantity\":\"" + quantity
								+ "\",\"value\":" + value + ",\"unit\":\"" + unit
								+ "\",\"measuredAt\":\"" + measuredAt + "\"}"))
				.andExpect(status().isCreated());
	}
}
