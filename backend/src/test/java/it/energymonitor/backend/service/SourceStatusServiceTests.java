package it.energymonitor.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

import it.energymonitor.backend.domain.IngestionOutcome;
import it.energymonitor.backend.domain.SourceState;
import it.energymonitor.backend.domain.SourceStatus;
import it.energymonitor.backend.domain.SourcesStatusReport;
import it.energymonitor.backend.persistence.entity.SensorSimulatorEntity;
import it.energymonitor.backend.persistence.repository.SensorSimulatorRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SourceStatusServiceTests {

	private static final long OFFLINE_AFTER_SECONDS = 300;
	private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");
	private static final String REJECTION_REASON = "valore fuori intervallo";

	@Mock
	private SensorSimulatorRepository repository;

	private SourceStatusService service;

	@BeforeEach
	void setUp() {
		service = new SourceStatusService(repository, Clock.fixed(NOW, ZoneOffset.UTC), OFFLINE_AFTER_SECONDS);
	}

	@Test
	void disabledWinsEvenWithRecentContact() {
		SensorSimulatorEntity simulator = simulator(1L, IngestionOutcome.ACCEPTED, NOW.minusSeconds(10));
		simulator.changeFunctioning(false);

		assertEquals(SourceStatus.DISABLED, service.statusOf(simulator, NOW));
	}

	@Test
	void neverContactedIsNeverSeen() {
		assertEquals(SourceStatus.NEVER_SEEN, service.statusOf(simulator(1L, null, null), NOW));
	}

	@Test
	void contactOlderThanThresholdIsOffline() {
		SensorSimulatorEntity simulator =
				simulator(1L, IngestionOutcome.ACCEPTED, NOW.minusSeconds(OFFLINE_AFTER_SECONDS * 2));

		assertEquals(SourceStatus.OFFLINE, service.statusOf(simulator, NOW));
	}

	@Test
	void contactExactlyAtThresholdIsStillOnline() {
		SensorSimulatorEntity simulator =
				simulator(1L, IngestionOutcome.ACCEPTED, NOW.minusSeconds(OFFLINE_AFTER_SECONDS));

		assertEquals(SourceStatus.ONLINE, service.statusOf(simulator, NOW));
	}

	@Test
	void contactJustOverThresholdIsOffline() {
		SensorSimulatorEntity simulator = simulator(
				1L, IngestionOutcome.ACCEPTED, NOW.minusSeconds(OFFLINE_AFTER_SECONDS).minusMillis(1));

		assertEquals(SourceStatus.OFFLINE, service.statusOf(simulator, NOW));
	}

	@Test
	void recentRejectedMeasurementStillMeansReachable() {
		SensorSimulatorEntity simulator = simulator(1L, IngestionOutcome.REJECTED, NOW.minusSeconds(5));
		when(repository.findAllByOrderByIdAsc()).thenReturn(List.of(simulator));

		SourceState state = service.getReport().sources().get(0);

		assertEquals(SourceStatus.ONLINE, state.status());
		assertEquals(IngestionOutcome.REJECTED, state.lastOutcome());
		assertEquals(REJECTION_REASON, state.lastOutcomeReason());
		assertEquals(5L, state.secondsSinceLastContact());
	}

	@Test
	void reportCountsEachStatusAndKeepsOrder() {
		SensorSimulatorEntity disabled = simulator(4L, null, null);
		disabled.changeFunctioning(false);
		when(repository.findAllByOrderByIdAsc()).thenReturn(List.of(
				simulator(1L, IngestionOutcome.ACCEPTED, NOW.minusSeconds(60)),
				simulator(2L, IngestionOutcome.ACCEPTED, NOW.minusSeconds(OFFLINE_AFTER_SECONDS * 2)),
				simulator(3L, null, null),
				disabled,
				simulator(5L, IngestionOutcome.ACCEPTED, NOW)));

		SourcesStatusReport report = service.getReport();

		assertEquals(NOW, report.checkedAt());
		assertEquals(OFFLINE_AFTER_SECONDS, report.offlineAfterSeconds());
		assertEquals(2, report.online());
		assertEquals(1, report.offline());
		assertEquals(1, report.neverSeen());
		assertEquals(1, report.disabled());
		assertEquals(List.of(1L, 2L, 3L, 4L, 5L),
				report.sources().stream().map(SourceState::simulatorId).toList());
		assertEquals(OFFLINE_AFTER_SECONDS * 2, report.sources().get(1).secondsSinceLastContact());
		assertNull(report.sources().get(2).secondsSinceLastContact());
		assertNull(report.sources().get(2).lastContactAt());
	}

	private static SensorSimulatorEntity simulator(long id, IngestionOutcome outcome, Instant lastContactAt) {
		SensorSimulatorEntity simulator = new SensorSimulatorEntity("10.0.0." + id, "AA:BB:CC:00:00:0" + id);
		ReflectionTestUtils.setField(simulator, "id", id);
		if (lastContactAt != null) {
			String reason = outcome == IngestionOutcome.REJECTED ? REJECTION_REASON : null;
			simulator.recordContact(outcome, reason, lastContactAt);
		}
		return simulator;
	}
}
