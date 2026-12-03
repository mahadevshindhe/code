package com.example.reactivecommerce.platform.error;

/**
 * A partner system failed or timed out. Keeps the cause and stack trace, because these failures
 * are infrastructure problems someone has to diagnose.
 */
public non-sealed class ExternalServiceException extends ApplicationException {

    private final String service;

    public ExternalServiceException(String service, String message, Throwable cause) {
        this(ErrorCode.EXTERNAL_SERVICE_UNAVAILABLE, service, message, cause);
    }

    public ExternalServiceException(ErrorCode errorCode, String service, String message, Throwable cause) {
        super(errorCode, "%s: %s".formatted(service, message), cause, true);
        this.service = service;
    }

    public String service() {
        return service;
    }
}
