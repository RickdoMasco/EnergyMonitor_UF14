package it.energymonitor.backend.domain;

import java.time.Instant;

/**
 * Breve spiegazione testuale di un'anomalia, di supporto all'operatore. Non viene salvata e non
 * modifica misure, soglie o anomalie. {@code source} vale {@code "regole"} o {@code "ai"};
 * {@code model} è il modello usato se la fonte è l'AI, altrimenti nullo.
 */
public record AnomalyExplanation(
		Long anomalyId,
		String text,
		String source,
		String model,
		Instant generatedAt) {
}
