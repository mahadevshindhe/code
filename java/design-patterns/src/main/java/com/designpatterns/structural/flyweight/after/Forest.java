package com.designpatterns.structural.flyweight.after;

import java.util.ArrayList;
import java.util.List;

/**
 * AFTER: each tree stores only its coordinates plus a reference to a shared
 * {@link TreeType}. Textures are held once per type, not once per tree.
 */
public class Forest {

    private final TreeFactory factory = new TreeFactory();
    private final List<Tree> trees = new ArrayList<>();

    public void plantTree(int x, int y, String name, String color) {
        trees.add(new Tree(x, y, factory.get(name, color)));
    }

    public int treeCount() {
        return trees.size();
    }

    public long textureCount() {
        return trees.stream().map(t -> t.type().texture()).distinct().count();
    }

    public List<String> draw() {
        return trees.stream().map(t -> t.type().draw(t.x(), t.y())).toList();
    }
}

/** Context object: extrinsic state + flyweight reference. */
record Tree(int x, int y, TreeType type) { }
