package com.example.reactivecommerce.platform.error;

import java.util.List;

/**
 * Input failed validation. Raised by functional handlers (which have no {@code @Valid}) and by
 * shared parameter parsing such as {@code PageQuery}. Annotated controllers get Spring's
 * {@code WebExchangeBindException} instead. The global handler renders both identically.
 */
public final class RequestValidationException extends ApplicationException {

    private final List<Violation> violations;

    public RequestValidationException(List<Violation> violations) {
        super(ErrorCode.VALIDATION_FAILED, "Request has %d invalid field(s)".formatted(violations.size()), null, false);
        this.violations = List.copyOf(violations);
    }

    public List<Violation> violations() {
        return violations;
    }

    /** One entry of the {@code errors} array of a VALIDATION_FAILED response. */
    public record Violation(String field, String message) {
    }
}
