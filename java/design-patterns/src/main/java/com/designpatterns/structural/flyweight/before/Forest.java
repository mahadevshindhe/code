package com.designpatterns.structural.flyweight.before;

import java.util.ArrayList;
import java.util.List;

/**
 * BEFORE: every tree carries its own copy of the heavy shared data
 * (name, color, texture). A million oaks hold a million identical textures.
 */
public class Forest {

    private final List<Tree> trees = new ArrayList<>();

    public void plantTree(int x, int y, String name, String color) {
        trees.add(new Tree(x, y, name, color, Texture.load(name)));
    }

    public int treeCount() {
        return trees.size();
    }

    /** How many texture objects are held in memory. */
    public long textureCount() {
        return trees.stream().map(Tree::texture).distinct().count();
    }
}

record Tree(int x, int y, String name, String color, Texture texture) { }

/** Heavy object. Identity equality on purpose: each load is a new allocation. */
final class Texture {
    private final byte[] pixels = new byte[10_000];

    static Texture load(String name) {
        return new Texture();
    }

    int size() { return pixels.length; }
}
