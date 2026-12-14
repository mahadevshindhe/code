package com.example.shop.repo;

import com.example.shop.domain.Product;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    Optional<Product> findBySku(String sku);

    // topic 101: SELECT ... FOR UPDATE. On MySQL a positive lock.timeout hint is NOT applied: Hibernate emits a
    // plain FOR UPDATE and InnoDB waits innodb_lock_wait_timeout (LockingStrategiesTest measures this).
    // Only 0 (-> NOWAIT) and -2 (-> SKIP LOCKED) change the SQL. Lower innodb_lock_wait_timeout instead.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))   // kept to show it has no effect
    @Query("select p from Product p where p.id = :id")
    Optional<Product> findForUpdate(@Param("id") Long id);

    // topic 11/101: atomic conditional update; the caller checks the affected-row count. Bumps the version
    // so concurrent optimistic writers still see the change.
    @Modifying
    @Query("update Product p set p.stock = p.stock - :qty, p.version = p.version + 1 where p.id = :id and p.stock >= :qty")
    int decrementStock(@Param("id") Long id, @Param("qty") int qty);

    @Modifying
    @Query("update Product p set p.stock = p.stock + :qty, p.version = p.version + 1 where p.id = :id")
    int incrementStock(@Param("id") Long id, @Param("qty") int qty);
}
