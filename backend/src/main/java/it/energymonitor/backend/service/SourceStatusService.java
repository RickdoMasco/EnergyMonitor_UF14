package it.energymonitor.backend.service;

import it.energymonitor.backend.domain.SourceState;
import it.energymonitor.backend.domain.SourceStatus;
import it.energymonitor.backend.domain.SourcesStatusReport;
import it.energymonitor.backend.persistence.entity.SensorSimulatorEntity;
import it.energymonitor.backend.persistence.repository.SensorSimulatorRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Calcola se ogni sorgente è raggiungibile in base all'ultimo contatto. Una sorgente che invia
 * misure rifiutate ma recenti è comunque raggiungibile: il motivo resta in lastOutcome/lastOutcomeReason.
 */
@Service
@Transactional(readOnly = true)
public class SourceStatusService {

	private final SensorSimulatorRepository repository;
	private final Clock clock;
	private final long offlineAfterSeconds;
	private final Duration offlineAfter;

	public SourceStatusService(
			SensorSimulatorRepository repository,
			Clock clock,
			@Value("${energymonitor.sources.offline-after-seconds}") long offlineAfterSeconds) {
		this.repository = repository;
		this.clock = clock;
		this.offlineAfterSeconds = offlineAfterSeconds;
		this.offlineAfter = Duration.ofSeconds(offlineAfterSeconds);
	}

	public SourcesStatusReport getReport() {
		Instant now = clock.instant();
		List<SourceState> sources = repository.findAllByOrderByIdAsc().stream()
				.map(simulator -> toState(simulator, now))
				.toList();
		return new SourcesStatusReport(
				now,
				offlineAfterSeconds,
				count(sources, SourceStatus.ONLINE),
				count(sources, SourceStatus.OFFLINE),
				count(sources, SourceStatus.NEVER_SEEN),
				count(sources, SourceStatus.DISABLED),
				sources);
	}

	/** Regole in ordine: disattivato, mai visto, oltre la soglia (offline), altrimenti online. */
	public SourceStatus statusOf(SensorSimulatorEntity simulator, Instant now) {
		if (!simulator.isFunctioning()) {
			return SourceStatus.DISABLED;
		}
		if (simulator.getLastContactAt() == null) {
			return SourceStatus.NEVER_SEEN;
		}
		if (Duration.between(simulator.getLastContactAt(), now).compareTo(offlineAfter) > 0) {
			return SourceStatus.OFFLINE;
		}
		return SourceStatus.ONLINE;
	}

	private SourceState toState(SensorSimulatorEntity simulator, Instant now) {
		Instant lastContactAt = simulator.getLastContactAt();
		return new SourceState(
				simulator.getId(),
				simulator.getIpAddress(),
				simulator.getMacAddress(),
				simulator.getBuilding() == null ? null : simulator.getBuilding().getId(),
				simulator.getGroup() == null ? null : simulator.getGroup().getId(),
				statusOf(simulator, now),
				lastContactAt,
				simulator.getLastOutcome(),
				simulator.getLastOutcomeReason(),
				lastContactAt == null ? null : secondsBetween(lastContactAt, now));
	}

	private static long secondsBetween(Instant from, Instant to) {
		return Duration.between(from, to).getSeconds();
	}

	private static long count(List<SourceState> sources, SourceStatus status) {
		return sources.stream().filter(source -> source.status() == status).count();
	}
}
