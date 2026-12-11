package it.energymonitor.backend.domain;

/** Raggiungibilità di una sorgente dati (dispositivo), distinta dallo stato della piattaforma. */
public enum SourceStatus {
	/** Ultimo contatto entro la soglia configurata. */
	ONLINE,
	/** Ultimo contatto più vecchio della soglia configurata. */
	OFFLINE,
	/** Il dispositivo non ha mai contattato il backend. */
	NEVER_SEEN,
	/** Dispositivo disattivato (functioning=false): l'assenza di dati è attesa. */
	DISABLED
}
