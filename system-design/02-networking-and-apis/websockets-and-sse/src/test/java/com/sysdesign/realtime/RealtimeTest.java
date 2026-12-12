package com.sysdesign.realtime;

import com.sysdesign.realtime.fanout.ChatCluster;
import com.sysdesign.realtime.polling.PushVsPoll;
import com.sysdesign.realtime.sse.SseClient;
import com.sysdesign.realtime.sse.SseServer;
import com.sysdesign.realtime.websocket.WebSocketProtocol;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;

import static com.sysdesign.realtime.RealtimeDemo.await;
import static com.sysdesign.realtime.RealtimeDemo.readInBackground;
import static org.junit.jupiter.api.Assertions.*;

class RealtimeTest {

    @Test
    void sseDeliversLiveAndResumesFromLastEventId() throws Exception {
        try (SseServer server = new SseServer(100); SseClient client = new SseClient()) {
            Thread reader = readInBackground(client, server.uri());
            await(() -> server.connectionCount() == 1);
            server.publish("a");
            server.publish("b");
            await(() -> client.received().size() == 2);
            server.dropConnections();
            reader.join();

            server.publish("c");
            reader = readInBackground(client, server.uri());
            await(() -> client.received().size() == 3);
            server.dropConnections();
            reader.join();

            assertEquals(List.of("a", "b", "c"), client.received().stream().map(SseClient.Event::data).toList());
            assertEquals(List.of("1", "2", "3"), client.received().stream().map(SseClient.Event::id).toList());
        }
    }

    @Test
    void sseTellsClientToResyncWhenReplayBufferIsExceeded() throws Exception {
        try (SseServer server = new SseServer(3); SseClient client = new SseClient()) {
            Thread reader = readInBackground(client, server.uri());
            await(() -> server.connectionCount() == 1);
            server.publish("1");
            await(() -> client.received().size() == 1);
            server.dropConnections();
            reader.join();
            for (int i = 2; i <= 8; i++) {
                server.publish(String.valueOf(i));
            }
            reader = readInBackground(client, server.uri());
            await(() -> client.received().size() == 5);
            server.dropConnections();
            reader.join();

            SseClient.Event resync = client.received().get(1);
            assertEquals("resync", resync.type());
            assertEquals("missed events 2..5 are gone; reload state", resync.data());
            assertEquals(List.of("6", "7", "8"), client.received().subList(2, 5).stream().map(SseClient.Event::data).toList());
        }
    }

    @Test
    void webSocketHandshakeAndFramesMatchRfc6455() {
        assertEquals("s3pPLMBiTxaQ9kYGzzhZRbK+xOo=", WebSocketProtocol.acceptKey("dGhlIHNhbXBsZSBub25jZQ=="));
        byte[] hello = "Hello".getBytes(StandardCharsets.UTF_8);
        assertEquals("810548656c6c6f", HexFormat.of().formatHex(WebSocketProtocol.encode(WebSocketProtocol.OP_TEXT, hello, null)));
        byte[] masked = WebSocketProtocol.encode(WebSocketProtocol.OP_TEXT, hello, HexFormat.of().parseHex("37fa213d"));
        assertEquals("818537fa213d7f9f4d5158", HexFormat.of().formatHex(masked));
        WebSocketProtocol.Frame frame = WebSocketProtocol.decode(masked);
        assertTrue(frame.fin() && frame.masked());
        assertEquals("Hello", frame.text());
    }

    @Test
    void extendedPayloadLengths() {
        for (int size : new int[]{125, 126, 65_535, 65_536}) {
            byte[] payload = new byte[size];
            payload[size - 1] = 42;
            WebSocketProtocol.Frame f = WebSocketProtocol.decode(WebSocketProtocol.encode(WebSocketProtocol.OP_TEXT, payload, new byte[]{1, 2, 3, 4}));
            assertEquals(size, f.payload().length);
            assertEquals(42, f.payload()[size - 1]);
        }
    }

    @Test
    void backplaneIsNeededAcrossNodes() {
        ChatCluster alone = new ChatCluster(2, false, 10);
        ChatCluster.Connection a = alone.connect("a", 0);
        ChatCluster.Connection b = alone.connect("b", 1);
        ChatCluster.Connection neighbour = alone.connect("n", 0);
        alone.broadcast(a, "hi");
        assertEquals(List.of(), b.drain());
        assertEquals(List.of("a: hi"), neighbour.drain());

        ChatCluster shared = new ChatCluster(2, true, 10);
        ChatCluster.Connection a2 = shared.connect("a", 0);
        ChatCluster.Connection b2 = shared.connect("b", 1);
        shared.broadcast(a2, "hi");
        assertEquals(List.of("a: hi"), b2.drain());
        assertEquals(1, shared.backplaneMessages());
    }

    @Test
    void slowConsumerIsDisconnectedNotBufferedForever() {
        ChatCluster cluster = new ChatCluster(1, false, 5);
        ChatCluster.Connection sender = cluster.connect("s", 0);
        ChatCluster.Connection slow = cluster.connect("slow", 0);
        for (int i = 0; i < 6; i++) {
            cluster.broadcast(sender, "m" + i);
        }
        assertTrue(slow.closed());
        assertEquals(List.of(), slow.drain());
        assertEquals(1, cluster.slowConsumersDisconnected());
    }

    @Test
    void pollingCostsVsPush() {
        PushVsPoll.Load poll = PushVsPoll.shortPolling(100_000, 1 / 60.0, 5);
        assertEquals(20_000, poll.requestsPerSec(), 1e-6);
        assertEquals(2.5, poll.avgDelaySec(), 1e-9);
        assertEquals(1 - 1 / 12.0, poll.emptyShare(), 1e-9);
        assertEquals(0, PushVsPoll.push(100_000).requestsPerSec());
    }
}
