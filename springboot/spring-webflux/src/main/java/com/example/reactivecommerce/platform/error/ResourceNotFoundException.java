package com.example.reactivecommerce.platform.error;

public non-sealed class ResourceNotFoundException extends ApplicationException {

    public ResourceNotFoundException(String resource, Object id) {
        super(ErrorCode.RESOURCE_NOT_FOUND, "%s '%s' was not found".formatted(resource, id), null, false);
    }
}
