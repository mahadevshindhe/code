package com.sysdesign.realtime.sse;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

/**
 * What the browser's EventSource does: read "field: value" lines, dispatch an event on a blank
 * line, remember the last id and send it back as Last-Event-ID when reconnecting.
 */
public final class SseClient implements AutoCloseable {

    public record Event(String id, String type, String data) {
    }

    private final HttpClient http = HttpClient.newHttpClient();
    private final List<Event> received = new CopyOnWriteArrayList<>();
    private volatile String lastEventId;

    /** Opens the stream and blocks until the server ends it. Call again to reconnect. */
    public void readUntilClosed(URI uri) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri).header("Accept", "text/event-stream");
        if (lastEventId != null) {
            request.header("Last-Event-ID", lastEventId);
        }
        HttpResponse<Stream<String>> response = http.send(request.build(), HttpResponse.BodyHandlers.ofLines());
        String id = null, type = null;
        StringBuilder data = new StringBuilder();
        try (Stream<String> lines = response.body()) {
            for (String line : (Iterable<String>) lines::iterator) {
                if (line.isEmpty()) {
                    if (!data.isEmpty()) {
                        received.add(new Event(id, type == null ? "message" : type, data.toString()));
                        if (id != null) {
                            lastEventId = id;
                        }
                    }
                    id = null;
                    type = null;
                    data.setLength(0);
                } else if (line.startsWith("id: ")) {
                    id = line.substring(4);
                } else if (line.startsWith("event: ")) {
                    type = line.substring(7);
                } else if (line.startsWith("data: ")) {
                    if (!data.isEmpty()) {
                        data.append('\n');
                    }
                    data.append(line.substring(6));
                }
                // "retry:" and ":" comment (heartbeat) lines are ignored here.
            }
        }
    }

    public List<Event> received() {
        return received;
    }

    @Override
    public void close() {
        http.close();
    }
}
