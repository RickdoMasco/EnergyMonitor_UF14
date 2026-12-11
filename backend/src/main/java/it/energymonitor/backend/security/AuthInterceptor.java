package it.energymonitor.backend.security;

import io.jsonwebtoken.JwtException;
import it.energymonitor.backend.service.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Verifica lato server identità e ruolo prima di ogni endpoint protetto: 401 senza token valido,
 * 403 se il ruolo del token non è tra quelli indicati da {@link RequireRole}.
 */
@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

	// Nome del claim scritto da JwtService.CreateJWT
	private static final String ROLES_CLAIM = "roles";
	private static final String BEARER_PREFIX = "Bearer ";
	private static final String MISSING_TOKEN_MESSAGE = "autenticazione richiesta";
	private static final String INVALID_TOKEN_MESSAGE = "token non valido o scaduto";
	private static final String FORBIDDEN_MESSAGE = "ruolo non autorizzato per questa operazione";
	private static final String INGESTION_PATH = "/api/measurements";

	private final JwtService jwtService;

	/*
	 * Intercettazione, prima che venga effettivamente passata all'endpoint, della richiesta che arriva dal client.
	 */
	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		
		if (!(handler instanceof HandlerMethod method) || HttpMethod.OPTIONS.matches(request.getMethod())) {
			return true;
		}

		if (isPublicIngestion(request)) {
			return true;
		}

		/*
		 * Controllo sulla presenza del prefisso del token nell'header
		 */
		String header = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (header == null || !header.startsWith(BEARER_PREFIX)) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, MISSING_TOKEN_MESSAGE);
		}

		
		List<String> roles = new ArrayList<String>() ;
		/**
		 * Estrarre i ruoli dal token e salvataggio in un array di String
		 */
		try { 
			//contiene il claim 'roles' del token inviato dal client
			roles =
					/**
					 * rimozione del prefisso presente nell'header e controllo della firma del token: 
					 * se la firma è valida viene restituito il token validato
					 */
					jwtService.parseAndValidate(header.substring(BEARER_PREFIX.length()).trim())

					/**
					 * ricerca del claim 'roles' all'interno del payload del token
					*/ 
					.getPayload() 
					.get(ROLES_CLAIM, List.class);
		} catch (JwtException | IllegalArgumentException exception) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, INVALID_TOKEN_MESSAGE);
		}
		if (roles == null || roles.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, INVALID_TOKEN_MESSAGE);
		}
		
		
		RequireRole required = method.getMethodAnnotation(RequireRole.class);
		
		/**
		 * Verifica della presenza del ruolo trovato dentro il claim 'roles': 
		 */
		if(required != null){ //Controllo che l'endpoint contenga l'annotazione per decidere il ruolo ammesso su quell'endpoint

    		List<String> allowed = Arrays.asList(required.value());
			/**
			 * Controllo che l'annotazione posta sull'endpoint attualmente controllato dall'interceptor corrisponda 
			 * con almeno uno dei ruoli contenuti nei claims del token JWT della richiesta che è arrivata 
			 */
			for (int j = 0; j < roles.size(); j++) {
				if (allowed.contains(roles.get(j))) {
					return true; 
				}
			}

			// il ciclo è finito senza trovare nessuna corrispondenza
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, FORBIDDEN_MESSAGE);
		}

		return true; // endpoint senza annotazione: basta il token valido

	}

	private boolean isPublicIngestion(HttpServletRequest request) {
		if (!HttpMethod.POST.matches(request.getMethod())) {
			return false;
		}
		String path = request.getRequestURI();
		String contextPath = request.getContextPath();
		if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
			path = path.substring(contextPath.length());
		}
		return INGESTION_PATH.equals(path);
	}
}

