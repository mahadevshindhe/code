package com.sysdesign.urlshortener;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Counts clicks in a Redis hash and saves them to PostgreSQL in batches, instead of one UPDATE per redirect. */
@Component
public class ClickCounter {

    private static final Logger log = LoggerFactory.getLogger(ClickCounter.class);
    private static final String KEY = "clicks";

    /** Read and clear in one atomic step, so clicks are never taken twice when several instances flush. */
    // shortcut: takes the whole hash at once, split it by code if millions of links are clicked per interval
    @SuppressWarnings("rawtypes")
    private static final RedisScript<List> TAKE_ALL = RedisScript.of("""
            local clicks = redis.call('HGETALL', KEYS[1])
            redis.call('DEL', KEYS[1])
            return clicks
            """, List.class);

    private final StringRedisTemplate redis;
    private final LinkRepository links;

    public ClickCounter(StringRedisTemplate redis, LinkRepository links) {
        this.redis = redis;
        this.links = links;
    }

    /** Never fails the redirect: a lost click is better than a broken link. */
    public void record(String code) {
        try {
            redis.opsForHash().increment(KEY, code, 1);
        } catch (DataAccessException e) {
            log.warn("Click on {} not counted, Redis unavailable: {}", code, e.getMessage());
        }
    }

    @Scheduled(fixedDelayString = "${app.click-flush-ms}")
    public void flush() {
        Map<String, Long> taken;
        try {
            taken = takeAll();
        } catch (DataAccessException e) {
            log.warn("Click flush skipped, Redis unavailable: {}", e.getMessage());
            return;
        }
        if (taken.isEmpty()) {
            return;
        }
        try {
            links.addClicks(taken);
        } catch (RuntimeException e) {
            taken.forEach((code, count) -> redis.opsForHash().increment(KEY, code, count));
            throw e;
        }
    }

    private Map<String, Long> takeAll() {
        List<?> flat = redis.execute(TAKE_ALL, List.of(KEY)); // [code, count, code, count, ...]
        Map<String, Long> result = new HashMap<>();
        for (int i = 0; i < flat.size(); i += 2) {
            result.put((String) flat.get(i), Long.valueOf((String) flat.get(i + 1)));
        }
        return result;
    }
}
