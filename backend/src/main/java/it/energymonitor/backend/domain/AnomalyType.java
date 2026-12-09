package it.energymonitor.backend.domain;

/** Tipo di superamento che ha generato un'anomalia. */
public enum AnomalyType {
	/** Valore strettamente minore del minimo della soglia. */
	BELOW_MIN,
	/** Valore strettamente maggiore del massimo della soglia. */
	ABOVE_MAX
}
