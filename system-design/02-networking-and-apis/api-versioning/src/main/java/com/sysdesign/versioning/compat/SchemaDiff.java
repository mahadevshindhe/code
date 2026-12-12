package com.sysdesign.versioning.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Classifies schema changes the way tools like openapi-diff, oasdiff and buf breaking do.
 * The same change can be safe in a response and breaking in a request, so direction matters.
 */
public final class SchemaDiff {

    public enum Direction { RESPONSE, REQUEST }

    public enum Severity { SAFE, RISKY, BREAKING }

    public record Field(String type, boolean required, Set<String> enumValues) {
        public static Field of(String type, boolean required) {
            return new Field(type, required, Set.of());
        }

        public static Field ofEnum(boolean required, String... values) {
            return new Field("enum", required, Set.of(values));
        }
    }

    public record Change(Severity severity, String description) {
        @Override
        public String toString() {
            return severity + ": " + description;
        }
    }

    private SchemaDiff() {
    }

    public static List<Change> diff(Map<String, Field> before, Map<String, Field> after, Direction direction) {
        List<Change> changes = new ArrayList<>();
        Set<String> names = new TreeSet<>(before.keySet());
        names.addAll(after.keySet());
        boolean response = direction == Direction.RESPONSE;
        for (String name : names) {
            Field old = before.get(name);
            Field now = after.get(name);
            if (old == null) {
                if (response) {
                    changes.add(new Change(Severity.SAFE, "added response field '" + name + "' (tolerant readers ignore it)"));
                } else if (now.required()) {
                    changes.add(new Change(Severity.BREAKING, "new required request field '" + name + "': existing clients don't send it"));
                } else {
                    changes.add(new Change(Severity.SAFE, "added optional request field '" + name + "'"));
                }
            } else if (now == null) {
                changes.add(new Change(Severity.BREAKING, "removed " + (response ? "response" : "request") + " field '" + name + "'"));
            } else {
                compare(name, old, now, response, changes);
            }
        }
        return changes;
    }

    private static void compare(String name, Field old, Field now, boolean response, List<Change> changes) {
        if (!old.type().equals(now.type())) {
            changes.add(new Change(Severity.BREAKING, "'" + name + "' changed type " + old.type() + " -> " + now.type()));
            return;
        }
        if (old.required() && !now.required()) {
            changes.add(response
                    ? new Change(Severity.BREAKING, "response field '" + name + "' may now be missing; clients assume it is there")
                    : new Change(Severity.SAFE, "request field '" + name + "' is now optional"));
        } else if (!old.required() && now.required()) {
            changes.add(response
                    ? new Change(Severity.SAFE, "response field '" + name + "' is now always present")
                    : new Change(Severity.BREAKING, "request field '" + name + "' is now required"));
        }
        Set<String> added = new TreeSet<>(now.enumValues());
        added.removeAll(old.enumValues());
        Set<String> removed = new TreeSet<>(old.enumValues());
        removed.removeAll(now.enumValues());
        if (!added.isEmpty()) {
            changes.add(response
                    ? new Change(Severity.RISKY, "'" + name + "' can now return " + added + ": exhaustive switches in clients break")
                    : new Change(Severity.SAFE, "'" + name + "' now accepts " + added));
        }
        if (!removed.isEmpty()) {
            changes.add(response
                    ? new Change(Severity.SAFE, "'" + name + "' no longer returns " + removed)
                    : new Change(Severity.BREAKING, "'" + name + "' no longer accepts " + removed));
        }
    }

    public static Severity worst(List<Change> changes) {
        return changes.stream().map(Change::severity).max(Enum::compareTo).orElse(Severity.SAFE);
    }
}
