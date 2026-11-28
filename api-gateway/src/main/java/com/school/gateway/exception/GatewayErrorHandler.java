package com.school.gateway.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.cloud.gateway.support.NotFoundException;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.ConnectException;
import java.util.concurrent.TimeoutException;

/**
 * Converts gateway-level failures into the common JSON error format:
 * <ul>
 *     <li>no route for the path                       -> 404</li>
 *     <li>no registered instance of the target service -> 503</li>
 *     <li>target instance refuses the connection       -> 503</li>
 *     <li>downstream response timeout                  -> 504</li>
 *     <li>anything else                                 -> 500 (no stack trace in the body)</li>
 * </ul>
 */
@Component
@Order(-2)
public class GatewayErrorHandler implements ErrorWebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GatewayErrorHandler.class);

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(ex);
        }
        String path = exchange.getRequest().getURI().getPath();

        if (ex instanceof NotFoundException) {
            log.error("No available instance for {}: {}", path, ex.getMessage());
            return ErrorResponseWriter.write(exchange, HttpStatus.SERVICE_UNAVAILABLE,
                    "The requested service is currently unavailable. Please try again later.");
        }
        if (ex instanceof ResponseStatusException rse) {
            HttpStatus status = HttpStatus.resolve(rse.getStatusCode().value());
            if (status == null) {
                status = HttpStatus.INTERNAL_SERVER_ERROR;
            }
            String message = switch (status) {
                case NOT_FOUND -> "No route found for " + path;
                case GATEWAY_TIMEOUT -> "The downstream service did not respond in time";
                case SERVICE_UNAVAILABLE -> "The requested service is currently unavailable. Please try again later.";
                default -> rse.getReason() != null ? rse.getReason() : status.getReasonPhrase();
            };
            return ErrorResponseWriter.write(exchange, status, message);
        }
        if (hasCause(ex, ConnectException.class)) {
            log.error("Connection to downstream service failed for {}: {}", path, ex.getMessage());
            return ErrorResponseWriter.write(exchange, HttpStatus.SERVICE_UNAVAILABLE,
                    "The requested service is currently unavailable. Please try again later.");
        }
        if (hasCause(ex, TimeoutException.class)) {
            return ErrorResponseWriter.write(exchange, HttpStatus.GATEWAY_TIMEOUT,
                    "The downstream service did not respond in time");
        }

        log.error("Unexpected gateway error for {}", path, ex);
        return ErrorResponseWriter.write(exchange, HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred in the API Gateway");
    }

    private static boolean hasCause(Throwable ex, Class<? extends Throwable> type) {
        Throwable current = ex;
        while (current != null) {
            if (type.isInstance(current)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
