package com.example.reactivecommerce.customer.domain;

public enum CustomerStatus {
    ACTIVE,
    /** Soft-deleted: kept because orders and payments reference the customer. */
    INACTIVE
}
