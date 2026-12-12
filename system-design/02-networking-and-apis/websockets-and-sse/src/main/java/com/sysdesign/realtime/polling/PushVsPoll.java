package com.sysdesign.realtime.polling;

/**
 * Load and delay of the ways to get server updates to N clients, given how often each client
 * actually has a new event. Ignores network latency to keep the comparison about the model.
 */
public final class PushVsPoll {

    private PushVsPoll() {
    }

    /** requestsPerSec: HTTP requests the server handles; emptyShare: requests that returned nothing new. */
    public record Load(double requestsPerSec, double avgDelaySec, double emptyShare, long openConnections) {
    }

    /** Ask every {@code intervalSec}: delay is half an interval on average, most answers are empty. */
    public static Load shortPolling(long clients, double eventsPerClientPerSec, double intervalSec) {
        double requests = clients / intervalSec;
        double useful = Math.min(requests, clients * eventsPerClientPerSec);
        return new Load(requests, intervalSec / 2, 1 - useful / requests, 0);
    }

    /** The server holds each request until there is an event or {@code holdSec} passes; the client asks again at once. */
    public static Load longPolling(long clients, double eventsPerClientPerSec, double holdSec) {
        double perClient = eventsPerClientPerSec + 1 / holdSec; // one request per event plus one per empty timeout (approximation)
        double requests = clients * perClient;
        return new Load(requests, 0, (1 / holdSec) / perClient, clients);
    }

    /** SSE or WebSocket: one long-lived connection per client, messages only when there is news. */
    public static Load push(long clients) {
        return new Load(0, 0, 0, clients);
    }
}
