package it.energymonitor.backend.domain;

/**
 * Nomi dei ruoli inseriti da data.sql. Corrispondenza con il dominio: Administrator =
 * Amministratore, Manager = Responsabile, Operator = Operatore energetico.
 */
public final class RoleNames {

	public static final String ADMINISTRATOR = "Administrator";
	public static final String MANAGER = "Manager";
	public static final String OPERATOR = "Operator";

	private RoleNames() {
	}
}
