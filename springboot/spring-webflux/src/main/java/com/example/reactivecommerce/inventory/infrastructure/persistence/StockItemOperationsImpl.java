package com.example.reactivecommerce.inventory.infrastructure.persistence;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.r2dbc.core.DatabaseClient;

import com.example.reactivecommerce.inventory.infrastructure.persistence.InventoryEntities.StockItemEntity;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * SQL via {@link DatabaseClient}: named parameters are always bound, never concatenated (no
 * SQL injection). Every statement is a single atomic check-and-update: the database decides,
 * so no row is read into memory and written back.
 */
class StockItemOperationsImpl implements StockItemOperations {

    private static final String UPSERT_ADD = """
            INSERT INTO inventory_items (product_id, on_hand, reserved, version, updated_at)
            VALUES (:productId, :quantity, 0, 0, :now)
            ON CONFLICT (product_id) DO UPDATE
               SET on_hand = inventory_items.on_hand + EXCLUDED.on_hand,
                   version = inventory_items.version + 1,
                   updated_at = EXCLUDED.updated_at
            RETURNING *""";

    private static final String UPSERT_SET = """
            INSERT INTO inventory_items (product_id, on_hand, reserved, version, updated_at)
            VALUES (:productId, :onHand, 0, 0, :now)
            ON CONFLICT (product_id) DO UPDATE
               SET on_hand = EXCLUDED.on_hand,
                   version = inventory_items.version + 1,
                   updated_at = EXCLUDED.updated_at
            RETURNING *""";

    // The WHERE clause IS the business rule: 0 rows updated means "not enough stock"
    private static final String RESERVE = """
            UPDATE inventory_items
               SET reserved = reserved + :quantity, version = version + 1, updated_at = :now
             WHERE product_id = :productId AND on_hand - reserved >= :quantity""";

    private static final String RELEASE = """
            UPDATE inventory_items
               SET reserved = reserved - :quantity, version = version + 1, updated_at = :now
             WHERE product_id = :productId AND reserved >= :quantity""";

    private static final String LOW_STOCK = """
            SELECT * FROM inventory_items
             WHERE on_hand - reserved <= :threshold
             ORDER BY on_hand - reserved, product_id
             LIMIT :limit""";

    private final DatabaseClient db;
    private final R2dbcEntityTemplate template;

    StockItemOperationsImpl(DatabaseClient db, R2dbcEntityTemplate template) {
        this.db = db;
        this.template = template;
    }

    @Override
    public Mono<StockItemEntity> upsertAddOnHand(UUID productId, int quantity, Instant now) {
        return db.sql(UPSERT_ADD).bind("productId", productId).bind("quantity", quantity).bind("now", now)
                .map((row, meta) -> template.getConverter().read(StockItemEntity.class, row, meta))
                .one();
    }

    @Override
    public Mono<StockItemEntity> upsertSetOnHand(UUID productId, int onHand, Instant now) {
        return db.sql(UPSERT_SET).bind("productId", productId).bind("onHand", onHand).bind("now", now)
                .map((row, meta) -> template.getConverter().read(StockItemEntity.class, row, meta))
                .one();
    }

    @Override
    public Mono<Long> reserveIfAvailable(UUID productId, int quantity, Instant now) {
        return db.sql(RESERVE).bind("productId", productId).bind("quantity", quantity).bind("now", now)
                .fetch().rowsUpdated();
    }

    @Override
    public Mono<Long> releaseReserved(UUID productId, int quantity, Instant now) {
        return db.sql(RELEASE).bind("productId", productId).bind("quantity", quantity).bind("now", now)
                .fetch().rowsUpdated();
    }

    @Override
    public Flux<StockItemEntity> findAvailableAtOrBelow(int threshold, int limit) {
        return db.sql(LOW_STOCK).bind("threshold", threshold).bind("limit", limit)
                .map((row, meta) -> template.getConverter().read(StockItemEntity.class, row, meta))
                .all();
    }
}
