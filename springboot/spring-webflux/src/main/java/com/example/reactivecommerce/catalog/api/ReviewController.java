package com.example.reactivecommerce.catalog.api;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.reactivecommerce.catalog.application.ReviewService;
import com.example.reactivecommerce.catalog.domain.Review;
import com.example.reactivecommerce.catalog.domain.Review.RatingSummary;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Reviews live under the product resource, served by an annotated controller next to the functional product routes. */
@RestController
class ReviewController {

    record WriteReviewRequest(@NotBlank @Size(max = 100) String author,
                              @NotNull @Min(1) @Max(5) Integer rating,
                              @Size(max = 4000) String comment) {
    }

    record ReviewResponse(String id, UUID productId, String author, int rating, String comment, Instant createdAt) {
        static ReviewResponse from(Review r) {
            return new ReviewResponse(r.id(), r.productId(), r.author(), r.rating(), r.comment(), r.createdAt());
        }
    }

    private final ReviewService reviews;

    ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @PostMapping("/api/v1/products/{productId}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    Mono<ReviewResponse> write(@PathVariable UUID productId, @Valid @RequestBody Mono<WriteReviewRequest> body) {
        return body.flatMap(r -> reviews.write(productId, r.author(), r.rating(), r.comment())).map(ReviewResponse::from);
    }

    @GetMapping("/api/v1/products/{productId}/reviews")
    Flux<ReviewResponse> latest(@PathVariable UUID productId,
                                @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return reviews.latest(productId, limit).map(ReviewResponse::from);
    }

    @GetMapping("/api/v1/products/{productId}/rating")
    Mono<RatingSummary> rating(@PathVariable UUID productId) {
        return reviews.rating(productId);
    }

    /** Every new review, from any instance (Mongo change stream), as Server-Sent Events. */
    @GetMapping(path = "/api/v1/reviews/live", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    Flux<ServerSentEvent<ReviewResponse>> live() {
        return Flux.merge(
                reviews.live().map(r -> ServerSentEvent.builder(ReviewResponse.from(r)).event("review").id(r.id()).build()),
                Flux.interval(Duration.ofSeconds(15)).map(_ -> ServerSentEvent.<ReviewResponse>builder().comment("heartbeat").build()));
    }
}
