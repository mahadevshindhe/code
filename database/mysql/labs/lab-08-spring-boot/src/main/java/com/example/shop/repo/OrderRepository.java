package com.example.shop.repo;

import com.example.shop.domain.OrderStatus;
import com.example.shop.domain.PurchaseOrder;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public interface OrderRepository extends JpaRepository<PurchaseOrder, Long> {

    List<PurchaseOrder> findByStatus(OrderStatus status);                      // lazy associations -> N+1 risk

    @EntityGraph(attributePaths = {"customer", "items"})                      // topic 55/95: fetch per use case
    @Query("select o from PurchaseOrder o where o.status = :status")
    List<PurchaseOrder> findWithCustomerAndItemsByStatus(@Param("status") OrderStatus status);

    record OrderSummary(Long id, BigDecimal total, OrderStatus status) {}    // topic 92: DTO projection

    List<OrderSummary> findByCustomerIdOrderById(Long customerId);

    @Modifying(clearAutomatically = true)                                    // bulk JPQL bypasses the persistence context
    @Query("update PurchaseOrder o set o.status = :to where o.status = :from and o.createdAt < :cutoff")
    int bulkTransition(@Param("from") OrderStatus from, @Param("to") OrderStatus to, @Param("cutoff") Instant cutoff);
}
