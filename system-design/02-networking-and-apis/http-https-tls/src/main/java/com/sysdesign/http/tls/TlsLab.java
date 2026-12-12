package com.sysdesign.http.tls;

import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsExchange;
import com.sun.net.httpserver.HttpsParameters;
import com.sun.net.httpserver.HttpsServer;

import javax.net.ssl.KeyManager;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.concurrent.Executors;

/**
 * Real TLS on localhost with JDK classes only: self-signed certificates from keytool, an
 * HttpsServer, and an HttpClient with an explicit trust store. Covers trust, hostname
 * verification and mutual TLS (mTLS).
 */
public final class TlsLab {

    /** Demo-only password for throwaway keystores; real ones come from a secret store. */
    public static final char[] PASSWORD = "changeit".toCharArray();

    private TlsLab() {
    }

    public record Outcome(int status, String body, String protocol, String cipherSuite) {
    }

    /** Creates a PKCS12 keystore with a self-signed EC P-256 certificate, e.g. san = "dns:localhost,ip:127.0.0.1". */
    public static KeyStore selfSigned(Path dir, String name, String san) throws IOException, GeneralSecurityException {
        Path file = dir.resolve(name + ".p12");
        Path keytool = Path.of(System.getProperty("java.home"), "bin", "keytool");
        if (!Files.exists(keytool)) {
            keytool = Path.of(keytool + ".exe");
        }
        Process process = new ProcessBuilder(keytool.toString(), "-genkeypair", "-alias", name,
                "-keyalg", "EC", "-groupname", "secp256r1", "-dname", "CN=" + name, "-ext", "SAN=" + san,
                "-validity", "1", "-storetype", "PKCS12", "-keystore", file.toString(),
                "-storepass", new String(PASSWORD), "-keypass", new String(PASSWORD))
                .redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        try {
            if (process.waitFor() != 0) {
                throw new IOException("keytool failed: " + output);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        }
        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(file)) {
            keyStore.load(in, PASSWORD);
        }
        return keyStore;
    }

    /** A trust store with only the public certificates of the given identities, no private keys. */
    public static KeyStore trustStoreFor(KeyStore... identities) throws IOException, GeneralSecurityException {
        KeyStore trustStore = KeyStore.getInstance("PKCS12");
        trustStore.load(null, null);
        for (KeyStore identity : identities) {
            String alias = identity.aliases().nextElement();
            trustStore.setCertificateEntry(alias, identity.getCertificate(alias));
        }
        return trustStore;
    }

    /** identity = my certificate and key (null for none); trusted = whose certificates I accept (null for the JDK defaults). */
    public static SSLContext context(KeyStore identity, KeyStore trusted) throws GeneralSecurityException {
        KeyManager[] keyManagers = null;
        if (identity != null) {
            KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            kmf.init(identity, PASSWORD);
            keyManagers = kmf.getKeyManagers();
        }
        TrustManager[] trustManagers = null;
        if (trusted != null) {
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(trusted);
            trustManagers = tmf.getTrustManagers();
        }
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(keyManagers, trustManagers, null);
        return context;
    }

    /** HTTPS server answering "hello &lt;client&gt;"; with requireClientCert the client must present a trusted certificate. */
    public static HttpsServer startServer(SSLContext context, boolean requireClientCert) throws IOException {
        HttpsServer server = HttpsServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setHttpsConfigurator(new HttpsConfigurator(context) {
            @Override
            public void configure(HttpsParameters params) {
                SSLParameters parameters = context.getDefaultSSLParameters();
                parameters.setNeedClientAuth(requireClientCert);
                params.setSSLParameters(parameters);
            }
        });
        server.createContext("/", exchange -> {
            SSLSession session = ((HttpsExchange) exchange).getSSLSession();
            String caller = requireClientCert ? session.getPeerPrincipal().getName() : "anonymous";
            byte[] body = ("hello " + caller).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        return server;
    }

    public static URI uri(HttpsServer server) {
        return URI.create("https://127.0.0.1:" + server.getAddress().getPort() + "/");
    }

    /** GET over HTTPS; throws IOException (usually SSLHandshakeException) when trust or hostname checks fail. */
    public static Outcome get(SSLContext clientContext, URI uri) throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newBuilder().sslContext(clientContext).build()) {
            HttpResponse<String> response = client.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString());
            SSLSession session = response.sslSession().orElseThrow();
            return new Outcome(response.statusCode(), response.body(), session.getProtocol(), session.getCipherSuite());
        }
    }

    /** The innermost message of an exception chain: that is where TLS failures explain themselves. */
    public static String rootMessage(Throwable t) {
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return t.getClass().getSimpleName() + ": " + t.getMessage();
    }
}
