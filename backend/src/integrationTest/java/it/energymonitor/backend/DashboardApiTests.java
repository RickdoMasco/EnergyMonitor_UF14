package it.energymonitor.backend;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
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
import it.energymonitor.backend.service.JwtService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
class DashboardApiTests {

	private static final String DASHBOARD = "/api/dashboard";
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

	private long north;
	private long hvac;
	private long northHvacDevice;

	/**
	 * Edificio "Sede nord" con due dispositivi, il primo anche nel gruppo "Climatizzazione".
	 * Soglia power max 5: l'ultima misura di power del primo dispositivo (7.5) genera un'anomalia.
	 */
	@BeforeEach
	void prepareData() throws Exception {
		clearDatabase();
		north = createId("/api/buildings", "{\"name\":\"Sede nord\"}");
		createId("/api/buildings", "{\"name\":\"Archivio\"}");
		hvac = createId("/api/groups", "{\"name\":\"Climatizzazione\"}");
		northHvacDevice = createId("/api/simulators",
				"{\"ipAddress\":\"10.7.0.1\",\"macAddress\":\"AA:BB:CC:00:70:01\"}");
		long northDevice = createId("/api/simulators",
				"{\"ipAddress\":\"10.7.0.2\",\"macAddress\":\"AA:BB:CC:00:70:02\"}");
		assign(northHvacDevice, north, hvac);
		assign(northDevice, north, null);
		createId("/api/thresholds", "{\"quantity\":\"power\",\"scopeType\":\"ALL\",\"maxValue\":5}");

		Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
		sendMeasurement(northHvacDevice, "power", 2.0, "kW", now.minusSeconds(120));
		sendMeasurement(northHvacDevice, "temperature", 20.0, "Cel", now.minusSeconds(60));
		sendMeasurement(northHvacDevice, "humidity", 40.0, "%", now.minusSeconds(60));
		sendMeasurement(northHvacDevice, "power", 7.5, "kW", now.minusSeconds(30));
		sendMeasurement(northDevice, "power", 1.5, "kW", now.minusSeconds(60));
		sendMeasurement(northDevice, "temperature", 22.0, "Cel", now.minusSeconds(60));
		sendMeasurement(northDevice, "humidity", 50.0, "%", now.minusSeconds(60));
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
	void listsBuildingsAndGroupsAsScopesOrderedByName() throws Exception {
		mvc.perform(get(DASHBOARD + "/scopes").header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.buildings.length()").value(2))
				.andExpect(jsonPath("$.buildings[0].name").value("Archivio"))
				.andExpect(jsonPath("$.buildings[1].id").value(north))
				.andExpect(jsonPath("$.buildings[1].name").value("Sede nord"))
				.andExpect(jsonPath("$.buildings[1].type").value("building"))
				.andExpect(jsonPath("$.groups.length()").value(1))
				.andExpect(jsonPath("$.groups[0].id").value(hvac))
				.andExpect(jsonPath("$.groups[0].name").value("Climatizzazione"))
				.andExpect(jsonPath("$.groups[0].type").value("group"));
	}

	@Test
	void buildingDashboardAggregatesItsDevices() throws Exception {
		mvc.perform(get(DASHBOARD).param("scopeType", "building").param("scopeId", String.valueOf(north))
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kpis.length()").value(5))
				.andExpect(jsonPath("$.kpis[0].label").value("Dispositivi online"))
				.andExpect(jsonPath("$.kpis[0].value").value("2 / 2"))
				.andExpect(jsonPath("$.kpis[0].status").value("normal"))
				.andExpect(jsonPath("$.kpis[1].label").value("Anomalie da gestire"))
				.andExpect(jsonPath("$.kpis[1].value").value(1))
				.andExpect(jsonPath("$.kpis[1].status").value("warning"))
				.andExpect(jsonPath("$.kpis[2].label").value("Potenza attuale"))
				.andExpect(jsonPath("$.kpis[2].value").value(9.0))
				.andExpect(jsonPath("$.kpis[2].unit").value("kW"))
				.andExpect(jsonPath("$.kpis[3].label").value("Temperatura media"))
				.andExpect(jsonPath("$.kpis[3].value").value(21.0))
				.andExpect(jsonPath("$.kpis[3].unit").value("Cel"))
				.andExpect(jsonPath("$.kpis[4].label").value("Umidità media"))
				.andExpect(jsonPath("$.kpis[4].value").value(45.0))
				.andExpect(jsonPath("$.kpis[4].unit").value("%"))
				.andExpect(jsonPath("$.trend.length()").value(greaterThanOrEqualTo(1)))
				.andExpect(jsonPath("$.trend[0].unit").value("kW"))
				.andExpect(jsonPath("$.anomalies.length()").value(1))
				.andExpect(jsonPath("$.anomalies[0].title").value("power sopra il massimo"))
				.andExpect(jsonPath("$.anomalies[0].description")
						.value("Valore 7.5 kW, limite 5.0 kW (dispositivo " + northHvacDevice + ")"))
				.andExpect(jsonPath("$.anomalies[0].severity").value("high"))
				.andExpect(jsonPath("$.anomalies[0].acknowledged").value(false))
				.andExpect(jsonPath("$.lastUpdatedAt").isNotEmpty())
				.andExpect(jsonPath("$.stale").value(false));
	}

	@Test
	void groupDashboardOnlyIncludesTheGroupDevices() throws Exception {
		mvc.perform(get(DASHBOARD).param("scopeType", "group").param("scopeId", String.valueOf(hvac))
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kpis[0].value").value("1 / 1"))
				.andExpect(jsonPath("$.kpis[1].value").value(1))
				.andExpect(jsonPath("$.kpis[2].value").value(7.5))
				.andExpect(jsonPath("$.kpis[3].value").value(20.0))
				.andExpect(jsonPath("$.kpis[4].value").value(40.0))
				.andExpect(jsonPath("$.anomalies.length()").value(1))
				.andExpect(jsonPath("$.stale").value(false));
	}

	@Test
	void rejectsInvalidScopeTypeAndUnknownScope() throws Exception {
		mvc.perform(get(DASHBOARD).param("scopeType", "room").param("scopeId", String.valueOf(north))
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errore").value("scopeType deve essere uno tra building, group"));
		mvc.perform(get(DASHBOARD).param("scopeType", "building")
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isBadRequest());
		mvc.perform(get(DASHBOARD).param("scopeType", "building").param("scopeId", String.valueOf(UNKNOWN_ID))
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.errore").value("edificio non trovato: " + UNKNOWN_ID));
		mvc.perform(get(DASHBOARD).param("scopeType", "group").param("scopeId", String.valueOf(UNKNOWN_ID))
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR)))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.errore").value("gruppo non trovato: " + UNKNOWN_ID));
	}

	private long createId(String path, String body) throws Exception {
		String response = mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.content(body))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(response, "$.id")).longValue();
	}

	private void assign(long simulatorId, Long buildingId, Long groupId) throws Exception {
		mvc.perform(put("/api/simulators/" + simulatorId + "/assignment")
						.contentType(MediaType.APPLICATION_JSON)
						.header(HttpHeaders.AUTHORIZATION, bearer(RoleNames.ADMINISTRATOR))
						.content("{\"buildingId\":" + buildingId + ",\"groupId\":" + groupId + "}"))
				.andExpect(status().isOk());
	}

	private void sendMeasurement(long simulatorId, String quantity, double value, String unit,
			Instant measuredAt) throws Exception {
		createId("/api/measurements", "{\"simulatorId\":" + simulatorId + ",\"quantity\":\"" + quantity
				+ "\",\"value\":" + value + ",\"unit\":\"" + unit + "\",\"measuredAt\":\"" + measuredAt + "\"}");
	}
}
