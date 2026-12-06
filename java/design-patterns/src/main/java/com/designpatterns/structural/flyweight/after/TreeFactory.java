package com.designpatterns.structural.flyweight.after;

import java.util.HashMap;
import java.util.Map;

/** Hands out a shared {@link TreeType} per (name, color), creating it once. */
public class TreeFactory {

    private final Map<String, TreeType> cache = new HashMap<>();

    public TreeType get(String name, String color) {
        return cache.computeIfAbsent(name + "|" + color,
                key -> new TreeType(name, color, Texture.load(name)));
    }

    public int typeCount() {
        return cache.size();
    }
}
