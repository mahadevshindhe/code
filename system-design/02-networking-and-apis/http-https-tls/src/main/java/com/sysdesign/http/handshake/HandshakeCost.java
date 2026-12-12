package com.sysdesign.http.handshake;

/**
 * Round trips spent before the first response byte. Ignores server time and bandwidth: on a
 * long-distance link the round trips dominate, which is the whole point.
 */
public final class HandshakeCost {

    private HandshakeCost() {
    }

    public enum Setup {
        HTTP_TCP(1, 0),
        HTTPS_TLS12(1, 2),
        HTTPS_TLS13(1, 1),
        /** Resumed TLS 1.3 session: the request rides on the ClientHello (replayable, so GET only). */
        HTTPS_TLS13_0RTT(1, 0),
        /** HTTP/3: QUIC merges the transport and TLS 1.3 handshakes into one round trip. */
        HTTP3_QUIC(0, 1),
        HTTP3_QUIC_0RTT(0, 0);

        private final int transportRtts;
        private final int tlsRtts;

        Setup(int transportRtts, int tlsRtts) {
            this.transportRtts = transportRtts;
            this.tlsRtts = tlsRtts;
        }

        public int setupRtts() {
            return transportRtts + tlsRtts;
        }
    }

    /** Connection setup plus one request/response round trip. */
    public static double timeToFirstByteMs(Setup setup, double rttMs) {
        return (setup.setupRtts() + 1) * rttMs;
    }

    /** Time for {@code requests} sequential calls, either on one kept-alive connection or a new connection each. */
    public static double sequentialRequestsMs(Setup setup, double rttMs, int requests, boolean reuseConnection) {
        int handshakes = reuseConnection ? 1 : requests;
        return handshakes * setup.setupRtts() * rttMs + requests * rttMs;
    }
}
