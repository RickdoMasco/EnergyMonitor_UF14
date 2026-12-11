package it.energymonitor.backend.service;

import it.energymonitor.backend.domain.AnomalyExplanation;
import it.energymonitor.backend.domain.AnomalyType;
import it.energymonitor.backend.persistence.entity.AnomalyEntity;
import it.energymonitor.backend.persistence.entity.MeasurementEntity;
import it.energymonitor.backend.persistence.repository.AnomalyRepository;
import it.energymonitor.backend.persistence.repository.MeasurementRepository;
import it.energymonitor.backend.service.RuleBasedExplanationService.AnomalyFacts;
import it.energymonitor.backend.service.RuleBasedExplanationService.RecentValue;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

/**
 * Spiegazione di un'anomalia per l'operatore. La spiegazione a regole è sempre disponibile; se
 * il servizio AI è configurato si prova a ottenere un testo generato, e per qualsiasi problema
 * (errore, timeout, rifiuto, testo vuoto) si torna alla spiegazione a regole. Non salva nulla e
 * non modifica misure, soglie o anomalie. Al servizio AI vanno solo dati derivati: grandezza,
 * valori, limite, istanti; mai IP, MAC, nomi o altri identificativi.
 *
 * <p>Non è transazionale di proposito: i dati sono letti prima della chiamata AI, così la
 * connessione al database non resta occupata durante l'attesa.
 *
 * <p>La spiegazione generata dall'AI viene tenuta in memoria per anomalia: i dati di
 * un'anomalia non cambiano, quindi richiederla di nuovo non rifà la chiamata (che è a
 * pagamento). La memoria si svuota oltre {@link #MAX_CACHED_EXPLANATIONS} voci e al riavvio.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnomalyExplanationService {

	public static final String SOURCE_RULES = "regole";
	public static final String SOURCE_AI = "ai";

	static final String SYSTEM_PROMPT = """
			Sei un supporto per l'operatore energetico di una piattaforma di monitoraggio dei consumi.
			Ricevi i dati di un superamento di soglia già rilevato dalle regole della piattaforma.
			Rispondi in italiano, in massimo 3 frasi, aiutando l'operatore a interpretare i dati.
			Usa solo i dati forniti: non inventare cause certe, al più indica ipotesi come tali.
			Non suggerire di modificare soglie, misure o altri dati.""";

	private static final int FIRST_PAGE = 0;
	static final int MAX_CACHED_EXPLANATIONS = 500;

	private final Map<Long, AnomalyExplanation> aiExplanations = new ConcurrentHashMap<>();

	private final AnomalyRepository anomalyRepository;
	private final MeasurementRepository measurementRepository;
	private final RuleBasedExplanationService ruleBased;
	private final AiTextGenerator aiTextGenerator;
	private final Clock clock;

	public AnomalyExplanation explain(Long anomalyId) {
		AnomalyExplanation cached = aiExplanations.get(anomalyId);
		if (cached != null) {
			return cached;
		}
		AnomalyEntity anomaly = anomalyRepository.findWithMeasurementById(anomalyId)
				.orElseThrow(() -> new ResourceNotFoundException("anomalia non trovata: " + anomalyId));
		AnomalyFacts facts = toFacts(anomaly);
		List<RecentValue> previous = findPrevious(anomaly);
		String rulesText = ruleBased.explain(facts, previous);

		Optional<String> aiText = generateWithAi(anomalyId, facts, previous, rulesText);
		if (aiText.isPresent()) {
			AnomalyExplanation explanation = new AnomalyExplanation(anomalyId, aiText.get(), SOURCE_AI,
					aiTextGenerator.model(), clock.instant());
			if (aiExplanations.size() >= MAX_CACHED_EXPLANATIONS) {
				aiExplanations.clear();
			}
			aiExplanations.put(anomalyId, explanation);
			return explanation;
		}
		return new AnomalyExplanation(anomalyId, rulesText, SOURCE_RULES, null, clock.instant());
	}

	private Optional<String> generateWithAi(Long anomalyId, AnomalyFacts facts,
			List<RecentValue> previous, String rulesText) {
		if (!aiTextGenerator.isEnabled()) {
			return Optional.empty();
		}
		try {
			Optional<String> text = aiTextGenerator.generate(SYSTEM_PROMPT,
					buildPrompt(facts, previous, rulesText))
					.map(String::trim)
					.filter(value -> !value.isEmpty());
			if (text.isEmpty()) {
				log.warn("spiegazione AI non disponibile per anomalia id={}: risposta vuota o rifiutata,"
						+ " uso la spiegazione a regole", anomalyId);
			}
			return text;
		} catch (RuntimeException e) {
			log.warn("spiegazione AI non disponibile per anomalia id={}: errore {}, uso la spiegazione"
					+ " a regole", anomalyId, e.getClass().getSimpleName());
			return Optional.empty();
		}
	}

	/** Messaggio per il servizio AI: solo dati derivati, nessun identificativo. */
	static String buildPrompt(AnomalyFacts facts, List<RecentValue> previous, String rulesText) {
		StringBuilder prompt = new StringBuilder()
				.append("Grandezza: ").append(facts.quantity()).append('\n')
				.append("Unità: ").append(facts.unit()).append('\n')
				.append("Valore misurato: ").append(facts.measuredValue()).append('\n')
				.append("Limite: ").append(facts.limitValue()).append('\n')
				.append("Tipo: ").append(typeLabel(facts.type())).append('\n')
				.append("Quando: ").append(facts.occurredAt()).append('\n')
				.append("Misure precedenti (dalla più vecchia):\n");
		if (previous.isEmpty()) {
			prompt.append("- nessuna\n");
		}
		previous.forEach(value -> prompt.append("- ").append(value.measuredAt()).append(": ")
				.append(value.value()).append('\n'));
		return prompt.append("Spiegazione a regole già calcolata: ").append(rulesText).toString();
	}

	private static String typeLabel(AnomalyType type) {
		return type == AnomalyType.ABOVE_MAX ? "sopra il massimo" : "sotto il minimo";
	}

	private static AnomalyFacts toFacts(AnomalyEntity anomaly) {
		return new AnomalyFacts(anomaly.getQuantity(), anomaly.getMeasuredValue(), anomaly.getUnit(),
				anomaly.getLimitValue(), anomaly.getType(), anomaly.getOccurredAt());
	}

	/** Misure precedenti dello stesso dispositivo e grandezza, in ordine cronologico. */
	private List<RecentValue> findPrevious(AnomalyEntity anomaly) {
		MeasurementEntity measurement = anomaly.getMeasurement();
		List<RecentValue> newestFirst = measurementRepository.findRecentUntil(
						measurement.getSimulator().getId(),
						anomaly.getQuantity(),
						anomaly.getOccurredAt(),
						measurement.getId(),
						PageRequest.of(FIRST_PAGE, RuleBasedExplanationService.RECENT_MEASUREMENTS))
				.stream()
				.map(previous -> new RecentValue(previous.getMeasuredAt(), previous.getValue()))
				.toList();
		List<RecentValue> chronological = new ArrayList<>(newestFirst);
		Collections.reverse(chronological);
		return chronological;
	}
}
