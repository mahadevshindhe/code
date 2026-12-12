package com.sysdesign.cap.cluster;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A set of nodes and the network between them. {@link #partition} cuts the network
 * into two sides that cannot talk to each other; {@link #heal} restores it.
 */
public class Cluster {

    private final Map<String, Node> nodes = new LinkedHashMap<>();
    private Set<String> sideA = Set.of(); // empty = no partition

    public Cluster(String... nodeIds) {
        for (String id : nodeIds) nodes.put(id, new Node(id));
    }

    public Node node(String id) {
        Node n = nodes.get(id);
        if (n == null) throw new IllegalArgumentException("unknown node " + id);
        return n;
    }

    public List<Node> nodes() { return List.copyOf(nodes.values()); }

    public int size() { return nodes.size(); }

    /** Nodes in {@code side} can only reach each other; all other nodes form the other side. */
    public void partition(Set<String> side) {
        side.forEach(this::node); // validate ids
        this.sideA = Set.copyOf(side);
    }

    public void heal() { this.sideA = Set.of(); }

    public boolean isPartitioned() { return !sideA.isEmpty(); }

    public boolean canReach(String from, String to) {
        return !isPartitioned() || sideA.contains(from) == sideA.contains(to);
    }

    /** Every node the given node can talk to, itself included. */
    public List<Node> reachableFrom(String from) {
        return nodes.values().stream().filter(n -> canReach(from, n.id())).toList();
    }
}
