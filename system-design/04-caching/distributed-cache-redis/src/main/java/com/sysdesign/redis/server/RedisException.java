package com.sysdesign.redis.server;

/** An error reply from the server (the RESP "-" type), such as "MOVED 1234 node-b" or "ERR wrong number of arguments". */
public class RedisException extends RuntimeException {

    public RedisException(String message) {
        super(message);
    }
}
