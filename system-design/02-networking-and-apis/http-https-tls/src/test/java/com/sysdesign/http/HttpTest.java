package com.sysdesign.http;

import com.sun.net.httpserver.HttpsServer;
import com.sysdesign.http.caching.ConditionalGetServer;
import com.sysdesign.http.compression.Compression;
import com.sysdesign.http.handshake.HandshakeCost;
import com.sysdesign.http.handshake.HandshakeCost.Setup;
import com.sysdesign.http.reuse.ConnectionReuse;
import com.sysdesign.http.tls.TlsLab;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.net.ssl.SSLContext;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class HttpTest {

    @Test
    void handshakeRoundTrips() {
        assertEquals(200, HandshakeCost.timeToFirstByteMs(Setup.HTTP_TCP, 100));
        assertEquals(400, HandshakeCost.timeToFirstByteMs(Setup.HTTPS_TLS12, 100));
        assertEquals(300, HandshakeCost.timeToFirstByteMs(Setup.HTTPS_TLS13, 100));
        assertEquals(200, HandshakeCost.timeToFirstByteMs(Setup.HTTP3_QUIC, 100));
        assertEquals(3000, HandshakeCost.sequentialRequestsMs(Setup.HTTPS_TLS13, 100, 10, false));
        assertEquals(1200, HandshakeCost.sequentialRequestsMs(Setup.HTTPS_TLS13, 100, 10, true));
    }

    @Test
    void sharedClientReusesOneConnection() throws Exception {
        try (ConnectionReuse lab = new ConnectionReuse()) {
            assertEquals(1, lab.run(20, true).tcpConnections());
            assertEquals(20, lab.run(20, false).tcpConnections());
        }
    }

    @Test
    void etagRevalidationReturns304UntilContentChanges() throws Exception {
        try (ConditionalGetServer server = new ConditionalGetServer("{\"v\":1}");
             HttpClient client = HttpClient.newHttpClient()) {
            HttpResponse<String> first = client.send(HttpRequest.newBuilder(server.uri()).build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, first.statusCode());
            String etag = first.headers().firstValue("ETag").orElseThrow();

            HttpRequest revalidate = HttpRequest.newBuilder(server.uri()).header("If-None-Match", etag).build();
            HttpResponse<String> notModified = client.send(revalidate, HttpResponse.BodyHandlers.ofString());
            assertEquals(304, notModified.statusCode());
            assertEquals("", notModified.body());

            server.update("{\"v\":2}");
            HttpResponse<String> changed = client.send(revalidate, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, changed.statusCode());
            assertNotEquals(etag, changed.headers().firstValue("ETag").orElseThrow());
        }
    }

    @Test
    void gzipShrinksTextButNotRandomBytes() {
        byte[] json = "{\"name\":\"product\",\"category\":\"electronics\"},".repeat(500).getBytes(StandardCharsets.UTF_8);
        byte[] random = new byte[json.length];
        new Random(7).nextBytes(random);
        assertTrue(Compression.ratio(json) < 0.05);
        assertTrue(Compression.ratio(random) > 1.0, "already-random data grows slightly");
    }

    @Test
    void tlsTrustHostnameAndMutualAuth(@TempDir Path dir) throws Exception {
        KeyStore serverId = TlsLab.selfSigned(dir, "localhost", "dns:localhost,ip:127.0.0.1");
        KeyStore wrongHostId = TlsLab.selfSigned(dir, "shop.example.com", "dns:shop.example.com");
        KeyStore clientId = TlsLab.selfSigned(dir, "order-service", "dns:order-service");
        SSLContext trusting = TlsLab.context(null, TlsLab.trustStoreFor(serverId, wrongHostId));

        HttpsServer server = TlsLab.startServer(TlsLab.context(serverId, null), false);
        HttpsServer wrongHost = TlsLab.startServer(TlsLab.context(wrongHostId, null), false);
        HttpsServer mtls = TlsLab.startServer(TlsLab.context(serverId, TlsLab.trustStoreFor(clientId)), true);
        try {
            TlsLab.Outcome ok = TlsLab.get(trusting, TlsLab.uri(server));
            assertEquals("hello anonymous", ok.body());
            assertEquals("TLSv1.3", ok.protocol());

            assertThrows(IOException.class, () -> TlsLab.get(SSLContext.getDefault(), TlsLab.uri(server)), "self-signed is not in the JDK trust store");
            IOException mismatch = assertThrows(IOException.class, () -> TlsLab.get(trusting, TlsLab.uri(wrongHost)));
            assertTrue(TlsLab.rootMessage(mismatch).contains("127.0.0.1"), TlsLab.rootMessage(mismatch));
            assertThrows(IOException.class, () -> TlsLab.get(trusting, TlsLab.uri(mtls)), "mTLS requires a client certificate");

            TlsLab.Outcome mutual = TlsLab.get(TlsLab.context(clientId, TlsLab.trustStoreFor(serverId)), TlsLab.uri(mtls));
            assertEquals("hello CN=order-service", mutual.body());
        } finally {
            server.stop(0);
            wrongHost.stop(0);
            mtls.stop(0);
        }
    }
}
