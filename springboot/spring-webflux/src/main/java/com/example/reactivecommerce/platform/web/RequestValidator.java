package com.example.reactivecommerce.platform.web;

import java.util.Comparator;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.example.reactivecommerce.platform.error.RequestValidationException;
import com.example.reactivecommerce.platform.error.RequestValidationException.Violation;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import reactor.core.publisher.Mono;

/**
 * Bean Validation for functional endpoints. Annotated controllers validate {@code @Valid} bodies
 * automatically; {@code ServerRequest.bodyToMono} does not. Handlers therefore compose this
 * explicitly: {@code request.bodyToMono(Dto.class).flatMap(validator::validate)}.
 *
 * <p>Validation is CPU-only work in memory (no I/O), so it is safe to run on the event loop.
 */
@Component
public class RequestValidator {

    private final Validator validator;

    public RequestValidator(Validator validator) {
        this.validator = validator;
    }

    public <T> Mono<T> validate(T body) {
        Set<ConstraintViolation<T>> violations = validator.validate(body);
        if (violations.isEmpty()) {
            return Mono.just(body);
        }
        return Mono.error(new RequestValidationException(violations.stream()
                .map(v -> new Violation(v.getPropertyPath().toString(), v.getMessage()))
                .sorted(Comparator.comparing(Violation::field))
                .toList()));
    }
}
