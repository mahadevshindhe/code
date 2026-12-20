package com.example.orders.ordering;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

interface OrderRepository extends JpaRepository<Order, UUID> {

    /** The only lookup for customers: the owner is part of the query, so no caller can forget to check it (AD-7). */
    @EntityGraph(attributePaths = "lines")
    Optional<Order> findByIdAndCustomerId(UUID id, String customerId);
}
