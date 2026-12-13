package com.learning.neo4j.crm.service;

import com.learning.neo4j.crm.domain.Address;
import com.learning.neo4j.crm.domain.Customer;
import com.learning.neo4j.crm.dto.CustomerDtos.AddressDto;
import com.learning.neo4j.crm.dto.CustomerDtos.CustomerRequest;
import com.learning.neo4j.crm.exception.NotFoundException;
import com.learning.neo4j.crm.repository.CustomerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Pure unit tests: no Spring context, no database. */
@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    CustomerRepository repository;

    @InjectMocks
    CustomerService service;

    @Test
    void createMapsRequestToNodeWithAddress() {
        when(repository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));

        var response = service.create(new CustomerRequest("Alice", "alice@example.com",
                new AddressDto("1 Baker St", "London", "UK")));

        assertThat(response.name()).isEqualTo("Alice");
        assertThat(response.address().city()).isEqualTo("London");
    }

    @Test
    void getUnknownCustomerThrowsNotFound() {
        when(repository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get("missing"))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("missing");
    }

    @Test
    void updateChangesExistingAddressInPlace() {
        Address address = new Address("1 Baker St", "London", "UK");
        Customer customer = new Customer("Alice", "alice@example.com", address);
        when(repository.findById("c1")).thenReturn(Optional.of(customer));
        when(repository.save(customer)).thenReturn(customer);

        var response = service.update("c1", new CustomerRequest("Alice B", "alice.b@example.com",
                new AddressDto("2 Rue Cler", "Paris", "FR")));

        assertThat(response.name()).isEqualTo("Alice B");
        assertThat(customer.getAddress()).isSameAs(address);
        assertThat(address.getCity()).isEqualTo("Paris");
    }

    @Test
    void deleteUnknownCustomerDoesNotRunDelete() {
        when(repository.existsById("missing")).thenReturn(false);

        assertThatThrownBy(() -> service.delete("missing")).isInstanceOf(NotFoundException.class);
        verify(repository, never()).deleteWithAddress("missing");
    }
}
