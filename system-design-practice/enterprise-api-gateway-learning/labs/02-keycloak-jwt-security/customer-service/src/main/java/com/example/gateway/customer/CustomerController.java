package com.example.gateway.customer;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class CustomerController {

    /** subject is the "sub" claim of the owner. It matches the user IDs fixed in the realm file. */
    public record Customer(String id, String subject, String name) {
    }

    private final Map<String, Customer> customers = new ConcurrentHashMap<>(Map.of(
            "c-1", new Customer("c-1", "11111111-1111-4111-8111-111111111111", "Alice"),
            "c-2", new Customer("c-2", "22222222-2222-4222-8222-222222222222", "Bob"),
            "c-3", new Customer("c-3", "33333333-3333-4333-8333-333333333333", "Carol")));

    @GetMapping("/public/info")
    Map<String, String> info() {
        return Map.of("name", "Meridian Pay customer API", "version", "1");
    }

    @GetMapping("/customers")
    Collection<Customer> all() {
        return customers.values();
    }

    @GetMapping("/customers/me")
    Customer me(Authentication user) {
        return customers.values().stream()
                .filter(customer -> isOwner(customer, user))
                .findFirst().orElseThrow(CustomerController::notFound);
    }

    @GetMapping("/customers/{id}")
    Customer find(@PathVariable String id, Authentication user) {
        Customer customer = customers.get(id);
        // The same answer for "missing" and "not yours", so that existence is not disclosed.
        if (customer == null || !(isOwner(customer, user) || isAdmin(user))) {
            throw notFound();
        }
        return customer;
    }

    @DeleteMapping("/customers/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String id) {
        if (customers.remove(id) == null) {
            throw notFound();
        }
    }

    private static boolean isOwner(Customer customer, Authentication user) {
        return customer.subject().equals(user.getName());
    }

    private static boolean isAdmin(Authentication user) {
        return user.getAuthorities().stream().anyMatch(authority -> "ROLE_admin".equals(authority.getAuthority()));
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found.");
    }
}
