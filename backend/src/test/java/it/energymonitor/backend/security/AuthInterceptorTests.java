package it.energymonitor.backend.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import it.energymonitor.backend.domain.RoleNames;
import it.energymonitor.backend.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;

class AuthInterceptorTests {

	private static final String SECRET = "segreto-solo-per-i-test-di-almeno-32-byte";
	private static final long TTL_SECONDS = 3600;
	private static final long ALREADY_EXPIRED_TTL_SECONDS = -60;
	private static final String EMAIL = "utente@test.local";

	private final JwtService jwtService = new JwtService(SECRET, TTL_SECONDS);
	private final AuthInterceptor interceptor = new AuthInterceptor(jwtService);
	private final MockHttpServletResponse response = new MockHttpServletResponse();

	static class SampleEndpoints {

		public void anyAuthenticated() {
		}

		@RequireRole(RoleNames.ADMINISTRATOR)
		public void administratorOnly() {
		}

		@RequireRole({ RoleNames.MANAGER, RoleNames.ADMINISTRATOR })
		public void managerOrAdministrator() {
		}
	}

	@Test
	void rejectsRequestWithoutToken() throws Exception {
		assertStatus(HttpStatus.UNAUTHORIZED, new MockHttpServletRequest("GET", "/api/simulators"),
				"anyAuthenticated");
	}

	@Test
	void rejectsHeaderWithoutBearerScheme() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/simulators");
		request.addHeader(HttpHeaders.AUTHORIZATION, "Basic dXRlbnRlOnBhc3N3b3Jk");

		assertStatus(HttpStatus.UNAUTHORIZED, request, "anyAuthenticated");
	}

	@Test
	void rejectsTamperedToken() throws Exception {
		String token = jwtService.CreateJWT(EMAIL, List.of(RoleNames.ADMINISTRATOR));

		assertStatus(HttpStatus.UNAUTHORIZED, requestWithToken(token + "x"), "anyAuthenticated");
	}

	@Test
	void rejectsExpiredToken() throws Exception {
		String expired = new JwtService(SECRET, ALREADY_EXPIRED_TTL_SECONDS)
				.CreateJWT(EMAIL, List.of(RoleNames.ADMINISTRATOR));

		assertStatus(HttpStatus.UNAUTHORIZED, requestWithToken(expired), "anyAuthenticated");
	}

	@Test
	void acceptsAnyRoleWhenEndpointHasNoRoleRequirement() throws Exception {
		assertTrue(interceptor.preHandle(
				requestWithRole(RoleNames.OPERATOR), response, handler("anyAuthenticated")));
	}

	@Test
	void forbidsRoleNotListedOnEndpoint() throws Exception {
		assertStatus(HttpStatus.FORBIDDEN, requestWithRole(RoleNames.OPERATOR), "administratorOnly");
		assertStatus(HttpStatus.FORBIDDEN, requestWithRole(RoleNames.MANAGER), "administratorOnly");
	}

	@Test
	void acceptsRoleListedOnEndpoint() throws Exception {
		assertTrue(interceptor.preHandle(
				requestWithRole(RoleNames.ADMINISTRATOR), response, handler("administratorOnly")));
		assertTrue(interceptor.preHandle(
				requestWithRole(RoleNames.MANAGER), response, handler("managerOrAdministrator")));
	}

	@Test
	void letsCorsPreflightThrough() throws Exception {
		MockHttpServletRequest preflight = new MockHttpServletRequest("OPTIONS", "/api/simulators");

		assertTrue(interceptor.preHandle(preflight, response, handler("administratorOnly")));
	}

	@Test
	void letsUnauthenticatedMeasurementIngestionThrough() throws Exception {
		MockHttpServletRequest ingestion = new MockHttpServletRequest("POST", "/api/measurements");

		assertTrue(interceptor.preHandle(ingestion, response, handler("anyAuthenticated")));
	}

	@Test
	void rejectsUnauthenticatedMeasurementHistoryRead() throws Exception {
		assertStatus(HttpStatus.UNAUTHORIZED, new MockHttpServletRequest("GET", "/api/measurements"),
				"anyAuthenticated");
	}

	@Test
	void rejectsTokenWithoutRolesClaim() throws Exception {
		String tokenWithoutRoles = Jwts.builder()
				.subject(EMAIL)
				.signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
				.compact();

		assertStatus(HttpStatus.UNAUTHORIZED, requestWithToken(tokenWithoutRoles), "anyAuthenticated");
	}

	private void assertStatus(HttpStatus expected, MockHttpServletRequest request, String methodName)
			throws Exception {
		HandlerMethod handler = handler(methodName);
		ResponseStatusException exception = assertThrows(
				ResponseStatusException.class,
				() -> interceptor.preHandle(request, response, handler));
		assertEquals(expected, exception.getStatusCode());
	}

	private MockHttpServletRequest requestWithRole(String role) {
		return requestWithToken(jwtService.CreateJWT(EMAIL, List.of(role)));
	}

	private MockHttpServletRequest requestWithToken(String token) {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/simulators");
		request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		return request;
	}

	private HandlerMethod handler(String methodName) throws NoSuchMethodException {
		return new HandlerMethod(new SampleEndpoints(), SampleEndpoints.class.getMethod(methodName));
	}
}
