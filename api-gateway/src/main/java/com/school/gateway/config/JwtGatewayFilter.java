package com.school.gateway.config;

import com.school.gateway.exception.ErrorResponseWriter;
import com.school.gateway.security.JwtTokenValidator;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * Gateway-level JWT authentication, applied to every route.
 * <ul>
 *     <li>Public paths (login / register) and CORS pre-flight requests pass through untouched.</li>
 *     <li>Missing, malformed, tampered or expired tokens are rejected with 401 before reaching any service.</li>
 *     <li>Valid tokens are forwarded unchanged (each service re-validates them and applies role checks),
 *     plus informational X-Authenticated-User / X-Authenticated-Role headers.</li>
 * </ul>
 */
@Component
public class JwtGatewayFilter extends AbstractGatewayFilterFactory<JwtGatewayFilter.Config> {

    public static final String USER_HEADER = "X-Authenticated-User";
    public static final String ROLE_HEADER = "X-Authenticated-Role";

    private static final Logger log = LoggerFactory.getLogger(JwtGatewayFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";
    private static final Set<String> KNOWN_ROLES = Set.of("ADMIN", "FACULTY");

    private final JwtTokenValidator tokenValidator;
    private final List<String> publicPaths;

    public JwtGatewayFilter(JwtTokenValidator tokenValidator,
                            @Value("${gateway.security.public-paths:/api/auth/login,/api/auth/register}")
                            List<String> publicPaths) {
        super(Config.class);
        this.tokenValidator = tokenValidator;
        this.publicPaths = publicPaths.stream().map(String::trim).toList();
    }

    public boolean isPublic(String path) {
        String normalized = path.endsWith("/") && path.length() > 1 ? path.substring(0, path.length() - 1) : path;
        return publicPaths.contains(normalized);
    }

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            ServerHttpRequest request = exchange.getRequest();
            String path = request.getURI().getPath();

            if (HttpMethod.OPTIONS.equals(request.getMethod()) || isPublic(path)) {
                return chain.filter(exchange);
            }

            String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
            if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
                log.warn("Rejected {} {}: missing Bearer token", request.getMethod(), path);
                return ErrorResponseWriter.write(exchange, HttpStatus.UNAUTHORIZED,
                        "Missing JWT token. Send 'Authorization: Bearer <token>'");
            }

            String token = authHeader.substring(BEARER_PREFIX.length()).trim();
            Claims claims;
            try {
                claims = tokenValidator.validate(token);
            } catch (ExpiredJwtException e) {
                log.warn("Rejected {} {}: expired JWT", request.getMethod(), path);
                return ErrorResponseWriter.write(exchange, HttpStatus.UNAUTHORIZED, "JWT token has expired");
            } catch (JwtException | IllegalArgumentException e) {
                log.warn("Rejected {} {}: invalid JWT ({})", request.getMethod(), path, e.getClass().getSimpleName());
                return ErrorResponseWriter.write(exchange, HttpStatus.UNAUTHORIZED, "Invalid JWT token");
            }

            String role = claims.get("role", String.class);
            if (claims.getSubject() == null || role == null || !KNOWN_ROLES.contains(role)) {
                log.warn("Rejected {} {}: JWT without a valid subject/role", request.getMethod(), path);
                return ErrorResponseWriter.write(exchange, HttpStatus.UNAUTHORIZED,
                        "Invalid JWT token: missing username or role claim");
            }

            ServerHttpRequest mutated = request.mutate()
                    .headers(headers -> {
                        headers.remove(USER_HEADER);
                        headers.remove(ROLE_HEADER);
                        headers.add(USER_HEADER, claims.getSubject());
                        headers.add(ROLE_HEADER, role);
                    })
                    .build();
            log.debug("Authenticated {} ({}) -> {} {}", claims.getSubject(), role, request.getMethod(), path);
            return chain.filter(exchange.mutate().request(mutated).build());
        };
    }

    /** No per-route configuration is needed; the class exists for the filter-factory contract. */
    public static class Config {
    }
}
