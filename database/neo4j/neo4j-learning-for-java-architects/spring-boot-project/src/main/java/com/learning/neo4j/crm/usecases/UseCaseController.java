package com.learning.neo4j.crm.usecases;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collection;
import java.util.Map;

@RestController
@RequestMapping("/api/use-cases")
@Tag(name = "Enterprise use cases", description = "Load use-cases/<name>/dataset.cypher first")
public class UseCaseController {

    private final UseCaseQueryService queries;

    public UseCaseController(UseCaseQueryService queries) {
        this.queries = queries;
    }

    @GetMapping("/fraud/rings")
    @Operation(summary = "People linked by shared devices, phones or bank accounts")
    public Collection<Map<String, Object>> fraudRings() {
        return queries.fraudRings();
    }

    @GetMapping("/iam/users/{userId}/permissions")
    @Operation(summary = "Effective permissions via nested groups and roles")
    public Collection<Map<String, Object>> permissions(@PathVariable String userId) {
        return queries.permissions(userId);
    }

    @GetMapping("/dependencies/{component}/impact")
    @Operation(summary = "Transitive dependants of a component (blast radius)")
    public Collection<Map<String, Object>> dependencyImpact(@PathVariable String component) {
        return queries.dependencyImpact(component);
    }

    @GetMapping("/knowledge/documents/{documentId}/related")
    @Operation(summary = "Documents sharing topics or entities")
    public Collection<Map<String, Object>> relatedDocuments(@PathVariable String documentId) {
        return queries.relatedDocuments(documentId);
    }

    @GetMapping("/supply-chain/suppliers/{supplierId}/impact")
    @Operation(summary = "Finished goods and warehouses affected by a supplier outage")
    public Collection<Map<String, Object>> supplierImpact(@PathVariable String supplierId) {
        return queries.supplierImpact(supplierId);
    }
}
