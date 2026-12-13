package com.learning.neo4j.crm.service;

import com.learning.neo4j.crm.domain.Address;
import com.learning.neo4j.crm.domain.Customer;
import com.learning.neo4j.crm.dto.CustomerDtos.AddressDto;
import com.learning.neo4j.crm.dto.CustomerDtos.CustomerRequest;
import com.learning.neo4j.crm.dto.CustomerDtos.CustomerResponse;
import com.learning.neo4j.crm.exception.NotFoundException;
import com.learning.neo4j.crm.repository.CustomerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** CRUD use cases. Each public method is one Neo4j transaction. */
@Service
@Transactional
public class CustomerService {

    private static final Logger log = LoggerFactory.getLogger(CustomerService.class);

    private final CustomerRepository customers;

    public CustomerService(CustomerRepository customers) {
        this.customers = customers;
    }

    public CustomerResponse create(CustomerRequest request) {
        Customer saved = customers.save(new Customer(request.name(), request.email(), toAddress(request.address())));
        log.info("Created customer {}", saved.getId());
        return CustomerResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public CustomerResponse get(String id) {
        return CustomerResponse.from(load(id));
    }

    @Transactional(readOnly = true)
    public List<CustomerResponse> list(int page, int size) {
        return customers.findAll(PageRequest.of(page, size, Sort.by("name"))).stream()
                .map(CustomerResponse::from)
                .toList();
    }

    public CustomerResponse update(String id, CustomerRequest request) {
        Customer customer = load(id);
        customer.rename(request.name(), request.email());
        AddressDto a = request.address();
        if (a == null) {
            customer.moveTo(null);
        } else if (customer.getAddress() == null) {
            customer.moveTo(toAddress(a));
        } else {
            customer.getAddress().update(a.street(), a.city(), a.country());
        }
        return CustomerResponse.from(customers.save(customer));
    }

    public void delete(String id) {
        if (!customers.existsById(id)) {
            throw new NotFoundException("Customer", id);
        }
        customers.deleteWithAddress(id);
        log.info("Deleted customer {}", id);
    }

    Customer load(String id) {
        return customers.findById(id).orElseThrow(() -> new NotFoundException("Customer", id));
    }

    private static Address toAddress(AddressDto a) {
        return a == null ? null : new Address(a.street(), a.city(), a.country());
    }
}
