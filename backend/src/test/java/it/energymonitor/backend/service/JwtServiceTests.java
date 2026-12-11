package it.energymonitor.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.security.WeakKeyException;
import it.energymonitor.backend.domain.RoleNames;
import org.junit.jupiter.api.Test;

class JwtServiceTests {

	private static final String SECRET = "segreto-solo-per-i-test-di-almeno-32-byte";
	private static final String OTHER_SECRET = "un-altro-segreto-per-i-test-di-almeno-32-byte";
	private static final long TTL_SECONDS = 3600;
	private static final long ALREADY_EXPIRED_TTL_SECONDS = -60;
	private static final String EMAIL = "utente@test.local";

	@Test
	void tokenCarriesEmailAndRole() {
		JwtService service = new JwtService(SECRET, TTL_SECONDS);

		Claims claims = service.parseAndValidate(service.CreateJWT(EMAIL, List.of(RoleNames.MANAGER))).getPayload();

		assertEquals(EMAIL, claims.getSubject());
		assertEquals(List.of(RoleNames.MANAGER), claims.get("roles", List.class));
	}

	@Test
	void rejectsExpiredToken() {
		String expired = new JwtService(SECRET, ALREADY_EXPIRED_TTL_SECONDS)
				.CreateJWT(EMAIL, List.of(RoleNames.OPERATOR));

		JwtService service = new JwtService(SECRET, TTL_SECONDS);

		assertThrows(ExpiredJwtException.class, () -> service.parseAndValidate(expired));
	}

	@Test
	void rejectsTokenSignedWithAnotherSecret() {
		String forged = new JwtService(OTHER_SECRET, TTL_SECONDS)
				.CreateJWT(EMAIL, List.of(RoleNames.ADMINISTRATOR));

		JwtService service = new JwtService(SECRET, TTL_SECONDS);

		assertThrows(JwtException.class, () -> service.parseAndValidate(forged));
	}

	@Test
	void rejectsMalformedToken() {
		JwtService service = new JwtService(SECRET, TTL_SECONDS);

		assertThrows(JwtException.class, () -> service.parseAndValidate("non-un-token"));
	}

	@Test
	void refusesSecretShorterThan32Bytes() {
		assertThrows(WeakKeyException.class, () -> new JwtService("troppo-corto", TTL_SECONDS));
	}
}
