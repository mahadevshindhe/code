package com.sysdesign.grpc;

import com.sysdesign.grpc.deadline.DeadlinePropagation;
import com.sysdesign.grpc.deadline.DeadlinePropagation.Hop;
import com.sysdesign.grpc.lb.ConnectionPinning;
import com.sysdesign.grpc.status.GrpcStatus;
import com.sysdesign.grpc.streaming.CollectingObserver;
import com.sysdesign.grpc.streaming.QuoteService;
import com.sysdesign.grpc.streaming.StreamObserver;
import com.sysdesign.grpc.wire.ProtoReader;
import com.sysdesign.grpc.wire.ProtoWriter;
import com.sysdesign.grpc.wire.UserMessages;
import com.sysdesign.grpc.wire.UserMessages.UserV1;
import com.sysdesign.grpc.wire.UserMessages.UserV2;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Random;

/** Runs every gRPC scenario in order. */
public class GrpcDemo {

    public static void main(String[] args) {
        wireFormat();
        schemaEvolution();
        streaming();
        deadlines();
        statusCodes();
        loadBalancing();
    }

    static void wireFormat() {
        header("1. Protobuf wire format vs JSON");
        HexFormat hex = HexFormat.ofDelimiter(" ");
        System.out.println("int64 a = 1, value 150    -> " + hex.formatHex(new ProtoWriter().int64(1, 150).toByteArray()));
        System.out.println("int64 field 1, value -1   -> " + new ProtoWriter().int64(1, -1).toByteArray().length + " bytes (negative int64 is 10-byte varint + tag)");
        System.out.println("sint64 field 1, value -1  -> " + hex.formatHex(new ProtoWriter().sint64(1, -1).toByteArray()) + " (zig-zag)");
        System.out.println("string name = 2, \"Ada\"    -> " + hex.formatHex(new ProtoWriter().string(2, "Ada").toByteArray()));

        UserV1 user = new UserV1(1_234_567, "Ada Lovelace", "ada@example.com", List.of("admin", "billing"), true);
        byte[] proto = UserMessages.encode(user);
        byte[] json = UserMessages.toJson(user).getBytes(StandardCharsets.UTF_8);
        System.out.printf("User as protobuf: %d bytes; as JSON: %d bytes (%.1fx)%n", proto.length, json.length, (double) json.length / proto.length);
        System.out.println("JSON: " + UserMessages.toJson(user));
    }

    static void schemaEvolution() {
        header("2. Schema evolution: field numbers are the contract");
        UserV2 newUser = new UserV2(7, "Grace", "grace@example.com", List.of("dev"), true, "+1-555-0100");
        UserV1 oldReader = UserMessages.decodeV1(UserMessages.encode(newUser));
        System.out.println("v2 bytes read by a v1 client -> " + oldReader + "  (phone skipped)");
        UserV2 newReader = UserMessages.decodeV2(UserMessages.encode(new UserV1(8, "Linus", "linus@example.com", List.of(), false)));
        System.out.println("v1 bytes read by a v2 client -> " + newReader + "  (phone = default \"\")");

        // Breaking change: someone "reuses" field 2 as an int64 user_level.
        byte[] broken = new ProtoWriter().int64(1, 9).int64(2, 3).toByteArray();
        try {
            UserMessages.decodeV1(broken);
        } catch (ProtoReader.WireFormatException e) {
            System.out.println("field 2 changed from string to int64 -> v1 client fails: " + e.getMessage());
        }
    }

    static void streaming() {
        header("3. The four call types");
        QuoteService service = new QuoteService();

        CollectingObserver<QuoteService.Quote> unary = new CollectingObserver<>();
        service.getQuote("ACME", unary);
        System.out.println("unary          GetQuote(ACME)         -> " + unary.values());

        CollectingObserver<QuoteService.Quote> missing = new CollectingObserver<>();
        service.getQuote("NOPE", missing);
        System.out.println("unary          GetQuote(NOPE)         -> " + missing.error().getMessage());

        CollectingObserver<QuoteService.Quote> feed = new CollectingObserver<>();
        service.watchQuotes("GLOBEX", 4, feed);
        System.out.println("server stream  WatchQuotes(GLOBEX)    -> " + feed.values().stream().map(QuoteService.Quote::priceCents).toList() + ", completed=" + feed.completed());

        CollectingObserver<QuoteService.TradeSummary> summary = new CollectingObserver<>();
        StreamObserver<QuoteService.Trade> upload = service.uploadTrades(summary);
        for (int i = 1; i <= 3; i++) {
            upload.onNext(new QuoteService.Trade("ACME", 10 * i, 12_000));
        }
        upload.onCompleted();
        System.out.println("client stream  UploadTrades(3 trades) -> " + summary.values());

        CollectingObserver<QuoteService.Fill> fills = new CollectingObserver<>();
        StreamObserver<QuoteService.Order> orders = service.trade(fills);
        orders.onNext(new QuoteService.Order("o-1", "ACME", 5));
        System.out.println("bidi           Trade: sent o-1        -> got " + fills.values());
        orders.onNext(new QuoteService.Order("o-2", "GLOBEX", 8));
        System.out.println("bidi           Trade: sent o-2        -> got " + fills.values().getLast());
        orders.onCompleted();
    }

    static void deadlines() {
        header("4. Deadline propagation (client deadline 300 ms)");
        List<Hop> chain = List.of(new Hop("orders", 50), new Hop("inventory", 100), new Hop("pricing", 400));
        for (boolean propagate : new boolean[]{false, true}) {
            DeadlinePropagation.Outcome o = DeadlinePropagation.call(chain, 300, propagate);
            System.out.printf("%-28s -> %s after %d ms; server work %d ms, wasted %d ms%s%n",
                    propagate ? "deadline propagated:" : "fixed 1 s timeout per hop:", o.status(), o.clientWaitedMs(),
                    o.serverWorkMs(), o.wastedWorkMs(), o.cancelledAt() == null ? "" : ", cancelled in " + o.cancelledAt());
        }
        DeadlinePropagation.Outcome fast = DeadlinePropagation.call(List.of(new Hop("orders", 50), new Hop("inventory", 100)), 300, true);
        System.out.printf("%-28s -> %s after %d ms%n", "fast path (150 ms of work):", fast.status(), fast.clientWaitedMs());
    }

    static void statusCodes() {
        header("5. Status codes: HTTP mapping and retryability");
        for (GrpcStatus s : List.of(GrpcStatus.INVALID_ARGUMENT, GrpcStatus.NOT_FOUND, GrpcStatus.DEADLINE_EXCEEDED,
                GrpcStatus.RESOURCE_EXHAUSTED, GrpcStatus.UNAVAILABLE, GrpcStatus.ABORTED, GrpcStatus.UNAUTHENTICATED)) {
            System.out.printf("%-20s code %2d  -> HTTP %d  retry automatically: %s%n", s, s.code(), s.httpStatus(), s.retryable() ? "yes" : "no");
        }
        System.out.println("an ingress answers plain HTTP 404 -> client sees " + GrpcStatus.fromHttp(404) + " (check routing, not the service)");
        System.out.println("an ingress answers plain HTTP 502 -> client sees " + GrpcStatus.fromHttp(502));
    }

    static void loadBalancing() {
        header("6. HTTP/2 connections defeat L4 load balancing (4 clients, 8 backends, 1000 calls each)");
        System.out.println("L4 (per connection): " + Arrays.toString(ConnectionPinning.connectionLevel(4, 8, 1000, new Random(3))));
        System.out.println("L7 / client-side:    " + Arrays.toString(ConnectionPinning.requestLevel(4, 8, 1000)));
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }
}
