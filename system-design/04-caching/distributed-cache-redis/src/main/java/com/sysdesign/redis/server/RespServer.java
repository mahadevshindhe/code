package com.sysdesign.redis.server;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * MiniRedis over TCP, speaking RESP: try {@code redis-cli -p <port> SET hello world}.
 * One virtual thread per connection; commands still execute one at a time inside MiniRedis.
 */
public final class RespServer implements AutoCloseable {

    private final MiniRedis redis;
    private final ServerSocket serverSocket;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public RespServer(MiniRedis redis, int port) throws IOException {
        this.redis = redis;
        this.serverSocket = new ServerSocket(port, 128, InetAddress.getLoopbackAddress());
        executor.submit(this::acceptLoop);
    }

    public int port() {
        return serverSocket.getLocalPort();
    }

    private void acceptLoop() {
        while (!serverSocket.isClosed()) {
            try {
                Socket socket = serverSocket.accept();
                executor.submit(() -> serve(socket));
            } catch (IOException e) {
                return; // closed
            }
        }
    }

    private void serve(Socket socket) {
        MiniRedis.Session session = new MiniRedis.Session();
        try (socket) {
            socket.setTcpNoDelay(true); // as Redis does: small replies go out immediately
            InputStream in = new BufferedInputStream(socket.getInputStream());
            OutputStream out = new BufferedOutputStream(socket.getOutputStream());
            List<String> command;
            while ((command = Resp.readCommand(in)) != null) {
                Resp.writeReply(out, redis.execute(session, command));
                if (in.available() == 0) {
                    out.flush(); // flush once per batch of pipelined commands
                }
            }
            out.flush();
        } catch (IOException | RuntimeException e) {
            // client went away or sent garbage: drop the connection
        }
    }

    @Override
    public void close() throws IOException {
        serverSocket.close();
        executor.shutdownNow();
    }
}
