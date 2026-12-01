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
 * Protegge tutte le route /api tranne il login e l'acquisizione misure: quest'ultima è chiamata
 * dai dispositivi, che non hanno un utente (vedi docs/architecture-v1.md, confine ②).
 */
@Configuration
@RequiredArgsConstructor
public class SecurityConfiguration implements WebMvcConfigurer {

	public static final String PROTECTED_PATHS = "/api/**";
	public static final String LOGIN_PATH = "/api/login";
	public static final String INGESTION_PATH = "/api/measurements";

	private final AuthInterceptor authInterceptor;

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(authInterceptor)
				.addPathPatterns(PROTECTED_PATHS)
				.excludePathPatterns(LOGIN_PATH, INGESTION_PATH);
	}

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}
}
