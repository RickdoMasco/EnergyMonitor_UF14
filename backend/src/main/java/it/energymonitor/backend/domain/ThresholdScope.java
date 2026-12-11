package it.energymonitor.backend.domain;

/** Ambito a cui si applica una soglia. */
public enum ThresholdScope {
	/** Tutti i dispositivi. */
	ALL,
	/** I dispositivi assegnati a un edificio. */
	BUILDING,
	/** Un singolo dispositivo. */
	DEVICE
}
