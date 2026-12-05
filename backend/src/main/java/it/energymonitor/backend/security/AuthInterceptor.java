package it.energymonitor.backend.security;

import io.jsonwebtoken.JwtException;
import it.energymonitor.backend.service.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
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
	private static final String ROLE_CLAIM = "role";
	private static final String BEARER_PREFIX = "Bearer ";
	private static final String MISSING_TOKEN_MESSAGE = "autenticazione richiesta";
	private static final String INVALID_TOKEN_MESSAGE = "token non valido o scaduto";
	private static final String FORBIDDEN_MESSAGE = "ruolo non autorizzato per questa operazione";

	private final JwtService jwtService;

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		if (!(handler instanceof HandlerMethod method)
				|| HttpMethod.OPTIONS.matches(request.getMethod())) {
			return true;
		}

		String header = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (header == null || !header.startsWith(BEARER_PREFIX)) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, MISSING_TOKEN_MESSAGE);
		}

		String role;
		try {
			role = jwtService.parseAndValidate(header.substring(BEARER_PREFIX.length()).trim())
					.getPayload()
					.get(ROLE_CLAIM, String.class);
		} catch (JwtException | IllegalArgumentException exception) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, INVALID_TOKEN_MESSAGE);
		}
		if (role == null) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, INVALID_TOKEN_MESSAGE);
		}

		RequireRole required = method.getMethodAnnotation(RequireRole.class);
		if (required != null && !Arrays.asList(required.value()).contains(role)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, FORBIDDEN_MESSAGE);
		}
		return true;
	}
}
