package com.school.attendance.exception;

/**
 * A downstream service (e.g. Student Service) is down, unreachable, timed out or returned an
 * unexpected response. Mapped to HTTP 503.
 */
public class ServiceUnavailableException extends RuntimeException {

    public ServiceUnavailableException(String message) {
        super(message);
    }

    public ServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
