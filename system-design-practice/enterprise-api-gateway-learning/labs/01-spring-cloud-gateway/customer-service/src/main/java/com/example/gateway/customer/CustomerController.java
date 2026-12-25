package com.example.gateway.customer;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/customers")
public class CustomerController {

    public record Customer(String id, String name, String email) {
    }

    private final Map<String, Customer> customers = Map.of(
            "c-1", new Customer("c-1", "Asha Rao", "asha@example.com"),
            "c-2", new Customer("c-2", "Ben Okoro", "ben@example.com"));

    @GetMapping("/{id}")
    Customer find(@PathVariable String id) {
        Customer customer = customers.get(id);
        if (customer == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found.");
        }
        return customer;
    }
}
