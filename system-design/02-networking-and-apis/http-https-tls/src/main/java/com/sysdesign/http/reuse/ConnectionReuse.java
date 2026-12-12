package com.sysdesign.http.reuse;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

/**
 * Keep-alive vs a new connection per request, measured on a real local HTTP server.
 * The server counts distinct client ports: one port = one TCP connection.
 */
public final class ConnectionReuse implements AutoCloseable {

    public record Result(int requests, int tcpConnections, long elapsedMillis) {
    }

    private final HttpServer server;
    private final Set<Integer> clientPorts = ConcurrentHashMap.newKeySet();
    private final URI uri;

    public ConnectionReuse() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ping", exchange -> {
            clientPorts.add(exchange.getRemoteAddress().getPort());
            byte[] body = "pong".getBytes();
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/ping");
    }

    /** Sends sequential requests; {@code reuse=false} builds and closes a client per request, like a naive caller. */
    public Result run(int requests, boolean reuse) throws IOException, InterruptedException {
        clientPorts.clear();
        long start = System.nanoTime();
        if (reuse) {
            try (HttpClient client = newClient()) {
                for (int i = 0; i < requests; i++) {
                    send(client);
                }
            }
        } else {
            for (int i = 0; i < requests; i++) {
                try (HttpClient client = newClient()) {
                    send(client);
                }
            }
        }
        return new Result(requests, clientPorts.size(), (System.nanoTime() - start) / 1_000_000);
    }

    private static HttpClient newClient() {
        return HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    }

    private void send(HttpClient client) throws IOException, InterruptedException {
        HttpResponse<String> response = client.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("unexpected status " + response.statusCode());
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
