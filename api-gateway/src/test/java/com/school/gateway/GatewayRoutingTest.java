package com.school.gateway;

import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Gateway routing and JWT filter tests.
 * <p>
 * An echo stub is registered as AUTH-SERVICE, STUDENT-SERVICE and RESULT-SERVICE in the discovery client;
 * ATTENDANCE-SERVICE is deliberately NOT registered so the "service unavailable" path can be tested.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class GatewayRoutingTest {

    private static final HttpServer ECHO_STUB = startEchoStub();

    @Autowired
    private WebTestClient client;

    @Autowired
    private RouteLocator routeLocator;

    @Value("${jwt.secret}")
    private String jwtSecret;

    private static HttpServer startEchoStub() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                try (InputStream in = exchange.getRequestBody()) {
                    in.readAllBytes();
                }
                String auth = exchange.getRequestHeaders().getFirst("Authorization");
                String role = exchange.getRequestHeaders().getFirst("X-Authenticated-Role");
                String body = "{\"path\":\"" + exchange.getRequestURI().getPath() + "\","
                        + "\"authorization\":\"" + (auth == null ? "" : auth) + "\","
                        + "\"role\":\"" + (role == null ? "" : role) + "\"}";
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void registerDownstreamInstances(DynamicPropertyRegistry registry) {
        String uri = "http://localhost:" + ECHO_STUB.getAddress().getPort();
        for (String service : List.of("AUTH-SERVICE", "STUDENT-SERVICE", "RESULT-SERVICE",
                "auth-service", "student-service", "result-service")) {
            registry.add("spring.cloud.discovery.client.simple.instances[" + service + "][0].uri", () -> uri);
        }
    }

    @AfterAll
    static void stopStub() {
        ECHO_STUB.stop(0);
    }

    private String token(String role, long validForMillis) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .subject("gateway.tester")
                .claim("role", role)
                .issuedAt(new Date(now - 120_000))
                .expiration(new Date(now + validForMillis))
                .signWith(new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"), Jwts.SIG.HS256)
                .compact();
    }

    private String validToken(String role) {
        return token(role, 3_600_000);
    }

    // ------------------------------------------------------------------ route definitions

    @Test
    void allPublicApiRoutesPointToLoadBalancedServices() {
        List<Route> routes = routeLocator.getRoutes().collectList().block();
        assertThat(routes).isNotNull();
        Map<String, String> uriById = routes.stream()
                .collect(Collectors.toMap(Route::getId, r -> r.getUri().toString()));

        assertThat(uriById)
                .containsEntry("auth-service", "lb://AUTH-SERVICE")
                .containsEntry("student-service", "lb://STUDENT-SERVICE")
                .containsEntry("attendance-service", "lb://ATTENDANCE-SERVICE")
                .containsEntry("result-service", "lb://RESULT-SERVICE")
                .containsEntry("dashboard", "lb://RESULT-SERVICE");
    }

    // ------------------------------------------------------------------ JWT filter

    @Test
    void protectedRouteWithoutTokenReturns401() {
        client.get().uri("/api/students").exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.status").isEqualTo(401)
                .jsonPath("$.message").isEqualTo("Missing JWT token. Send 'Authorization: Bearer <token>'");
    }

    @Test
    void malformedTokenReturns401() {
        client.get().uri("/api/students")
                .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.token.value")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.message").isEqualTo("Invalid JWT token");
    }

    @Test
    void tokenSignedWithAnotherSecretReturns401() {
        String forged = Jwts.builder().subject("hacker").claim("role", "ADMIN")
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(new SecretKeySpec("Some-Other-Secret-That-Is-Definitely-32-Bytes+".getBytes(
                        StandardCharsets.UTF_8), "HmacSHA256"), Jwts.SIG.HS256)
                .compact();

        client.get().uri("/api/results")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + forged)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.message").isEqualTo("Invalid JWT token");
    }

    @Test
    void expiredTokenReturns401() {
        client.get().uri("/api/students")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("ADMIN", -60_000))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.message").isEqualTo("JWT token has expired");
    }

    @Test
    void tokenWithUnknownRoleReturns401() {
        client.get().uri("/api/students")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + validToken("STUDENT"))
                .exchange()
                .expectStatus().isUnauthorized();
    }

    // ------------------------------------------------------------------ routing

    @Test
    void validTokenIsForwardedToStudentServiceWithSamePath() {
        String token = validToken("ADMIN");

        client.get().uri("/api/students/roll/21CS001")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.path").isEqualTo("/api/students/roll/21CS001")
                .jsonPath("$.authorization").isEqualTo("Bearer " + token)
                .jsonPath("$.role").isEqualTo("ADMIN");
    }

    @Test
    void dashboardAndResultsAreRoutedToResultService() {
        String token = validToken("FACULTY");

        client.get().uri("/api/dashboard/student/21CS001")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.path").isEqualTo("/api/dashboard/student/21CS001");

        client.get().uri("/api/results/semester/3")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.path").isEqualTo("/api/results/semester/3");
    }

    @Test
    void spoofedIdentityHeadersAreOverwritten() {
        client.get().uri("/api/students")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + validToken("FACULTY"))
                .header("X-Authenticated-Role", "ADMIN")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.role").isEqualTo("FACULTY");
    }

    @Test
    void loginAndRegisterArePublic() {
        client.post().uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"username\":\"admin\",\"password\":\"Admin@123\"}")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.path").isEqualTo("/api/auth/login");

        client.post().uri("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void otherAuthEndpointsRequireToken() {
        client.get().uri("/api/auth/users").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void unavailableServiceReturns503() {
        client.get().uri("/api/attendance")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + validToken("ADMIN"))
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectBody()
                .jsonPath("$.status").isEqualTo(503)
                .jsonPath("$.message").isEqualTo("The requested service is currently unavailable. Please try again later.");
    }

    @Test
    void unknownRouteReturns404() {
        client.get().uri("/api/unknown")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + validToken("ADMIN"))
                .exchange()
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.status").isEqualTo(404);
    }

    @Test
    void corsPreflightIsAnsweredWithoutToken() {
        client.options().uri("/api/students")
                .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().exists(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
    }
}
