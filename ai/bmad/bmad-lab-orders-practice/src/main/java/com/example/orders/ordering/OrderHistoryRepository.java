package com.example.orders.ordering;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface OrderHistoryRepository extends JpaRepository<OrderHistory, UUID> {
}
