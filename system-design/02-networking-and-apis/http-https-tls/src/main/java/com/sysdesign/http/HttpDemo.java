package com.sysdesign.http;

import com.sun.net.httpserver.HttpsServer;
import com.sysdesign.http.caching.ConditionalGetServer;
import com.sysdesign.http.compression.Compression;
import com.sysdesign.http.handshake.HandshakeCost;
import com.sysdesign.http.handshake.HandshakeCost.Setup;
import com.sysdesign.http.reuse.ConnectionReuse;
import com.sysdesign.http.tls.TlsLab;

import javax.net.ssl.SSLContext;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Runs every HTTP/TLS scenario in order. */
public class HttpDemo {

    public static void main(String[] args) throws Exception {
        handshakes();
        connectionReuse();
        conditionalGet();
        compression();
        tls();
    }

    static void handshakes() {
        header("1. Round trips before the first byte (RTT = 100 ms, e.g. Mumbai to Frankfurt)");
        System.out.printf("%-18s %10s %22s %22s%n", "setup", "TTFB", "10 calls, new conn", "10 calls, kept alive");
        for (Setup s : Setup.values()) {
            System.out.printf("%-18s %8.0f ms %19.0f ms %19.0f ms%n", s,
                    HandshakeCost.timeToFirstByteMs(s, 100),
                    HandshakeCost.sequentialRequestsMs(s, 100, 10, false),
                    HandshakeCost.sequentialRequestsMs(s, 100, 10, true));
        }
    }

    static void connectionReuse() throws Exception {
        header("2. Keep-alive vs a new connection per request (real local server)");
        try (ConnectionReuse lab = new ConnectionReuse()) {
            lab.run(20, true); // warm up the JIT so the comparison is about connections
            for (boolean reuse : new boolean[]{false, true}) {
                ConnectionReuse.Result r = lab.run(200, reuse);
                System.out.printf("%-22s %d requests -> %3d TCP connections, %4d ms%n",
                        reuse ? "shared HttpClient:" : "new client per call:", r.requests(), r.tcpConnections(), r.elapsedMillis());
            }
            System.out.println("On localhost a handshake costs ~0.1 ms. At 100 ms RTT, the 199 extra handshakes would cost ~40 s (TLS 1.3).");
        }
    }

    static void conditionalGet() throws Exception {
        header("3. Conditional GET with ETag");
        String product = "{\"id\":42,\"name\":\"Laptop\",\"description\":\"" + "x".repeat(2000) + "\"}";
        try (ConditionalGetServer server = new ConditionalGetServer(product);
             HttpClient client = HttpClient.newHttpClient()) {
            HttpResponse<String> first = client.send(HttpRequest.newBuilder(server.uri()).build(), HttpResponse.BodyHandlers.ofString());
            String etag = first.headers().firstValue("ETag").orElseThrow();
            System.out.printf("first GET               -> %d, %d bytes, ETag %s%n", first.statusCode(), first.body().length(), etag);
            HttpResponse<String> again = client.send(HttpRequest.newBuilder(server.uri()).header("If-None-Match", etag).build(),
                    HttpResponse.BodyHandlers.ofString());
            System.out.printf("revalidate (unchanged)  -> %d, %d bytes%n", again.statusCode(), again.body().length());
            server.update(product.replace("Laptop", "Laptop Pro"));
            HttpResponse<String> changed = client.send(HttpRequest.newBuilder(server.uri()).header("If-None-Match", etag).build(),
                    HttpResponse.BodyHandlers.ofString());
            System.out.printf("revalidate (changed)    -> %d, %d bytes, new ETag %s%n",
                    changed.statusCode(), changed.body().length(), changed.headers().firstValue("ETag").orElseThrow());
        }
    }

    static void compression() {
        header("4. gzip: great for text, useless for compressed media");
        byte[] json = sampleJson().getBytes(StandardCharsets.UTF_8);
        byte[] random = new byte[json.length];
        new Random(1).nextBytes(random);
        System.out.printf("JSON list of 200 products: %,7d -> %,6d bytes (%.0f%% of original)%n",
                json.length, Compression.gzip(json).length, 100 * Compression.ratio(json));
        System.out.printf("random bytes (like JPEG):  %,7d -> %,6d bytes (%.0f%% of original)%n",
                random.length, Compression.gzip(random).length, 100 * Compression.ratio(random));
    }

    static String sampleJson() {
        return IntStream.range(0, 200)
                .mapToObj(i -> "{\"id\":" + i + ",\"name\":\"Product " + i + "\",\"category\":\"electronics\",\"inStock\":true,\"price\":" + (i * 7 % 500) + "}")
                .collect(Collectors.joining(",", "[", "]"));
    }

    static void tls() throws Exception {
        header("5. TLS: trust, hostname verification, mutual TLS");
        Path dir = Files.createTempDirectory("tls-demo");
        KeyStore serverId = TlsLab.selfSigned(dir, "localhost", "dns:localhost,ip:127.0.0.1");
        KeyStore wrongHostId = TlsLab.selfSigned(dir, "shop.example.com", "dns:shop.example.com");
        KeyStore clientId = TlsLab.selfSigned(dir, "order-service", "dns:order-service");

        SSLContext trustsServer = TlsLab.context(null, TlsLab.trustStoreFor(serverId, wrongHostId));
        HttpsServer server = TlsLab.startServer(TlsLab.context(serverId, null), false);
        HttpsServer wrongHost = TlsLab.startServer(TlsLab.context(wrongHostId, null), false);
        HttpsServer mtls = TlsLab.startServer(TlsLab.context(serverId, TlsLab.trustStoreFor(clientId)), true);
        try {
            TlsLab.Outcome ok = TlsLab.get(trustsServer, TlsLab.uri(server));
            System.out.printf("client trusts the cert    -> %d \"%s\" over %s, %s%n", ok.status(), ok.body(), ok.protocol(), ok.cipherSuite());
            attempt("JDK default trust store  ", SSLContext.getDefault(), TlsLab.uri(server));
            attempt("cert for another hostname", trustsServer, TlsLab.uri(wrongHost));
            attempt("mTLS, client has no cert ", trustsServer, TlsLab.uri(mtls));
            TlsLab.Outcome both = TlsLab.get(TlsLab.context(clientId, TlsLab.trustStoreFor(serverId)), TlsLab.uri(mtls));
            System.out.printf("mTLS, client presents cert -> %d \"%s\"%n", both.status(), both.body());
        } finally {
            server.stop(0);
            wrongHost.stop(0);
            mtls.stop(0);
        }
    }

    private static void attempt(String label, SSLContext context, java.net.URI uri) throws InterruptedException {
        try {
            TlsLab.get(context, uri);
            System.out.println(label + " -> unexpectedly succeeded");
        } catch (IOException e) {
            System.out.println(label + " -> rejected: " + TlsLab.rootMessage(e));
        }
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }
}
