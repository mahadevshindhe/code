package com.sysdesign.realtime.fanout;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Chat over persistent connections on several server nodes. A connection lives on exactly one node,
 * so a message published on node 1 only reaches users on node 2 if the nodes share a backplane
 * (Redis pub/sub, Kafka, NATS). Each connection has a bounded outbox: a client that cannot keep up
 * is disconnected instead of growing server memory without limit.
 */
public final class ChatCluster {

    public final class Connection {
        private final String user;
        private final int node;
        private final ArrayDeque<String> outbox = new ArrayDeque<>();
        private boolean closed;

        private Connection(String user, int node) {
            this.user = user;
            this.node = node;
        }

        /** What the socket writer does when the client's network can take more data. */
        public synchronized List<String> drain() {
            List<String> messages = new ArrayList<>(outbox);
            outbox.clear();
            return messages;
        }

        public synchronized boolean closed() {
            return closed;
        }

        public String user() {
            return user;
        }

        private synchronized void deliver(String message) {
            if (closed) {
                return;
            }
            if (outbox.size() >= outboxCapacity) {
                closed = true; // slow consumer: cut it loose, it will reconnect and resync
                outbox.clear();
                slowConsumersDisconnected++;
                return;
            }
            outbox.add(message);
        }
    }

    private final int nodes;
    private final boolean backplane;
    private final int outboxCapacity;
    private final List<Connection> connections = new CopyOnWriteArrayList<>();
    private int backplaneMessages;
    private int slowConsumersDisconnected;

    public ChatCluster(int nodes, boolean backplane, int outboxCapacity) {
        this.nodes = nodes;
        this.backplane = backplane;
        this.outboxCapacity = outboxCapacity;
    }

    public Connection connect(String user, int node) {
        if (node < 0 || node >= nodes) {
            throw new IllegalArgumentException("no node " + node);
        }
        Connection c = new Connection(user, node);
        connections.add(c);
        return c;
    }

    /** The sender's node delivers locally, then (with a backplane) publishes once for every other node to deliver. */
    public void broadcast(Connection from, String text) {
        String message = from.user + ": " + text;
        deliverOn(from.node, message, from);
        if (backplane) {
            backplaneMessages++;
            for (int n = 0; n < nodes; n++) {
                if (n != from.node) {
                    deliverOn(n, message, from);
                }
            }
        }
    }

    private void deliverOn(int node, String message, Connection sender) {
        connections.stream().filter(c -> c.node == node && c != sender).forEach(c -> c.deliver(message));
    }

    public int backplaneMessages() {
        return backplaneMessages;
    }

    public synchronized int slowConsumersDisconnected() {
        return slowConsumersDisconnected;
    }
}
