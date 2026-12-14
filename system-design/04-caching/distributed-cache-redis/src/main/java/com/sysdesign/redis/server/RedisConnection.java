package com.sysdesign.redis.server;

/**
 * One client connection. Replies come back as Java values: String (bulk), Long (integer),
 * List (array), null (nil) or {@link MiniRedis.Status}; error replies throw {@link RedisException}.
 */
public interface RedisConnection {

    Object call(String... args);
}
