package com.sysdesign.hashing;

import java.util.List;

/** hash(key) mod N: perfectly balanced, but changing N moves almost every key. */
public final class ModuloRouter {

    private final List<String> nodes;

    public ModuloRouter(List<String> nodes) {
        this.nodes = List.copyOf(nodes);
    }

    public String nodeFor(String key) {
        return nodes.get((int) Math.floorMod(Hashing.hash64(key), (long) nodes.size()));
    }
}
