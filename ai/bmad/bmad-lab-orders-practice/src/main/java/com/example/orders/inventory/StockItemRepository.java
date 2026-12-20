package com.example.orders.inventory;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface StockItemRepository extends JpaRepository<StockItem, String> {

    /** Checks and takes stock in one step, so two orders cannot both take the last unit (INV-2). */
    @Modifying
    @Query("""
            update StockItem s set s.available = s.available - :quantity
            where s.sku = :sku and s.available >= :quantity""")
    int take(String sku, int quantity);
}
