package it.energymonitor.backend.service;

/** Il corpo della richiesta cita una risorsa che non esiste (es. un edificio inesistente). */
public class UnknownReferenceException extends RuntimeException {

	public UnknownReferenceException(String message) {
		super(message);
	}
}
