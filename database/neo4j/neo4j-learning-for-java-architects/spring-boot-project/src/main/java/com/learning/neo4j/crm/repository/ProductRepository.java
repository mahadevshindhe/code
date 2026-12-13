package com.learning.neo4j.crm.repository;

import com.learning.neo4j.crm.domain.Product;
import org.springframework.data.neo4j.repository.Neo4jRepository;

public interface ProductRepository extends Neo4jRepository<Product, String> {
}
