package com.sysdesign.versioning.api;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * One internal model, many external versions. The service always builds the newest representation;
 * each adapter knows how to turn version N into N-1. Requests for v1 run the chain backwards
 * (the approach Stripe describes for its dated API versions). Adding v3 means adding one adapter, not a v3 copy of every controller.
 */
public final class VersionAdapters {

    public static final int LATEST = 3;

    private record Downgrade(int from, String change, UnaryOperator<Map<String, Object>> apply) {
    }

    private static final List<Downgrade> CHAIN = List.of(
            new Downgrade(3, "v3 nests address fields into an 'address' object", body -> {
                Map<String, Object> out = new LinkedHashMap<>(body);
                @SuppressWarnings("unchecked")
                Map<String, Object> address = (Map<String, Object>) out.remove("address");
                out.put("city", address.get("city"));
                out.put("country", address.get("country"));
                return out;
            }),
            new Downgrade(2, "v2 split 'name' into 'firstName' and 'lastName'", body -> {
                Map<String, Object> out = new LinkedHashMap<>();
                body.forEach((k, v) -> {
                    if (k.equals("firstName")) {
                        out.put("name", v + " " + body.get("lastName"));
                    } else if (!k.equals("lastName")) {
                        out.put(k, v);
                    }
                });
                return out;
            }));

    private VersionAdapters() {
    }

    public static Map<String, Object> render(Map<String, Object> latest, int version) {
        Map<String, Object> body = latest;
        for (Downgrade d : CHAIN) {
            if (d.from() > version) {
                body = d.apply().apply(body);
            }
        }
        return body;
    }

    public static List<String> changelog() {
        return CHAIN.stream().map(Downgrade::change).toList();
    }
}
