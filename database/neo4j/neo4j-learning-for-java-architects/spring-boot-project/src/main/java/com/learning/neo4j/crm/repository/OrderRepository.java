package com.learning.neo4j.crm.repository;

import com.learning.neo4j.crm.domain.Order;
import org.springframework.data.neo4j.repository.Neo4jRepository;

public interface OrderRepository extends Neo4jRepository<Order, String> {
}
