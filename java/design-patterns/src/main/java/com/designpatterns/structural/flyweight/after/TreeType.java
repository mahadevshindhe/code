package com.designpatterns.structural.flyweight.after;

/**
 * The flyweight: intrinsic (shared, immutable) state of a tree.
 * Position is extrinsic and passed in from outside.
 */
public final class TreeType {

    private final String name;
    private final String color;
    private final Texture texture;

    TreeType(String name, String color, Texture texture) {
        this.name = name;
        this.color = color;
        this.texture = texture;
    }

    Texture texture() { return texture; }

    public String draw(int x, int y) {
        return color + " " + name + " at (" + x + "," + y + ")";
    }
}

/** Heavy object. Identity equality on purpose: each load is a new allocation. */
final class Texture {
    private final byte[] pixels = new byte[10_000];

    static Texture load(String name) {
        return new Texture();
    }

    int size() { return pixels.length; }
}
