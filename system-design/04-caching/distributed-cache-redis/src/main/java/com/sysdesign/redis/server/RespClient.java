package com.sysdesign.redis.server;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

/** A minimal Redis client: one connection, request/response or pipelined. Not thread-safe, like a Jedis connection. */
public final class RespClient implements RedisConnection, AutoCloseable {

    private final Socket socket;
    private final InputStream in;
    private final OutputStream out;

    public RespClient(int port) throws IOException {
        socket = new Socket(InetAddress.getLoopbackAddress(), port);
        socket.setTcpNoDelay(true);
        in = new BufferedInputStream(socket.getInputStream());
        out = new BufferedOutputStream(socket.getOutputStream());
    }

    @Override
    public Object call(String... args) {
        try {
            Resp.writeCommand(out, args);
            out.flush();
            return unwrap(Resp.readReply(in));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Sends every command, then reads every reply: one network round trip instead of N. */
    public List<Object> pipeline(List<String[]> commands) {
        try {
            for (String[] c : commands) {
                Resp.writeCommand(out, c);
            }
            out.flush();
            List<Object> replies = new ArrayList<>(commands.size());
            for (int i = 0; i < commands.size(); i++) {
                replies.add(Resp.readReply(in)); // errors stay in the list, like Jedis's syncAndReturnAll
            }
            return replies;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Object unwrap(Object reply) {
        if (reply instanceof RedisException e) {
            throw e;
        }
        return reply;
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }
}
