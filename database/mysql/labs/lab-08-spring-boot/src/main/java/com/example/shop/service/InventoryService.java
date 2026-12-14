package com.example.shop.service;

import com.example.shop.domain.Product;
import com.example.shop.repo.ProductRepository;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Three ways to change stock safely under concurrency (topics 45, 100, 101). */
@Service
public class InventoryService {
    private final ProductRepository products;
    private final TransactionTemplate tx;

    public InventoryService(ProductRepository products, TransactionTemplate tx) {
        this.products = products;
        this.tx = tx;
    }

    /** Optimistic: read, change in Java, version-checked UPDATE at commit. Fails on conflict. */
    @Transactional
    public void reserveOptimistic(long productId, int qty) {
        products.findById(productId).orElseThrow().removeStock(qty);
    }

    /** Optimistic with retry: each attempt is a NEW transaction (retrying inside the failed one is useless). */
    public int reserveOptimisticWithRetry(long productId, int qty, int maxAttempts) {
        for (int attempt = 1; ; attempt++) {
            try {
                tx.executeWithoutResult(s -> products.findById(productId).orElseThrow().removeStock(qty));
                return attempt;
            } catch (ObjectOptimisticLockingFailureException e) {
                if (attempt == maxAttempts) throw e;
                sleep(5L * attempt + (long) (Math.random() * 10));    // backoff with jitter
            }
        }
    }

    /** Pessimistic: SELECT ... FOR UPDATE serializes writers on the row. */
    @Transactional
    public void reservePessimistic(long productId, int qty) {
        Product p = products.findForUpdate(productId).orElseThrow();
        p.removeStock(qty);
    }

    /** Atomic conditional UPDATE: no read, no lock held across statements. Returns false if not enough stock. */
    @Transactional
    public boolean reserveAtomic(long productId, int qty) {
        return products.decrementStock(productId, qty) == 1;
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
