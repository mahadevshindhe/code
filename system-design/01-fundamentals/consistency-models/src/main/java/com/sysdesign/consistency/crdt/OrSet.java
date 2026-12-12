package com.sysdesign.consistency.crdt;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Observed-Remove Set CRDT: a set that supports add and remove on any replica and merges without losing data.
 * <p>
 * Each add gets a unique tag. Remove deletes only the tags this replica has <i>seen</i>,
 * so a concurrent add on another replica (with a new tag) survives the merge: "add wins".
 * This is the shopping-cart fix for the item lost by last-write-wins in the CAP example.
 */
public class OrSet<E> {

    private final Map<E, Set<String>> addTags = new HashMap<>();
    private final Set<String> removedTags = new HashSet<>();

    public void add(E element) {
        addTags.computeIfAbsent(element, e -> new HashSet<>()).add(UUID.randomUUID().toString());
    }

    public void remove(E element) {
        Set<String> tags = addTags.get(element);
        if (tags != null) removedTags.addAll(tags);
    }

    public boolean contains(E element) {
        Set<String> tags = addTags.get(element);
        return tags != null && !removedTags.containsAll(tags);
    }

    public Set<E> elements() {
        return addTags.keySet().stream().filter(this::contains).collect(Collectors.toSet());
    }

    public void merge(OrSet<E> other) {
        other.addTags.forEach((e, tags) -> addTags.computeIfAbsent(e, k -> new HashSet<>()).addAll(tags));
        removedTags.addAll(other.removedTags);
    }

    /** Independent copy, standing in for state shipped to another replica. */
    public OrSet<E> copy() {
        OrSet<E> c = new OrSet<>();
        c.merge(this);
        return c;
    }
}
