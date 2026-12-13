package com.learning.neo4j.crm.web;

import com.learning.neo4j.crm.dto.CustomerDtos.Recommendation;
import com.learning.neo4j.crm.dto.ProductDtos.OrderRequest;
import com.learning.neo4j.crm.dto.ProductDtos.OrderResponse;
import com.learning.neo4j.crm.dto.ProductDtos.ProductRequest;
import com.learning.neo4j.crm.dto.ProductDtos.ProductResponse;
import com.learning.neo4j.crm.service.OrderService;
import com.learning.neo4j.crm.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "Products & Orders")
public class ProductController {

    private final ProductService productService;
    private final OrderService orderService;

    public ProductController(ProductService productService, OrderService orderService) {
        this.productService = productService;
        this.orderService = orderService;
    }

    @PostMapping("/api/products")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a product; the category is created on first use")
    public ProductResponse create(@Valid @RequestBody ProductRequest request) {
        return productService.create(request);
    }

    @GetMapping("/api/products/{id}")
    public ProductResponse get(@PathVariable String id) {
        return productService.get(id);
    }

    @GetMapping("/api/products/{id}/related")
    @Operation(summary = "Frequently bought together")
    public List<Recommendation> related(@PathVariable String id,
                                        @RequestParam(defaultValue = "5") @Min(1) @Max(50) int limit) {
        return productService.related(id, limit);
    }

    @PostMapping("/api/orders")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Place an order: (Customer)-[:PLACED]->(Order)-[:CONTAINS]->(Product), in one transaction")
    public OrderResponse placeOrder(@Valid @RequestBody OrderRequest request) {
        return orderService.place(request);
    }

    @GetMapping("/api/orders/{id}")
    public OrderResponse getOrder(@PathVariable String id) {
        return orderService.get(id);
    }
}
