package com.learning.neo4j.crm.service;

import com.learning.neo4j.crm.exception.NotFoundException;
import com.learning.neo4j.crm.repository.CustomerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.neo4j.core.Neo4jClient;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerGraphServiceTest {

    @Mock
    CustomerRepository repository;

    @Mock
    Neo4jClient neo4jClient;

    @InjectMocks
    CustomerGraphService service;

    /** depth is formatted into Cypher, so it must be rejected before any query is built. */
    @ParameterizedTest
    @ValueSource(ints = {0, -1, CustomerGraphService.MAX_DEPTH + 1})
    void networkRejectsDepthOutsideBounds(int depth) {
        assertThatThrownBy(() -> service.network("c1", depth)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(neo4jClient);
    }

    @Test
    void cannotBefriendSelf() {
        assertThatThrownBy(() -> service.addFriend("c1", "c1")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void addFriendReportsTheMissingCustomer() {
        when(repository.linkFriends("c1", "nope")).thenReturn(0L);
        when(repository.existsById("c1")).thenReturn(true);

        assertThatThrownBy(() -> service.addFriend("c1", "nope"))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("nope");
    }
}
