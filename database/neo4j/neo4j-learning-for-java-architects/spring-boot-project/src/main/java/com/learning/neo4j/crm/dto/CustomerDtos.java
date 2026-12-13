package com.learning.neo4j.crm.dto;

import com.learning.neo4j.crm.domain.Address;
import com.learning.neo4j.crm.domain.Customer;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** Request/response records for the Customer and graph APIs. Entities never leave the service layer. */
public final class CustomerDtos {

    private CustomerDtos() {
    }

    public record AddressDto(@NotBlank String street, @NotBlank String city, @NotBlank String country) {
        static AddressDto from(Address a) {
            return a == null ? null : new AddressDto(a.getStreet(), a.getCity(), a.getCountry());
        }
    }

    public record CustomerRequest(@NotBlank String name, @NotBlank @Email String email, @Valid AddressDto address) {
    }

    public record CustomerResponse(String id, String name, String email, AddressDto address) {
        public static CustomerResponse from(Customer c) {
            return new CustomerResponse(c.getId(), c.getName(), c.getEmail(), AddressDto.from(c.getAddress()));
        }
    }

    /** A customer reached through FRIEND_OF, with the shortest hop distance. */
    public record NetworkMember(String id, String name, long distance) {
    }

    /** A product suggestion with a score (number of supporting signals). */
    public record Recommendation(String productId, String name, long score) {
    }
}
