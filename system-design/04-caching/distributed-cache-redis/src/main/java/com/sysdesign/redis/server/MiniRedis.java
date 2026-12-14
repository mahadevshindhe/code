package com.sysdesign.redis.server;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A small subset of Redis: strings with TTLs, INCR, and optimistic transactions (WATCH/MULTI/EXEC).
 * Every command runs under one lock, one at a time, like Redis's single-threaded command loop:
 * each command is atomic, and one slow command delays everybody.
 */
public final class MiniRedis {

    /** A status reply such as +OK or +PONG. */
    public record Status(String text) {
    }

    public static final Status OK = new Status("OK");

    private record Value(String data, long expiresAtMillis) {
    }

    /** Per-connection state: watched keys and the queued transaction. */
    public static final class Session {
        private final Map<String, Long> watched = new HashMap<>();
        private List<List<String>> queued;
    }

    private static final Set<String> WRITE_COMMANDS = Set.of("SET", "DEL", "INCR", "EXPIRE", "PEXPIRE");

    private final Clock clock;
    private final Map<String, Value> data = new HashMap<>();
    private final Map<String, Long> versions = new HashMap<>(); // kept after DEL so WATCH notices deletes
    private long versionSeq;
    private Consumer<List<String>> replicationListener = cmd -> { };

    public MiniRedis(Clock clock) {
        this.clock = clock;
    }

    /** Called with every successful write, in order: the replication stream. */
    public synchronized void onWrite(Consumer<List<String>> listener) {
        this.replicationListener = listener;
    }

    /** An in-process connection with its own session (the TCP server gives each socket one too). */
    public RedisConnection connect() {
        Session session = new Session();
        return args -> {
            Object reply = execute(session, List.of(args));
            if (reply instanceof RedisException e) {
                throw new RedisException(e.getMessage());
            }
            return reply;
        };
    }

    /** Returns the reply; error replies are returned (not thrown) as RedisException values. */
    public synchronized Object execute(Session s, List<String> args) {
        if (args.isEmpty()) {
            return new RedisException("ERR empty command");
        }
        String cmd = args.getFirst().toUpperCase(Locale.ROOT);
        if (s.queued != null && !Set.of("EXEC", "DISCARD", "MULTI", "WATCH").contains(cmd)) {
            s.queued.add(args);
            return new Status("QUEUED");
        }
        try {
            Object reply = run(s, cmd, args);
            if (WRITE_COMMANDS.contains(cmd) && reply != null && !(reply instanceof RedisException)) {
                replicationListener.accept(args);
            }
            return reply;
        } catch (RedisException e) {
            return e;
        }
    }

    private Object run(Session s, String cmd, List<String> a) {
        return switch (cmd) {
            case "PING" -> new Status("PONG");
            case "GET" -> { arity(a, 2); yield get(a.get(1)); }
            case "MGET" -> { arity(a, -2); yield a.subList(1, a.size()).stream().map(this::get).toList(); }
            case "SET" -> set(a);
            case "DEL" -> {
                arity(a, -2);
                long n = 0;
                for (String k : a.subList(1, a.size())) {
                    if (get(k) != null) {
                        data.remove(k);
                        touch(k);
                        n++;
                    }
                }
                yield n;
            }
            case "EXISTS" -> { arity(a, -2); yield a.subList(1, a.size()).stream().filter(k -> get(k) != null).count(); }
            case "INCR" -> {
                arity(a, 2);
                String cur = get(a.get(1));
                long n;
                try {
                    n = cur == null ? 1 : Math.addExact(Long.parseLong(cur), 1);
                } catch (NumberFormatException | ArithmeticException e) {
                    throw new RedisException("ERR value is not an integer or out of range");
                }
                Value old = data.get(a.get(1));
                data.put(a.get(1), new Value(Long.toString(n), old == null ? 0 : old.expiresAtMillis()));
                touch(a.get(1));
                yield n;
            }
            case "EXPIRE", "PEXPIRE" -> {
                arity(a, 3);
                String cur = get(a.get(1));
                if (cur == null) {
                    yield 0L;
                }
                long ms = parseLong(a.get(2)) * (cmd.equals("EXPIRE") ? 1000 : 1);
                data.put(a.get(1), new Value(cur, now() + ms));
                touch(a.get(1));
                yield 1L;
            }
            case "TTL", "PTTL" -> {
                arity(a, 2);
                if (get(a.get(1)) == null) {
                    yield -2L;
                }
                long at = data.get(a.get(1)).expiresAtMillis();
                if (at == 0) {
                    yield -1L;
                }
                long ms = at - now();
                yield cmd.equals("TTL") ? (ms + 999) / 1000 : ms;
            }
            case "WATCH" -> {
                arity(a, -2);
                if (s.queued != null) {
                    throw new RedisException("ERR WATCH inside MULTI is not allowed");
                }
                for (String k : a.subList(1, a.size())) {
                    get(k); // expire first, so an expiry before WATCH doesn't count as a change
                    s.watched.put(k, versions.getOrDefault(k, 0L));
                }
                yield OK;
            }
            case "UNWATCH" -> { s.watched.clear(); yield OK; }
            case "MULTI" -> {
                if (s.queued != null) {
                    throw new RedisException("ERR MULTI calls can not be nested");
                }
                s.queued = new ArrayList<>();
                yield OK;
            }
            case "DISCARD" -> {
                if (s.queued == null) {
                    throw new RedisException("ERR DISCARD without MULTI");
                }
                s.queued = null;
                s.watched.clear();
                yield OK;
            }
            case "EXEC" -> exec(s);
            default -> throw new RedisException("ERR unknown command '" + a.getFirst() + "'");
        };
    }

