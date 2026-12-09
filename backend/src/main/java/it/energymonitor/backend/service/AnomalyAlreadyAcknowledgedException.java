package it.energymonitor.backend.service;

/**
 * Presa visione ripetuta su un'anomalia già presa in visione. Estende
 * {@link DuplicateResourceException} così l'API risponde 409 senza un gestore dedicato.
 */
public class AnomalyAlreadyAcknowledgedException extends DuplicateResourceException {

	public AnomalyAlreadyAcknowledgedException(String message) {
		super(message);
	}
}
