package com.learning.neo4j.crm.service;

import com.learning.neo4j.crm.domain.Category;
import com.learning.neo4j.crm.domain.Product;
import com.learning.neo4j.crm.dto.CustomerDtos.Recommendation;
import com.learning.neo4j.crm.dto.ProductDtos.ProductRequest;
import com.learning.neo4j.crm.dto.ProductDtos.ProductResponse;
import com.learning.neo4j.crm.exception.NotFoundException;
import com.learning.neo4j.crm.repository.CategoryRepository;
import com.learning.neo4j.crm.repository.ProductRepository;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@Transactional
public class ProductService {

    /** "Frequently bought together": products sharing an order with this product. */
    private static final String RELATED_QUERY = """
            MATCH (p:Product {id: $id})<-[:CONTAINS]-(o:Order)-[:CONTAINS]->(other:Product)
            WHERE other <> p
            RETURN other.id AS productId, other.name AS name, count(DISTINCT o) AS score
            ORDER BY score DESC, name
            LIMIT $limit
            """;

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final Neo4jClient neo4jClient;

    public ProductService(ProductRepository products, CategoryRepository categories, Neo4jClient neo4jClient) {
        this.products = products;
        this.categories = categories;
        this.neo4jClient = neo4jClient;
    }

    public ProductResponse create(ProductRequest request) {
        Category category = categories.findByName(request.category())
                .orElseGet(() -> categories.save(new Category(request.category())));
        return ProductResponse.from(products.save(
                new Product(request.sku(), request.name(), request.price(), category)));
    }

    @Transactional(readOnly = true)
    public ProductResponse get(String id) {
        return ProductResponse.from(products.findById(id).orElseThrow(() -> new NotFoundException("Product", id)));
    }

    @Transactional(readOnly = true)
    public List<Recommendation> related(String id, int limit) {
        if (!products.existsById(id)) {
            throw new NotFoundException("Product", id);
        }
        return neo4jClient.query(RELATED_QUERY)
                .bindAll(Map.of("id", id, "limit", limit))
                .fetchAs(Recommendation.class)
                .mappedBy((types, row) -> new Recommendation(
                        row.get("productId").asString(), row.get("name").asString(), row.get("score").asLong()))
                .all()
                .stream().toList();
    }
}
