package com.sysdesign.versioning.tolerant;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Postel's law for API clients: be liberal in what you accept. A strict client (Jackson with
 * FAIL_ON_UNKNOWN_PROPERTIES) breaks on every additive server change; a tolerant reader takes the
 * fields it needs and ignores the rest.
 */
public final class ClientReaders {

    public record Customer(long id, String name, String tier) {
    }

    public static final class UnknownFieldException extends RuntimeException {
        public UnknownFieldException(Set<String> fields) {
            super("unknown fields " + fields);
        }
    }

    private static final Set<String> KNOWN = Set.of("id", "name", "tier");

    private ClientReaders() {
    }

    public static Customer strict(Map<String, Object> body) {
        Set<String> unknown = new TreeSet<>(body.keySet());
        unknown.removeAll(KNOWN);
        if (!unknown.isEmpty()) {
            throw new UnknownFieldException(unknown);
        }
        return tolerant(body);
    }

    /** Reads what it knows, defaults what is missing, and maps unknown enum values to a safe fallback. */
    public static Customer tolerant(Map<String, Object> body) {
        String safeTier = body.get("tier") instanceof String t && Set.of("STANDARD", "GOLD").contains(t) ? t : "STANDARD";
        return new Customer(((Number) body.get("id")).longValue(), (String) body.getOrDefault("name", ""), safeTier);
    }
}
