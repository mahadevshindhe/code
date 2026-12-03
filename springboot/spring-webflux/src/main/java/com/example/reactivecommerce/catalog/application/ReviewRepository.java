package com.example.reactivecommerce.catalog.application;

import java.util.UUID;

import com.example.reactivecommerce.catalog.domain.Review;
import com.example.reactivecommerce.catalog.domain.Review.RatingSummary;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ReviewRepository {

    Mono<Review> save(Review review);

    /** Newest first. */
    Flux<Review> findByProduct(UUID productId, int limit);

    Mono<RatingSummary> summarize(UUID productId);

    /** Reviews inserted from now on, by any instance: a database change stream. */
    Flux<Review> watchNew();
}
