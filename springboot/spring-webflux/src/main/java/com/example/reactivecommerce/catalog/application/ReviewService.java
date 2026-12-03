package com.example.reactivecommerce.catalog.application;

import java.time.Clock;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.example.reactivecommerce.catalog.domain.Review;
import com.example.reactivecommerce.catalog.domain.Review.RatingSummary;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class ReviewService {

    private final ReviewRepository reviews;
    private final ProductService products;
    private final Clock clock;

    public ReviewService(ReviewRepository reviews, ProductService products, Clock clock) {
        this.reviews = reviews;
        this.products = products;
        this.clock = clock;
    }

    /** Cross-store rule: the product lives in Postgres and the review in Mongo, so it is checked in code (no foreign key). */
    public Mono<Review> write(UUID productId, String author, int rating, String comment) {
        return products.get(productId)
                .flatMap(p -> reviews.save(Review.write(p.id(), author, rating, comment, clock.instant())));
    }

    public Flux<Review> latest(UUID productId, int limit) {
        return reviews.findByProduct(productId, limit);
    }

    public Mono<RatingSummary> rating(UUID productId) {
        return reviews.summarize(productId).defaultIfEmpty(new RatingSummary(productId, 0, 0));
    }

    public Flux<Review> live() {
        return reviews.watchNew();
    }
}
