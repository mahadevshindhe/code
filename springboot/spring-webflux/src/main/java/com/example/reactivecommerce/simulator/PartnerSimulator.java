package com.example.reactivecommerce.simulator;

import static org.springframework.web.reactive.function.server.RequestPredicates.GET;

import java.math.BigDecimal;
import java.time.Duration;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ReactorHttpHandlerAdapter;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

/**
 * Fake external partners (warehouse, carriers, catalog feed) on their own Netty server, so every
 * WebClient call in dev and in tests is a real network hop. Faults are deterministic and driven
 * by the input, which makes them easy to trigger from tests:
 * <ul>
 *   <li>warehouse SKU starting with {@code FAIL-}: 503; {@code SLOW-}: answers after 3 s</li>
 *   <li>carrier {@code slowpost}: answers after 3 s; {@code brokenpost}: 500</li>
 * </ul>
 * Simulator only: it is not a pattern for production code.
 */
public final class PartnerSimulator {

    public record StockLevel(String sku, int onHand) {
    }

    public record CarrierQuote(String carrier, BigDecimal amount, String currency, int transitDays) {
    }

    public record PaymentRequest(String orderId, BigDecimal amount, String currency) {
    }

    public record PaymentResult(String status, String reference, String reason) {
    }

    public record Booking(String trackingNumber) {
    }

    /** Amounts above this are declined (402), deterministically. */
    public static final BigDecimal PAYMENT_LIMIT = new BigDecimal("5000.00");
    /** Fault injection: this exact amount always gets 503 (an outage). */
    public static final BigDecimal FAIL_AMOUNT = new BigDecimal("4040.40");
    /** Fault injection: this exact amount is answered after 3 s (a slow provider). */
    public static final BigDecimal SLOW_AMOUNT = new BigDecimal("4242.42");

    public record FeedProduct(String sku, String name, String category, BigDecimal price, String currency) {
    }

    private PartnerSimulator() {
    }

    /** Starts the simulator; port 0 picks a free port ({@link DisposableServer#port()}). */
    public static DisposableServer start(int port) {
        return HttpServer.create()
                .host("127.0.0.1")
                .port(port)
                .handle(new ReactorHttpHandlerAdapter(RouterFunctions.toHttpHandler(routes())))
                .bindNow();
    }

    static RouterFunction<ServerResponse> routes() {
        return RouterFunctions.route()
                .GET("/warehouse/stock/{sku}", request -> {
                    String sku = request.pathVariable("sku");
                    if (sku.startsWith("FAIL-")) {
                        return ServerResponse.status(HttpStatus.SERVICE_UNAVAILABLE).build();
                    }
                    Mono<ServerResponse> ok = ServerResponse.ok()
                            .bodyValue(new StockLevel(sku, Math.floorMod(sku.hashCode(), 100) + 1));
                    return sku.startsWith("SLOW-") ? ok.delayElement(Duration.ofSeconds(3)) : ok;
                })
                .GET("/carriers/{carrier}/quote", request -> {
                    String carrier = request.pathVariable("carrier");
                    int grams = request.queryParam("weightGrams").map(Integer::parseInt).orElse(1000);
                    return switch (carrier) {
                        case "brokenpost" -> ServerResponse.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
                        case "slowpost" -> quote(carrier, grams, 2).delayElement(Duration.ofSeconds(3));
                        case "fastship" -> quote(carrier, grams, 1).delayElement(Duration.ofMillis(150));
                        default -> quote(carrier, grams, 3).delayElement(Duration.ofMillis(50));
                    };
                })
                // Payment provider: same Idempotency-Key gives the same reference, so a retried POST never charges twice
                .POST("/payments/payments", request -> request.bodyToMono(PaymentRequest.class).flatMap(p -> {
                    String key = request.headers().firstHeader("Idempotency-Key");
                    if (key == null) {
                        return ServerResponse.badRequest().build();
                    }
                    if (FAIL_AMOUNT.compareTo(p.amount()) == 0) {
                        return ServerResponse.status(HttpStatus.SERVICE_UNAVAILABLE).build();
                    }
                    if (SLOW_AMOUNT.compareTo(p.amount()) == 0) {
                        return ServerResponse.status(HttpStatus.CREATED)
                                .bodyValue(new PaymentResult("AUTHORIZED", "PAY-" + key.substring(0, 8), null))
                                .delayElement(Duration.ofSeconds(3));
                    }
                    return p.amount().compareTo(PAYMENT_LIMIT) > 0
                            ? ServerResponse.status(HttpStatus.PAYMENT_REQUIRED).bodyValue(new PaymentResult("DECLINED", null, "Amount exceeds card limit"))
                            : ServerResponse.status(HttpStatus.CREATED).bodyValue(new PaymentResult("AUTHORIZED", "PAY-" + key.substring(0, 8), null));
                }))
                .DELETE("/payments/payments/{reference}", _ -> ServerResponse.noContent().build())
                // Carrier booking: brokenpost always fails (500), to exercise the saga's compensation path
                .POST("/carriers/{carrier}/shipments", request -> {
                    String carrier = request.pathVariable("carrier");
                    String key = request.headers().firstHeader("Idempotency-Key");
                    return "brokenpost".equals(carrier) || key == null
                            ? ServerResponse.status(HttpStatus.INTERNAL_SERVER_ERROR).build()
                            : ServerResponse.status(HttpStatus.CREATED).bodyValue(new Booking(carrier.toUpperCase() + "-" + key.substring(0, 8)));
                })
                .route(GET("/catalog/feed"), request -> {
                    int count = request.queryParam("count").map(Integer::parseInt).orElse(100);
                    // Streams one JSON object per line as it is produced; never held in memory as a list
                    Flux<FeedProduct> feed = Flux.range(1, count).map(i -> new FeedProduct(
                            "FEED-%05d".formatted(i), "Feed product " + i, i % 2 == 0 ? "books" : "games",
                            BigDecimal.valueOf(500 + i, 2), "EUR"));
                    return ServerResponse.ok().contentType(MediaType.APPLICATION_NDJSON).body(feed, FeedProduct.class);
                })
                .build();
    }

    private static Mono<ServerResponse> quote(String carrier, int grams, int days) {
        BigDecimal amount = BigDecimal.valueOf(299 + (long) grams / 100 * days, 2);
        return ServerResponse.ok().bodyValue(new CarrierQuote(carrier, amount, "EUR", days));
    }
}
