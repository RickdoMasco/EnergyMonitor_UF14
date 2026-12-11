package it.energymonitor.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.energymonitor.backend.domain.AnomalyType;
import it.energymonitor.backend.service.RuleBasedExplanationService.AnomalyFacts;
import it.energymonitor.backend.service.RuleBasedExplanationService.RecentValue;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Testo della spiegazione a regole: funzione pura, senza Spring né database. */
class RuleBasedExplanationServiceTests {

	private static final Instant OCCURRED_AT = Instant.parse("2026-12-03T08:00:00Z");
	private static final Duration STEP = Duration.ofMinutes(1);

	private final RuleBasedExplanationService service = new RuleBasedExplanationService();

	@Test
	void aboveMaxReportsValueLimitAbsoluteAndPercentExcess() {
		String text = service.explain(aboveMax(7.5, 5), List.of());

		assertTrue(text.contains("7,5 kW"), text);
		assertTrue(text.contains("oltre il massimo consentito di 5 kW"), text);
		assertTrue(text.contains("lo scostamento è di 2,5 kW (50%)"), text);
		assertTrue(text.contains("03/12/2026 08:00 UTC"), text);
		assertTrue(text.endsWith(RuleBasedExplanationService.CLOSING), text);
	}

	@Test
	void belowMinReportsTheShortfall() {
		AnomalyFacts facts = new AnomalyFacts("temperature", 15, "Cel", 18, AnomalyType.BELOW_MIN,
				OCCURRED_AT);

		String text = service.explain(facts, List.of());

		assertTrue(text.contains("sotto il minimo consentito di 18 Cel"), text);
		assertTrue(text.contains("lo scostamento è di 3 Cel (16,67%)"), text);
	}

	@Test
	void zeroLimitOmitsThePercentage() {
		String text = service.explain(aboveMax(2, 0), List.of());

		assertTrue(text.contains("lo scostamento è di 2 kW."), text);
		assertFalse(text.contains("%"), text);
	}

	@Test
	void withoutPreviousMeasurementsSaysTheTrendCannotBeEvaluated() {
		String text = service.explain(aboveMax(7.5, 5), List.of());

		assertTrue(text.contains("Non ci sono misure precedenti"), text);
		assertFalse(text.contains("episodio isolato"), text);
	}

	@Test
	void singlePreviousMeasurementIsNotEnoughForATrend() {
		String text = service.explain(aboveMax(7.5, 5), values(3));

		assertTrue(text.contains("una sola misura precedente (3 kW)"), text);
		assertTrue(text.contains("episodio isolato"), text);
	}

	@Test
	void risingAveragesAreReportedAsRising() {
		String text = service.explain(aboveMax(7.5, 5), values(1, 1.2, 3, 3.4));

		assertTrue(text.contains("Nelle 4 misure precedenti l'andamento era in salita"), text);
		assertTrue(text.contains("media da 1,1 kW a 3,2 kW"), text);
	}

	@Test
	void fallingAveragesAreReportedAsFalling() {
		AnomalyFacts facts = new AnomalyFacts("power", 0.5, "kW", 1, AnomalyType.BELOW_MIN, OCCURRED_AT);

		String text = service.explain(facts, values(4, 4, 2, 2));

		assertTrue(text.contains("in discesa"), text);
	}

	@Test
	void changesWithinTheToleranceAreStable() {
		String text = service.explain(aboveMax(7.5, 5), values(3, 3, 3.1, 3.1));

		assertTrue(text.contains("l'andamento era stabile"), text);
	}

	@Test
	void noPreviousValueBeyondTheLimitIsAnIsolatedEpisode() {
		String text = service.explain(aboveMax(7.5, 5), values(3, 4, 5));

		assertTrue(text.contains("Nessuna delle 3 misure precedenti superava il limite"), text);
		assertTrue(text.contains("episodio isolato"), text);
	}

	@Test
	void previousValuesBeyondTheLimitMakeItPersistent() {
		String text = service.explain(aboveMax(7.5, 5), values(4, 6, 6.5, 7));

		assertTrue(text.contains("3 delle 4 misure precedenti superavano già il limite"), text);
		assertTrue(text.contains("persistente"), text);
	}

	@Test
	void persistenceForBelowMinCountsValuesUnderTheLimit() {
		AnomalyFacts facts = new AnomalyFacts("power", 0.5, "kW", 1, AnomalyType.BELOW_MIN, OCCURRED_AT);

		String text = service.explain(facts, values(0.8, 1.5, 0.9));

		assertTrue(text.contains("2 delle 3 misure precedenti superavano già il limite"), text);
	}

	@Test
	void textHasAtMostFourSentences() {
		String text = service.explain(aboveMax(7.5, 5), values(4, 6, 6.5, 7));

		assertEquals(4, text.split("\\. |\\.$").length, text);
	}

	private static AnomalyFacts aboveMax(double value, double limit) {
		return new AnomalyFacts("power", value, "kW", limit, AnomalyType.ABOVE_MAX, OCCURRED_AT);
	}

	/** Valori in ordine cronologico, a un minuto di distanza, che terminano prima dell'anomalia. */
	private static List<RecentValue> values(double... values) {
		List<RecentValue> result = new ArrayList<>();
		Instant start = OCCURRED_AT.minus(STEP.multipliedBy(values.length));
		for (int i = 0; i < values.length; i++) {
			result.add(new RecentValue(start.plus(STEP.multipliedBy(i)), values[i]));
		}
		return result;
	}
}
