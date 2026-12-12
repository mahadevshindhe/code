package com.sysdesign.realtime.sse;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Server-Sent Events over a plain HTTP response that never ends. Every event has an id and the
 * server keeps a bounded replay buffer, so a client reconnecting with Last-Event-ID gets what it
 * missed. If it fell further behind than the buffer, it is told to resync from the source of truth.
 */
public final class SseServer implements AutoCloseable {

    private record Event(long id, String type, String data) {
    }

    private static final Event DISCONNECT = new Event(-1, null, null);

    private final HttpServer server;
    private final int replayCapacity;
    private final Deque<Event> replay = new ArrayDeque<>();
    private final Set<BlockingQueue<Event>> connections = ConcurrentHashMap.newKeySet();
    private final Object lock = new Object();
    private long lastId;

    public SseServer(int replayCapacity) throws IOException {
        this.replayCapacity = replayCapacity;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/events", this::stream);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
    }

    public URI uri() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/events");
    }

    public void publish(String data) {
        synchronized (lock) {
            Event event = new Event(++lastId, null, data);
            replay.addLast(event);
            if (replay.size() > replayCapacity) {
                replay.removeFirst();
            }
            connections.forEach(q -> q.add(event));
        }
    }

    public int connectionCount() {
        return connections.size();
    }

    /** Simulates a deploy, an LB idle timeout or a network blip: every open stream is cut. */
    public void dropConnections() {
        connections.forEach(q -> q.add(DISCONNECT));
    }

    private void stream(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
        exchange.getResponseHeaders().set("Cache-Control", "no-cache");
        exchange.sendResponseHeaders(200, 0); // 0 = chunked, no Content-Length: the response stays open
        BlockingQueue<Event> queue = new LinkedBlockingQueue<>();
        String lastSeen = exchange.getRequestHeaders().getFirst("Last-Event-ID");
        synchronized (lock) {
            // Replay and subscribe atomically, so no event falls between the two.
            if (lastSeen != null) {
                long seen = Long.parseLong(lastSeen);
                long oldest = replay.isEmpty() ? lastId + 1 : replay.getFirst().id();
                if (seen < oldest - 1) {
                    queue.add(new Event(oldest - 1, "resync", "missed events " + (seen + 1) + ".." + (oldest - 1) + " are gone; reload state"));
                }
                replay.stream().filter(e -> e.id() > seen).forEach(queue::add);
            }
            connections.add(queue);
        }
        try (OutputStream out = exchange.getResponseBody()) {
            out.write("retry: 1000\n\n".getBytes(StandardCharsets.UTF_8)); // client reconnect delay
            out.flush();
            for (Event e = queue.take(); e != DISCONNECT; e = queue.take()) {
                String frame = "id: " + e.id() + "\n" + (e.type() == null ? "" : "event: " + e.type() + "\n") + "data: " + e.data() + "\n\n";
                out.write(frame.getBytes(StandardCharsets.UTF_8));
                out.flush();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException clientWentAway) {
            // Normal for streams: the client closed the tab or the network dropped.
        } finally {
            connections.remove(queue);
            exchange.close();
        }
    }

    @Override
    public void close() {
        dropConnections();
        server.stop(0);
    }
}
