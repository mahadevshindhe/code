package com.example.reactivecommerce.platform.web;

import java.util.List;
import java.util.UUID;

import org.springframework.web.reactive.function.server.ServerRequest;

import com.example.reactivecommerce.platform.error.RequestValidationException;
import com.example.reactivecommerce.platform.error.RequestValidationException.Violation;

/**
 * Type conversion for functional handlers. Annotated controllers get it free through
 * {@code @PathVariable UUID id}. Raw {@code UUID.fromString} or {@code Integer.valueOf} would
 * turn bad client input into a 500; these helpers turn it into a 400 VALIDATION_FAILED.
 */
public final class RequestParams {

    private RequestParams() {
    }

    public static UUID uuidPathVariable(ServerRequest request, String name) {
        try {
            return UUID.fromString(request.pathVariable(name));
        } catch (IllegalArgumentException e) {
            throw invalid(name, "must be a UUID");
        }
    }

    /** @return {@code null} when the parameter is absent */
    public static Integer intQueryParam(ServerRequest request, String name) {
        return request.queryParam(name).map(value -> {
            try {
                return Integer.valueOf(value);
            } catch (NumberFormatException e) {
                throw invalid(name, "must be an integer");
            }
        }).orElse(null);
    }

    public static RequestValidationException invalid(String field, String message) {
        return new RequestValidationException(List.of(new Violation(field, message)));
    }
}
