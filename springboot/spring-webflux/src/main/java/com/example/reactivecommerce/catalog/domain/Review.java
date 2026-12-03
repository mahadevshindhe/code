package com.example.reactivecommerce.catalog.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

/** A customer review of a product. Stored in MongoDB: schemaless text, append-heavy, read by product. */
public record Review(String id, UUID productId, String author, int rating, String comment, Instant createdAt) {

    public Review {
        Objects.requireNonNull(productId, "productId");
        if (rating < 1 || rating > 5) {
            throw new IllegalArgumentException("rating must be between 1 and 5");
        }
    }

    public static Review write(UUID productId, String author, int rating, String comment, Instant now) {
        return new Review(null, productId, author.strip(), rating, comment == null ? null : comment.strip(),
                now.truncatedTo(ChronoUnit.MILLIS)); // BSON dates hold milliseconds: the response must match what is stored
    }

    /** Aggregated rating of one product, computed by the database. */
    public record RatingSummary(UUID productId, long reviews, double average) {
    }
}
