package com.sysdesign.grpc.lb;

import java.util.Random;

/**
 * Why gRPC behind an L4 load balancer goes wrong: HTTP/2 multiplexes every call on one long-lived
 * connection, and an L4 balancer only chooses a backend when a connection opens.
 */
public final class ConnectionPinning {

    private ConnectionPinning() {
    }

    /** L4: each client opens one connection to a random backend; every request follows its connection. */
    public static int[] connectionLevel(int clients, int backends, int requestsPerClient, Random random) {
        int[] load = new int[backends];
        for (int c = 0; c < clients; c++) {
            load[random.nextInt(backends)] += requestsPerClient;
        }
        return load;
    }

    /** L7 proxy (Envoy, Linkerd) or client-side round robin: each request picks a backend. */
    public static int[] requestLevel(int clients, int backends, int requestsPerClient) {
        int[] load = new int[backends];
        long request = 0;
        for (int c = 0; c < clients; c++) {
            for (int r = 0; r < requestsPerClient; r++) {
                load[(int) (request++ % backends)]++;
            }
        }
        return load;
    }
}
