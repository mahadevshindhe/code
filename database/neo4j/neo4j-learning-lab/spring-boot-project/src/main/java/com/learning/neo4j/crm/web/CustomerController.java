package com.learning.neo4j.crm.web;

import com.learning.neo4j.crm.dto.CustomerDtos.CustomerRequest;
import com.learning.neo4j.crm.dto.CustomerDtos.CustomerResponse;
import com.learning.neo4j.crm.dto.CustomerDtos.NetworkMember;
import com.learning.neo4j.crm.dto.CustomerDtos.Recommendation;
import com.learning.neo4j.crm.service.CustomerGraphService;
import com.learning.neo4j.crm.service.CustomerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@RestController
@RequestMapping("/api/customers")
@Tag(name = "Customers", description = "Customer CRUD and social-graph traversals")
public class CustomerController {

    private final CustomerService customerService;
    private final CustomerGraphService graphService;

    public CustomerController(CustomerService customerService, CustomerGraphService graphService) {
        this.customerService = customerService;
        this.graphService = graphService;
    }

    @PostMapping
    @Operation(summary = "Create a customer (and its LIVES_AT address)")
    public ResponseEntity<CustomerResponse> create(@Valid @RequestBody CustomerRequest request) {
        CustomerResponse created = customerService.create(request);
        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/{id}")
    public CustomerResponse get(@PathVariable String id) {
        return customerService.get(id);
    }

    @GetMapping
    public List<CustomerResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
                                       @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return customerService.list(page, size);
    }

    @PutMapping("/{id}")
    public CustomerResponse update(@PathVariable String id, @Valid @RequestBody CustomerRequest request) {
        return customerService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        customerService.delete(id);
    }

    // ---- graph APIs -------------------------------------------------------

    @GetMapping("/{id}/friends")
    @Operation(summary = "Direct FRIEND_OF neighbours")
    public List<CustomerResponse> friends(@PathVariable String id) {
        return graphService.friends(id);
    }

    @PutMapping("/{id}/friends/{friendId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Create a FRIEND_OF relationship (idempotent)")
    public void addFriend(@PathVariable String id, @PathVariable String friendId) {
        graphService.addFriend(id, friendId);
    }

    @GetMapping("/{id}/network")
    @Operation(summary = "Friends up to N hops away with their shortest distance")
    public List<NetworkMember> network(@PathVariable String id,
                                       @RequestParam(defaultValue = "2") int depth) {
        return graphService.network(id, depth);
    }

    @GetMapping("/{id}/recommendations")
    @Operation(summary = "Products bought by customers with similar purchases")
    public List<Recommendation> recommendations(@PathVariable String id,
                                                @RequestParam(defaultValue = "5") @Min(1) @Max(50) int limit) {
        return graphService.recommendations(id, limit);
    }

    @GetMapping("/{id}/common-friends")
    @Operation(summary = "Friends shared with another customer")
    public List<CustomerResponse> commonFriends(@PathVariable String id, @RequestParam String otherId) {
        return graphService.commonFriends(id, otherId);
    }
}
