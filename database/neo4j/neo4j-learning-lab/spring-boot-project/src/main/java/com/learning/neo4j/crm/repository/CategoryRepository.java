package com.learning.neo4j.crm.repository;

import com.learning.neo4j.crm.domain.Category;
import org.springframework.data.neo4j.repository.Neo4jRepository;

import java.util.Optional;

public interface CategoryRepository extends Neo4jRepository<Category, String> {

    Optional<Category> findByName(String name);
}
