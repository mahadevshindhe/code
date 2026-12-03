package com.example.reactivecommerce.platform.error;

/** A request that is well-formed but violates a domain invariant (HTTP 422). */
public non-sealed class BusinessRuleException extends ApplicationException {

    public BusinessRuleException(String message) {
        super(ErrorCode.BUSINESS_RULE_VIOLATION, message, null, false);
    }
}