    private Object exec(Session s) {
        if (s.queued == null) {
            throw new RedisException("ERR EXEC without MULTI");
        }
        List<List<String>> queued = s.queued;
        s.queued = null;
        boolean changed = s.watched.entrySet().stream().anyMatch(w -> {
            get(w.getKey());
            return !versions.getOrDefault(w.getKey(), 0L).equals(w.getValue());
        });
        s.watched.clear();
        if (changed) {
            return null; // a watched key changed: nothing runs, the client retries
        }
        List<Object> replies = new ArrayList<>();
        for (List<String> c : queued) {
            replies.add(execute(s, c));
        }
        return replies;
    }

    private Object set(List<String> a) {
        arity(a, -3);
        String key = a.get(1);
        long expiresAt = 0;
        boolean nx = false, xx = false;
        for (int i = 3; i < a.size(); i++) {
            switch (a.get(i).toUpperCase(Locale.ROOT)) {
                case "NX" -> nx = true;
                case "XX" -> xx = true;
                case "EX" -> expiresAt = now() + 1000 * positive(a, ++i);
                case "PX" -> expiresAt = now() + positive(a, ++i);
                default -> throw new RedisException("ERR syntax error");
            }
        }
        boolean exists = get(key) != null;
        if ((nx && exists) || (xx && !exists)) {
            return null;
        }
        data.put(key, new Value(a.get(2), expiresAt));
        touch(key);
        return OK;
    }

    private String get(String key) {
        Value v = data.get(key);
        if (v != null && v.expiresAtMillis() != 0 && now() >= v.expiresAtMillis()) {
            data.remove(key); // lazy expiry
            touch(key);
            return null;
        }
        return v == null ? null : v.data();
    }

    private void touch(String key) {
        versions.put(key, ++versionSeq);
    }

    private long now() {
        return clock.millis();
    }

    private static long positive(List<String> a, int i) {
        if (i >= a.size()) {
            throw new RedisException("ERR syntax error");
        }
        long n = parseLong(a.get(i));
        if (n <= 0) {
            throw new RedisException("ERR invalid expire time in 'set' command");
        }
        return n;
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            throw new RedisException("ERR value is not an integer or out of range");
        }
    }

    /** n > 0: exactly n args; n < 0: at least -n args (Redis's own arity convention). */
    private static void arity(List<String> a, int n) {
        if (n > 0 ? a.size() != n : a.size() < -n) {
            throw new RedisException("ERR wrong number of arguments for '" + a.getFirst().toLowerCase(Locale.ROOT) + "' command");
        }
    }

    /** The keys a command touches, for cluster slot routing. */
    public static List<String> keysOf(List<String> args) {
        String cmd = args.getFirst().toUpperCase(Locale.ROOT);
        return switch (cmd) {
            case "GET", "SET", "INCR", "EXPIRE", "PEXPIRE", "TTL", "PTTL" -> args.size() > 1 ? List.of(args.get(1)) : List.of();
            case "MGET", "DEL", "EXISTS", "WATCH" -> args.subList(1, args.size());
            default -> List.of();
        };
    }

    public synchronized int dbSize() {
        return keys().size();
    }

    /** Snapshot of live keys, used when migrating a cluster slot. */
    public synchronized List<String> keys() {
        return new ArrayList<>(data.keySet()).stream().filter(k -> get(k) != null).toList();
    }
}
