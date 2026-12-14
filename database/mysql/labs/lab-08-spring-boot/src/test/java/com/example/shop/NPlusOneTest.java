package com.example.shop;

import com.example.shop.domain.OrderStatus;
import com.example.shop.domain.PurchaseOrder;
import com.example.shop.repo.OrderRepository;
import com.example.shop.service.OrderService;
import org.hibernate.LazyInitializationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

/** Topics 55, 94, 95: lazy loading, the N+1 problem and how to fetch per use case. */
class NPlusOneTest extends AbstractMySqlIT {

    static final int CUSTOMERS = 10;

    @Autowired OrderRepository orders;
    @Autowired OrderService orderService;

    @BeforeEach
    void seed() {
        long productId = newProduct("NPLUS1", "3.00", 1000).getId();
        for (int i = 0; i < CUSTOMERS; i++) {
            orderService.placeOrder(newCustomer("n" + i + "@example.com").getId(), productId, 1);
        }
    }

    @Test
    void lazyAssociationsInALoopCost1PlusNQueries() {
        long statements = countStatements(() -> tx.executeWithoutResult(s -> {
            for (PurchaseOrder o : orders.findByStatus(OrderStatus.NEW)) {   // 1 query
                o.getCustomer().getEmail();                                  // +1 per order (customer proxy)
                o.getItems().size();                                         // +1 per order (items collection)
            }
        }));
        System.out.println("lazy loop statements: " + statements);
        assertThat(statements).isEqualTo(1 + CUSTOMERS + CUSTOMERS);
    }

    @Test
    void entityGraphFetchesEverythingInOneQuery() {
        long statements = countStatements(() -> tx.executeWithoutResult(s -> {
            for (PurchaseOrder o : orders.findWithCustomerAndItemsByStatus(OrderStatus.NEW)) {
                o.getCustomer().getEmail();
                o.getItems().size();
            }
        }));
        assertThat(statements).isEqualTo(1);
    }

    @Test
    void lazyAccessOutsideTheTransactionFails() {
        // open-in-view is off: entities are detached once the service/transaction returns
        List<PurchaseOrder> detached = tx.execute(s -> orders.findByStatus(OrderStatus.NEW));
        assertThatThrownBy(() -> detached.getFirst().getItems().size())
                .isInstanceOf(LazyInitializationException.class);
    }
}
