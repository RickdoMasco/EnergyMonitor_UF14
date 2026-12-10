package it.energymonitor.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import it.energymonitor.backend.domain.AnomalyExplanation;
import it.energymonitor.backend.domain.AnomalyType;
import it.energymonitor.backend.domain.ThresholdScope;
import it.energymonitor.backend.persistence.entity.AnomalyEntity;
import it.energymonitor.backend.persistence.entity.MeasurementEntity;
import it.energymonitor.backend.persistence.entity.QuantityEntity;
import it.energymonitor.backend.persistence.entity.SensorSimulatorEntity;
import it.energymonitor.backend.persistence.entity.ThresholdEntity;
import it.energymonitor.backend.persistence.repository.AnomalyRepository;
import it.energymonitor.backend.persistence.repository.MeasurementRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

/** Scelta tra spiegazione AI e a regole, con un generatore finto: nessuna chiamata di rete. */
@ExtendWith(MockitoExtension.class)
class AnomalyExplanationServiceTests {

	private static final Instant NOW = Instant.parse("2026-12-03T09:00:00Z");
	private static final Instant MEASURED_AT = Instant.parse("2026-12-03T08:00:00Z");
	private static final Instant EARLIER = Instant.parse("2026-12-03T07:59:00Z");
	private static final long ANOMALY_ID = 11L;
	private static final long SIMULATOR_ID = 5L;
	private static final long MEASUREMENT_ID = 40L;
	private static final String IP = "10.6.0.1";
	private static final String MAC = "AA:BB:CC:00:60:01";
	private static final String MODEL = "modello-di-prova";
	private static final String AI_TEXT = "Il valore è salito rapidamente rispetto alle misure precedenti.";

	@Mock
	private AnomalyRepository anomalyRepository;

	@Mock
	private MeasurementRepository measurementRepository;

	private final AtomicReference<String> sentPrompt = new AtomicReference<>();

	@BeforeEach
	void prepareData() {
		SensorSimulatorEntity simulator = new SensorSimulatorEntity(IP, MAC);
		ReflectionTestUtils.setField(simulator, "id", SIMULATOR_ID);
		QuantityEntity power = new QuantityEntity("power");
		MeasurementEntity measurement = new MeasurementEntity(simulator, power, 7.5, "kW", MEASURED_AT);
		ReflectionTestUtils.setField(measurement, "id", MEASUREMENT_ID);
		MeasurementEntity previous = new MeasurementEntity(simulator, power, 3.0, "kW", EARLIER);
		ThresholdEntity threshold = new ThresholdEntity("power", ThresholdScope.ALL, null, null, 5.0,
				true, NOW);
		AnomalyEntity anomaly = new AnomalyEntity(measurement, threshold, AnomalyType.ABOVE_MAX, 5.0, NOW);
		ReflectionTestUtils.setField(anomaly, "id", ANOMALY_ID);

		lenient().when(anomalyRepository.findWithMeasurementById(ANOMALY_ID)).thenReturn(Optional.of(anomaly));
		lenient().when(measurementRepository.findRecentUntil(eq(SIMULATOR_ID), eq("power"), eq(MEASURED_AT),
				eq(MEASUREMENT_ID), any(Pageable.class))).thenReturn(List.of(previous));
	}

	@Test
	void withoutKeyUsesTheRuleBasedExplanation() {
		AnomalyExplanation explanation = service(new FakeGenerator(false, () -> AI_TEXT)).explain(ANOMALY_ID);

		assertEquals(ANOMALY_ID, explanation.anomalyId());
		assertEquals(AnomalyExplanationService.SOURCE_RULES, explanation.source());
		assertNull(explanation.model());
		assertEquals(NOW, explanation.generatedAt());
		assertTrue(explanation.text().contains("7,5 kW"), explanation.text());
		assertTrue(explanation.text().contains("5 kW"), explanation.text());
		assertNull(sentPrompt.get());
	}

