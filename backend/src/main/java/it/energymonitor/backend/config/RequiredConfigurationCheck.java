package it.energymonitor.backend.config;

import java.util.List;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;

/**
 * Ferma l'avvio con un messaggio leggibile se manca una variabile obbligatoria,
 * invece di fallire più tardi con un errore di connessione al database.
 * Gira dopo l'import di config/&lt;profilo&gt;.env, quindi vede anche quei valori.
 */
public class RequiredConfigurationCheck
		implements ApplicationListener<ApplicationEnvironmentPreparedEvent>, Ordered {

	static final List<String> REQUIRED = List.of("POSTGRES_DB", "POSTGRES_USER", "POSTGRES_PASSWORD", "JWT_SECRET");

	@Override
	public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
		verify(event.getEnvironment());
	}

	static void verify(Environment environment) {
		List<String> missing = REQUIRED.stream()
				.filter(name -> {
					String value = environment.getProperty(name);
					return value == null || value.isBlank();
				})
				.toList();
		if (!missing.isEmpty()) {
			throw new IllegalStateException("Configurazione mancante: " + String.join(", ", missing)
					+ ". Impostare le variabili o il file config/<profilo>.env (vedi docs/configuration.md)");
		}
	}

	@Override
	public int getOrder() {
		return Ordered.LOWEST_PRECEDENCE;
	}
}
