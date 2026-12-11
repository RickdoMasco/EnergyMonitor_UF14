package it.energymonitor.backend.config;

import it.energymonitor.backend.security.AuthInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Protegge tutte le route /api tranne il login e l'acquisizione misure (solo POST /api/measurements,
 * esentata in {@link AuthInterceptor} così la lettura della cronologia resta protetta): quest'ultima è
 * chiamata dai dispositivi, che non hanno un utente (vedi docs/architecture-v1.md, confine ②).
 */
@Configuration
@RequiredArgsConstructor
public class SecurityConfiguration implements WebMvcConfigurer {

	/**
	 * Definizione dei path (da proteggere e non)
	 */
	public static final String PROTECTED_PATHS = "/api/**";
	public static final String LOGIN_PATH = "/api/login";

	/**
	 * Injection dell'interceptor creato precedentemente (in \security\AuthInterceptor.java)
	 */
	private final AuthInterceptor authInterceptor;

	/**	
	 * Metodo che aggiunge l'interceptor custom (security\AuthInterceptor.java) alla lista di interceptor che Spring può utilizzare
	 * (ovvero che potranno essere poi utilizzati in \api\backendController.java per verificare le richieste che arrivano ai vari endpoint)
	 */
	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry
			.addInterceptor(authInterceptor) //aggiunta del interceptor alla lista di interceptor "noti"
				.addPathPatterns(PROTECTED_PATHS) //specifica di quali path deve proteggere l'interceptor appena aggiunti
				.excludePathPatterns(LOGIN_PATH); //specifica di quali path l'interceptor non deve controllare: solo il login, l'ingestione POST è esentata nell'interceptor
	}

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}
}
