package com.example.reactivecommerce.catalog.infrastructure.mongo;

import static org.springframework.data.mongodb.core.aggregation.Aggregation.group;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.match;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.newAggregation;
import static org.springframework.data.mongodb.core.query.Criteria.where;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.repository.ReactiveMongoRepository;
import org.springframework.stereotype.Repository;

import com.example.reactivecommerce.catalog.application.ReviewRepository;
import com.example.reactivecommerce.catalog.domain.Review;
import com.example.reactivecommerce.catalog.domain.Review.RatingSummary;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * MongoDB adapter, showing the three reactive Mongo tools:
 * <ul>
 *   <li>{@link ReactiveMongoRepository}: derived queries (save, findBy... with Sort and Limit)</li>
 *   <li>{@link ReactiveMongoTemplate#aggregate}: a $match/$group pipeline, so the database computes the average</li>
 *   <li>{@link ReactiveMongoTemplate#changeStream}: an infinite Flux of inserts. Every instance sees every
 *       review, unlike an in-JVM Sink; it needs a replica set</li>
 * </ul>
 */
@Repository
class MongoReviewRepository implements ReviewRepository {

    static final String COLLECTION = "reviews";

    @Document(COLLECTION)
    @CompoundIndex(name = "product_newest", def = "{'productId': 1, 'createdAt': -1}") // serves findByProduct and $match
    record ReviewDocument(@Id String id, UUID productId, String author, int rating, String comment, Instant createdAt) {
    }

    record RatingRow(UUID id, long reviews, double average) {
    }

    private final SpringDataReviewRepository repository;
    private final ReactiveMongoTemplate template;

    MongoReviewRepository(SpringDataReviewRepository repository, ReactiveMongoTemplate template) {
        this.repository = repository;
        this.template = template;
    }

    @Override
    public Mono<Review> save(Review review) {
        return repository.save(new ReviewDocument(null, review.productId(), review.author(), review.rating(),
                review.comment(), review.createdAt())).map(MongoReviewRepository::toDomain);
    }

    @Override
    public Flux<Review> findByProduct(UUID productId, int limit) {
        return repository.findByProductId(productId, Sort.by(Sort.Direction.DESC, "createdAt"), Limit.of(limit))
                .map(MongoReviewRepository::toDomain);
    }

    @Override
    public Mono<RatingSummary> summarize(UUID productId) {
        return template.aggregate(newAggregation(
                        match(where("productId").is(productId)),
                        group("productId").count().as("reviews").avg("rating").as("average")),
                        COLLECTION, RatingRow.class)
                .next()
                .map(row -> new RatingSummary(productId, row.reviews(), Math.round(row.average() * 100) / 100.0));
    }

    @Override
    public Flux<Review> watchNew() {
        return template.changeStream(ReviewDocument.class)
                .watchCollection(COLLECTION)
                .filter(where("operationType").is("insert"))
                .listen()
                .mapNotNull(event -> event.getBody())
                .map(MongoReviewRepository::toDomain);
    }

    private static Review toDomain(ReviewDocument d) {
        return new Review(d.id(), d.productId(), d.author(), d.rating(), d.comment(), d.createdAt());
    }
}

/** Top-level (package-private): Spring Data does not pick up nested repository interfaces by default. */
interface SpringDataReviewRepository extends ReactiveMongoRepository<MongoReviewRepository.ReviewDocument, String> {

    Flux<MongoReviewRepository.ReviewDocument> findByProductId(UUID productId, Sort sort, Limit limit);
}
