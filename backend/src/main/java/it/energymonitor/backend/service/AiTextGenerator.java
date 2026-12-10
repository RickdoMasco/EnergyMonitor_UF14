package it.energymonitor.backend.service;

import java.util.Optional;

/**
 * Generatore di testo con un servizio AI esterno, isolato dietro un'interfaccia così i test
 * usano un'implementazione finta senza rete.
 */
public interface AiTextGenerator {

	/** Vero se il servizio è configurato (chiave presente). */
	boolean isEnabled();

	/** Nome del modello usato. */
	String model();

	/**
	 * Testo generato a partire dalle istruzioni di sistema e dal messaggio; vuoto se il servizio
	 * rifiuta o non produce testo. Può lanciare eccezioni (rete, timeout, errori del servizio).
	 */
	Optional<String> generate(String systemPrompt, String userPrompt);
}
