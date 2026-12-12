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
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class GrpcTest {

    @Test
    void wireFormatMatchesTheProtobufSpecExample() {
        // From the protobuf encoding guide: field 1 = 150 encodes as 08 96 01.
        assertEquals("089601", HexFormat.of().formatHex(new ProtoWriter().int64(1, 150).toByteArray()));
        assertEquals(11, new ProtoWriter().int64(1, -1).toByteArray().length);
        assertEquals("0801", HexFormat.of().formatHex(new ProtoWriter().sint64(1, -1).toByteArray()));
        assertEquals(0, new ProtoWriter().int64(1, 0).string(2, "").toByteArray().length, "defaults are not sent");
    }

    @Test
    void roundTripAndZigZag() {
        UserV1 user = new UserV1(42, "Ada", "ada@example.com", List.of("a", "b"), true);
        assertEquals(user, UserMessages.decodeV1(UserMessages.encode(user)));
        for (long v : new long[]{0, 1, -1, 63, -64, Long.MAX_VALUE, Long.MIN_VALUE}) {
            ProtoReader r = new ProtoReader(new ProtoWriter().sint64(1, v).toByteArray());
            if (r.nextField() == 1) {
                assertEquals(v, r.sint64());
            } else {
                assertEquals(0, v, "only zero is omitted");
            }
        }
    }

    @Test
    void protobufIsSmallerThanJson() {
        UserV1 user = new UserV1(1_234_567, "Ada Lovelace", "ada@example.com", List.of("admin", "billing"), true);
        assertTrue(UserMessages.toJson(user).length() > 1.5 * UserMessages.encode(user).length);
    }

    @Test
    void addingFieldsIsCompatibleChangingTypesIsNot() {
        UserV2 v2 = new UserV2(7, "Grace", "g@example.com", List.of("dev"), true, "+1-555");
        assertEquals(new UserV1(7, "Grace", "g@example.com", List.of("dev"), true), UserMessages.decodeV1(UserMessages.encode(v2)));
        assertEquals("", UserMessages.decodeV2(UserMessages.encode(new UserV1(8, "L", "l@x", List.of(), false))).phone());
        byte[] unknownFirst = new ProtoWriter().string(6, "+1-555-0100").int64(1, 9).string(2, "Ann").toByteArray();
        assertEquals(new UserV1(9, "Ann", "", List.of(), false), UserMessages.decodeV1(unknownFirst), "fields after a skipped one still parse");
        byte[] reusedNumber = new ProtoWriter().int64(2, 3).toByteArray();
        assertThrows(ProtoReader.WireFormatException.class, () -> UserMessages.decodeV1(reusedNumber));
    }

    @Test
    void fourCallTypes() {
        QuoteService service = new QuoteService();
        CollectingObserver<QuoteService.Quote> unary = new CollectingObserver<>();
        service.getQuote("ACME", unary);
        assertEquals(List.of(new QuoteService.Quote("ACME", 12_345)), unary.values());
        assertTrue(unary.completed());

        CollectingObserver<QuoteService.Quote> notFound = new CollectingObserver<>();
        service.getQuote("NOPE", notFound);
        assertInstanceOf(QuoteService.NotFoundException.class, notFound.error());
        assertFalse(notFound.completed());

        CollectingObserver<QuoteService.Quote> feed = new CollectingObserver<>();
        service.watchQuotes("GLOBEX", 5, feed);
        assertEquals(5, feed.values().size());

        CollectingObserver<QuoteService.TradeSummary> summary = new CollectingObserver<>();
        StreamObserver<QuoteService.Trade> upload = service.uploadTrades(summary);
        upload.onNext(new QuoteService.Trade("ACME", 2, 100));
        upload.onNext(new QuoteService.Trade("ACME", 3, 100));
        assertTrue(summary.values().isEmpty(), "client-streaming replies only after the client completes");
        upload.onCompleted();
        assertEquals(new QuoteService.TradeSummary(2, 500), summary.values().getFirst());

        CollectingObserver<QuoteService.Fill> fills = new CollectingObserver<>();
        StreamObserver<QuoteService.Order> orders = service.trade(fills);
        orders.onNext(new QuoteService.Order("o-1", "ACME", 1));
        assertEquals(1, fills.values().size(), "bidi responds before the request stream ends");
        orders.onCompleted();
        assertTrue(fills.completed());
    }

    @Test
    void propagatedDeadlinesStopDownstreamWork() {
        List<Hop> chain = List.of(new Hop("orders", 50), new Hop("inventory", 100), new Hop("pricing", 400));
        DeadlinePropagation.Outcome fixed = DeadlinePropagation.call(chain, 300, false);
        DeadlinePropagation.Outcome propagated = DeadlinePropagation.call(chain, 300, true);
        assertEquals("DEADLINE_EXCEEDED", fixed.status());
        assertEquals(550, fixed.wastedWorkMs());
        assertEquals(300, propagated.wastedWorkMs());
        assertEquals("pricing", propagated.cancelledAt());
        assertEquals("OK", DeadlinePropagation.call(chain.subList(0, 2), 300, true).status());
    }

    @Test
    void statusMapping() {
        assertTrue(GrpcStatus.UNAVAILABLE.retryable());
        assertFalse(GrpcStatus.INVALID_ARGUMENT.retryable());
        assertEquals(GrpcStatus.UNIMPLEMENTED, GrpcStatus.fromHttp(404));
        assertEquals(GrpcStatus.UNAVAILABLE, GrpcStatus.fromHttp(503));
        assertEquals(429, GrpcStatus.RESOURCE_EXHAUSTED.httpStatus());
    }

    @Test
    void l4BalancingLeavesBackendsIdle() {
        int[] l4 = ConnectionPinning.connectionLevel(4, 8, 1000, new Random(3));
        int[] l7 = ConnectionPinning.requestLevel(4, 8, 1000);
        assertTrue(Arrays.stream(l4).filter(n -> n == 0).count() >= 4, "4 connections can reach at most 4 of 8 backends");
        assertTrue(Arrays.stream(l7).allMatch(n -> n == 500));
    }
}
