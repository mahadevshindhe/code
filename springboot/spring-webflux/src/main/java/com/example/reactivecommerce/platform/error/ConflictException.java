package com.example.reactivecommerce.platform.error;

/** The request conflicts with current state: duplicate key, stale version, illegal state transition (HTTP 409). */
public non-sealed class ConflictException extends ApplicationException {

    public ConflictException(String message) {
        super(ErrorCode.CONFLICT, message, null, false);
    }

    public ConflictException(String message, Throwable cause) {
        super(ErrorCode.CONFLICT, message, cause, false);
    }
}
