package com.example.reactivecommerce.platform.error;

/**
 * Root of all exceptions the application raises on purpose.
 *
 * <p>The hierarchy is sealed, so the global handler's {@code switch} covers every category and the
 * compiler checks it. The four permitted subclasses are {@code non-sealed}, so each bounded
 * context can define its own specific exceptions, such as {@code InsufficientStockException}.
 *
 * <p>Expected business outcomes (not found, rule violated) skip stack-trace capture: in a reactive
 * pipeline the trace shows scheduler internals, not the cause, and building it costs time on the
 * event loop. Infrastructure failures keep their trace and cause.
 */
public abstract sealed class ApplicationException extends RuntimeException
        permits ResourceNotFoundException, BusinessRuleException, ConflictException, ExternalServiceException,
                RequestValidationException, RateLimitedException {

    private final ErrorCode errorCode;

    protected ApplicationException(ErrorCode errorCode, String message, Throwable cause, boolean captureStackTrace) {
        super(message, cause, false, captureStackTrace);
        this.errorCode = errorCode;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }
}
