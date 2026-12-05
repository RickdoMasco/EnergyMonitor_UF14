package it.energymonitor.backend.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Ruoli ammessi a chiamare un endpoint. Senza questa annotazione un endpoint sotto /api richiede
 * comunque un token valido, ma accetta qualsiasi ruolo.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface RequireRole {

	String[] value();
}
