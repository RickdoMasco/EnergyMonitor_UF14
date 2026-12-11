package it.energymonitor.backend.domain;

import java.time.Instant;
import java.util.List;

/** Riepilogo dello stato delle sorgenti al momento {@code checkedAt}, sorgenti ordinate per id. */
public record SourcesStatusReport(
		Instant checkedAt,
		long offlineAfterSeconds,
		long online,
		long offline,
		long neverSeen,
		long disabled,
		List<SourceState> sources) {
}
