package com.sysdesign.grpc.streaming;

import java.util.Map;

/**
 * The four gRPC call types, in the shape grpc-java generates for
 * <pre>
 * service QuoteService {
 *   rpc GetQuote (QuoteRequest) returns (Quote);                    // unary
 *   rpc WatchQuotes (QuoteRequest) returns (stream Quote);          // server streaming
 *   rpc UploadTrades (stream Trade) returns (TradeSummary);         // client streaming
 *   rpc Trade (stream Order) returns (stream Fill);                  // bidirectional
 * }
 * </pre>
 * shortcut: runs in-process and synchronously; real gRPC runs each call over an HTTP/2 stream with flow control.
 */
public final class QuoteService {

    public record Quote(String symbol, long priceCents) {
    }

    public record Trade(String symbol, int quantity, long priceCents) {
    }

    public record TradeSummary(int trades, long notionalCents) {
    }

    public record Order(String id, String symbol, int quantity) {
    }

    public record Fill(String orderId, int quantity, long priceCents) {
    }

    public static final class NotFoundException extends RuntimeException {
        public NotFoundException(String symbol) {
            super("NOT_FOUND: unknown symbol " + symbol);
        }
    }

    private final Map<String, Long> prices = Map.of("ACME", 12_345L, "GLOBEX", 9_870L);

    /** Unary: one request, one response. Most calls look like this. */
    public void getQuote(String symbol, StreamObserver<Quote> response) {
        Long price = prices.get(symbol);
        if (price == null) {
            response.onError(new NotFoundException(symbol));
            return;
        }
        response.onNext(new Quote(symbol, price));
        response.onCompleted();
    }

    /** Server streaming: one request, many responses (price feed, large result set, progress). */
    public void watchQuotes(String symbol, int ticks, StreamObserver<Quote> response) {
        Long price = prices.get(symbol);
        if (price == null) {
            response.onError(new NotFoundException(symbol));
            return;
        }
        for (int i = 0; i < ticks; i++) {
            response.onNext(new Quote(symbol, price + (i % 2 == 0 ? i : -i)));
        }
        response.onCompleted();
    }

    /** Client streaming: many requests, one response (uploads, batched telemetry). Returns the request observer. */
    public StreamObserver<Trade> uploadTrades(StreamObserver<TradeSummary> response) {
        return new StreamObserver<>() {
            private int count;
            private long notional;

            @Override
            public void onNext(Trade trade) {
                count++;
                notional += trade.quantity() * trade.priceCents();
            }

            @Override
            public void onError(Throwable t) {
                // The client aborted: drop the partial batch.
            }

            @Override
            public void onCompleted() {
                response.onNext(new TradeSummary(count, notional));
                response.onCompleted();
            }
        };
    }

    /** Bidirectional: both sides stream independently (chat, matching engine, interactive sessions). */
    public StreamObserver<Order> trade(StreamObserver<Fill> fills) {
        return new StreamObserver<>() {
            @Override
            public void onNext(Order order) {
                Long price = prices.get(order.symbol());
                if (price == null) {
                    fills.onError(new NotFoundException(order.symbol()));
                    return;
                }
                fills.onNext(new Fill(order.id(), order.quantity(), price));
            }

            @Override
            public void onError(Throwable t) {
                fills.onError(t);
            }

            @Override
            public void onCompleted() {
                fills.onCompleted();
            }
        };
    }
}
