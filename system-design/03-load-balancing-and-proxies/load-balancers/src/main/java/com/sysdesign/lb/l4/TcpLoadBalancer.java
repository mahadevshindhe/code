package com.sysdesign.lb.l4;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A layer-4 (TCP) load balancer, like AWS NLB, HAProxy in tcp mode or kube-proxy: it picks a backend
 * when a connection opens and then just copies bytes. It never parses HTTP, so every request on a
 * kept-alive connection goes to the same backend.
 */
public final class TcpLoadBalancer implements AutoCloseable {

    private final ServerSocket listener;
    private final List<InetSocketAddress> backends;
    private final AtomicInteger next = new AtomicInteger();
    private final ConcurrentHashMap<InetSocketAddress, AtomicInteger> connections = new ConcurrentHashMap<>();
    private volatile boolean running = true;

    public TcpLoadBalancer(List<InetSocketAddress> backends) throws IOException {
        this.backends = List.copyOf(backends);
        listener = new ServerSocket(0, 50, java.net.InetAddress.getLoopbackAddress());
        Thread.ofVirtual().start(this::acceptLoop);
    }

    public int port() {
        return listener.getLocalPort();
    }

    /** TCP connections opened to each backend so far. */
    public int connectionsTo(InetSocketAddress backend) {
        return connections.getOrDefault(backend, new AtomicInteger()).get();
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket client = listener.accept();
                InetSocketAddress target = backends.get(Math.floorMod(next.getAndIncrement(), backends.size()));
                connections.computeIfAbsent(target, k -> new AtomicInteger()).incrementAndGet();
                Thread.ofVirtual().start(() -> splice(client, target));
            } catch (IOException e) {
                if (running) {
                    System.err.println("accept failed: " + e.getMessage());
                }
            }
        }
    }

    /** Copies bytes both ways until either side closes. */
    private static void splice(Socket client, InetSocketAddress target) {
        try (client; Socket upstream = new Socket(target.getAddress(), target.getPort())) {
            Thread toUpstream = Thread.ofVirtual().start(() -> copy(client, upstream));
            copy(upstream, client);
            toUpstream.join();
        } catch (IOException | InterruptedException e) {
            // Backend refused or the connection broke: the client sees a reset, as with a real L4 balancer.
        }
    }

    private static void copy(Socket from, Socket to) {
        try {
            // Don't close the streams here: that would close the whole socket; splice() closes both at the end.
            InputStream in = from.getInputStream();
            OutputStream out = to.getOutputStream();
            in.transferTo(out);
            to.shutdownOutput(); // pass the half-close along
        } catch (IOException ignored) {
            // one side went away; the other copy loop ends too
        }
    }

    @Override
    public void close() throws IOException {
        running = false;
        listener.close();
    }
}