	@Test
	void withAWorkingGeneratorReturnsTheAiTextAndModel() {
		AnomalyExplanation explanation = service(new FakeGenerator(true, () -> "  " + AI_TEXT + "  "))
				.explain(ANOMALY_ID);

		assertEquals(AnomalyExplanationService.SOURCE_AI, explanation.source());
		assertEquals(MODEL, explanation.model());
		assertEquals(AI_TEXT, explanation.text());
	}

	@Test
	void aiExplanationIsGeneratedOnlyOncePerAnomaly() {
		AtomicInteger calls = new AtomicInteger();
		AnomalyExplanationService service = service(new FakeGenerator(true, () -> {
			calls.incrementAndGet();
			return AI_TEXT;
		}));

		AnomalyExplanation first = service.explain(ANOMALY_ID);
		AnomalyExplanation second = service.explain(ANOMALY_ID);

		assertEquals(1, calls.get());
		assertEquals(first, second);
	}

	@Test
	void generatorErrorFallsBackToRules() {
		AnomalyExplanation explanation = service(new FakeGenerator(true, () -> {
			throw new IllegalStateException("timeout");
		})).explain(ANOMALY_ID);

		assertEquals(AnomalyExplanationService.SOURCE_RULES, explanation.source());
		assertNull(explanation.model());
		assertTrue(explanation.text().endsWith(RuleBasedExplanationService.CLOSING));
	}

	@Test
	void emptyOrBlankAiTextFallsBackToRules() {
		assertEquals(AnomalyExplanationService.SOURCE_RULES,
				service(new FakeGenerator(true, () -> null)).explain(ANOMALY_ID).source());
		assertEquals(AnomalyExplanationService.SOURCE_RULES,
				service(new FakeGenerator(true, () -> "   ")).explain(ANOMALY_ID).source());
	}

	@Test
	void promptContainsDerivedDataButNoIpOrMac() {
		service(new FakeGenerator(true, () -> AI_TEXT)).explain(ANOMALY_ID);

		String prompt = sentPrompt.get();
		assertTrue(prompt.contains("Grandezza: power"), prompt);
		assertTrue(prompt.contains("Valore misurato: 7.5"), prompt);
		assertTrue(prompt.contains("Limite: 5.0"), prompt);
		assertTrue(prompt.contains(EARLIER + ": 3.0"), prompt);
		assertTrue(prompt.contains(RuleBasedExplanationService.CLOSING), prompt);
		assertFalse(prompt.contains(IP), prompt);
		assertFalse(prompt.contains(MAC), prompt);
		assertFalse(prompt.toLowerCase().contains(MAC.toLowerCase()), prompt);
	}

	@Test
	void unknownAnomalyIsNotFound() {
		when(anomalyRepository.findWithMeasurementById(anyLong())).thenReturn(Optional.empty());
		AnomalyExplanationService service = service(new FakeGenerator(true, () -> AI_TEXT));

		assertThrows(ResourceNotFoundException.class, () -> service.explain(999L));
	}

	@Test
	void systemPromptAsksForItalianShortAndCautiousAnswers() {
		String system = AnomalyExplanationService.SYSTEM_PROMPT;
		assertTrue(system.contains("italiano"));
		assertTrue(system.contains("massimo 3 frasi"));
		assertTrue(system.contains("Non suggerire di modificare soglie"));
	}

	private AnomalyExplanationService service(AiTextGenerator generator) {
		return new AnomalyExplanationService(anomalyRepository, measurementRepository,
				new RuleBasedExplanationService(), generator, Clock.fixed(NOW, ZoneOffset.UTC));
	}

	/** Generatore finto: registra il prompt ricevuto e risponde con il testo indicato. */
	private final class FakeGenerator implements AiTextGenerator {

		private final boolean enabled;
		private final Supplier<String> response;

		FakeGenerator(boolean enabled, Supplier<String> response) {
			this.enabled = enabled;
			this.response = response;
		}

		@Override
		public boolean isEnabled() {
			return enabled;
		}

		@Override
		public String model() {
			return MODEL;
		}

		@Override
		public Optional<String> generate(String systemPrompt, String userPrompt) {
			sentPrompt.set(userPrompt);
			return Optional.ofNullable(response.get());
		}
	}
}
