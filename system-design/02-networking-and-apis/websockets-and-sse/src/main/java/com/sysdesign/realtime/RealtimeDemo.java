package com.sysdesign.realtime;

import com.sysdesign.realtime.fanout.ChatCluster;
import com.sysdesign.realtime.polling.PushVsPoll;
import com.sysdesign.realtime.sse.SseClient;
import com.sysdesign.realtime.sse.SseServer;
import com.sysdesign.realtime.websocket.WebSocketProtocol;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.function.BooleanSupplier;

/** Runs every real-time scenario in order. */
public class RealtimeDemo {

    public static void main(String[] args) throws Exception {
        pollingVsPush();
        sseWithResume();
        sseResync();
        webSocketWire();
        scaleOut();
        slowConsumer();
    }

    static void pollingVsPush() {
        header("1. Getting updates to 100,000 clients (1 event per client per minute)");
        long clients = 100_000;
        double rate = 1 / 60.0;
        print("short polling every 5 s", PushVsPoll.shortPolling(clients, rate, 5));
        print("short polling every 30 s", PushVsPoll.shortPolling(clients, rate, 30));
        print("long polling (30 s hold)", PushVsPoll.longPolling(clients, rate, 30));
        print("SSE / WebSocket push", PushVsPoll.push(clients));
    }

    static void print(String label, PushVsPoll.Load l) {
        System.out.printf("%-26s %8.0f req/s  avg delay %5.1f s  empty responses %3.0f%%  open connections %,d%n",
                label, l.requestsPerSec(), l.avgDelaySec(), 100 * l.emptyShare(), l.openConnections());
    }

    static void sseWithResume() throws Exception {
        header("2. Server-Sent Events: live stream, dropped connection, resume with Last-Event-ID");
        try (SseServer server = new SseServer(100); SseClient client = new SseClient()) {
            Thread reader = readInBackground(client, server.uri());
            await(() -> server.connectionCount() == 1);
            server.publish("order 1 placed");
            server.publish("order 1 paid");
            server.publish("order 1 packed");
            await(() -> client.received().size() == 3);
            System.out.println("live:            " + client.received());

            server.dropConnections();
            reader.join();
            server.publish("order 1 shipped");
            server.publish("order 2 placed");
            System.out.println("connection dropped; 2 events published while the client was away");

            reader = readInBackground(client, server.uri());
            await(() -> client.received().size() == 5);
            server.publish("order 2 paid");
            await(() -> client.received().size() == 6);
            System.out.println("after reconnect: " + client.received().subList(3, 6));
            server.dropConnections();
            reader.join();
        }
    }

    static void sseResync() throws Exception {
        header("3. Client fell further behind than the replay buffer (5 events)");
        try (SseServer server = new SseServer(5); SseClient client = new SseClient()) {
            Thread reader = readInBackground(client, server.uri());
            await(() -> server.connectionCount() == 1);
            server.publish("price 100");
            server.publish("price 101");
            await(() -> client.received().size() == 2);
            server.dropConnections();
            reader.join();
            for (int p = 102; p < 112; p++) {
                server.publish("price " + p);
            }
            reader = readInBackground(client, server.uri());
            await(() -> client.received().size() == 8);
            client.received().subList(2, 8).forEach(e -> System.out.println("  " + e));
            server.dropConnections();
            reader.join();
        }
    }

    static void webSocketWire() {
        header("4. WebSocket handshake and frames (RFC 6455)");
        String key = "dGhlIHNhbXBsZSBub25jZQ==";
        System.out.println("GET /chat HTTP/1.1 | Upgrade: websocket | Sec-WebSocket-Key: " + key);
        System.out.println("HTTP/1.1 101 Switching Protocols | Sec-WebSocket-Accept: " + WebSocketProtocol.acceptKey(key));
        HexFormat hex = HexFormat.ofDelimiter(" ");
        byte[] hello = "Hello".getBytes(StandardCharsets.UTF_8);
        System.out.println("server -> client \"Hello\" (unmasked): " + hex.formatHex(WebSocketProtocol.encode(WebSocketProtocol.OP_TEXT, hello, null)));
        byte[] masked = WebSocketProtocol.encode(WebSocketProtocol.OP_TEXT, hello, HexFormat.of().parseHex("37fa213d"));
        System.out.println("client -> server \"Hello\" (masked):   " + hex.formatHex(masked) + " -> decodes to \"" + WebSocketProtocol.decode(masked).text() + "\"");
        System.out.println("ping frame: " + hex.formatHex(WebSocketProtocol.encode(WebSocketProtocol.OP_PING, new byte[0], null))
                + " | 300-byte text frame header: " + hex.formatHex(WebSocketProtocol.encode(WebSocketProtocol.OP_TEXT, new byte[300], null), 0, 4));
    }

    static void scaleOut() {
        header("5. Scaling out: 3 nodes, alice on node 0, bob on node 1, carol on node 2");
        for (boolean backplane : new boolean[]{false, true}) {
            ChatCluster cluster = new ChatCluster(3, backplane, 100);
            ChatCluster.Connection alice = cluster.connect("alice", 0);
            ChatCluster.Connection bob = cluster.connect("bob", 1);
            ChatCluster.Connection carol = cluster.connect("carol", 2);
            cluster.broadcast(alice, "standup in 5 min");
            System.out.printf("%-20s bob got %s, carol got %s%n", backplane ? "with Redis backplane:" : "no backplane:", bob.drain(), carol.drain());
        }
    }

    static void slowConsumer() {
        header("6. Slow consumer (outbox limit 50 messages)");
        ChatCluster cluster = new ChatCluster(1, false, 50);
        ChatCluster.Connection feed = cluster.connect("ticker", 0);
        ChatCluster.Connection fast = cluster.connect("desktop", 0);
        ChatCluster.Connection slow = cluster.connect("phone-on-train", 0);
        int fastReceived = 0;
        for (int i = 1; i <= 200; i++) {
            cluster.broadcast(feed, "tick " + i);
            if (i % 10 == 0) {
                fastReceived += fast.drain().size(); // desktop keeps up; the phone never drains
            }
        }
        System.out.printf("desktop received %d, phone disconnected: %s, slow consumers cut: %d%n",
                fastReceived, slow.closed(), cluster.slowConsumersDisconnected());
        System.out.println("Server memory stays bounded; the phone reconnects and resyncs (scenario 3).");
    }

    static Thread readInBackground(SseClient client, URI uri) {
        return Thread.ofVirtual().start(() -> {
            try {
                client.readUntilClosed(uri);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    static void await(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                throw new IllegalStateException("timed out waiting");
            }
            Thread.sleep(5);
        }
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }
}
