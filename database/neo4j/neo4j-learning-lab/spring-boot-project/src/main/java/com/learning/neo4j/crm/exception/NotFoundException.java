package com.learning.neo4j.crm.exception;

public class NotFoundException extends RuntimeException {

    public NotFoundException(String type, String id) {
        super(type + " not found: " + id);
    }
}
