package com.example.tikalabs.lab08;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.apache.tika.server.core.TikaServerCli;

/** Runs tika-server in its own JVM on a free local port, from this module's classpath. */
final class LocalTikaServer implements AutoCloseable {

    private static final long STARTUP_SECONDS = 180; // a cold start on a busy laptop can pass 60 s

    private final Process process;
    private final Path log;
    private final URI baseUri;

    LocalTikaServer() throws IOException, InterruptedException {
        int port;
        // shortcut: another process could take the port before the server binds, fine for a lab
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        baseUri = URI.create("http://localhost:" + port);
        log = Files.createTempFile("tika-server", ".log");
        // The classpath is longer than Windows allows on a command line, so it goes in an @argfile.
        Path argFile = Files.createTempFile("tika-server", ".args");
        Files.writeString(argFile, "-cp \"" + System.getProperty("java.class.path").replace('\\', '/') + "\"");

        // Every /tika and /rmeta request is parsed in a fork that fetches through the file-system
        // plugin. A normal install ships that plugin as a zip; here it is already on the classpath.
        Path config = Files.createTempFile("tika-server", ".json");
        Files.writeString(config, """
                { "pipes": { "numClients": 1, "forkedJvmArgs": ["-Xmx512m", "-Dtika.plugins.classpath=true"] } }
                """);

        // Not deleted in close(): Windows can still have the log locked just after the server dies.
        for (Path file : List.of(log, argFile, config)) {
            file.toFile().deleteOnExit();
        }

        process = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "@" + argFile, TikaServerCli.class.getName(),
                "-c", config.toString(), "-h", "localhost", "-p", Integer.toString(port))
                .redirectErrorStream(true)
                .redirectOutput(log.toFile())
                .start();
        awaitReady();
    }

    URI baseUri() {
        return baseUri;
    }

    private void awaitReady() throws IOException, InterruptedException {
        TikaServerClient client = new TikaServerClient(baseUri);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(STARTUP_SECONDS);
        while (System.nanoTime() < deadline && process.isAlive()) {
            try {
                client.version();
                return;
            } catch (IOException notUpYet) {
                Thread.sleep(200);
            }
        }
        String output = Files.readString(log);
        close();
        throw new IOException("tika-server did not start:\n" + output);
    }

    @Override
    public void close() {
        // The server forks its own parser JVMs, so note them before stopping the parent.
        List<ProcessHandle> children = process.descendants().toList();
        process.destroy();
        try {
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly().waitFor();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        children.forEach(ProcessHandle::destroyForcibly);
    }
}
