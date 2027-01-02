package com.trees.labs;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/** Prefix tree. Lookups cost O(length of the word), whatever the number of words stored. */
public final class Lab13Trie {

    private static final class Node {
        final TreeMap<Character, Node> children = new TreeMap<>(); // sorted, so autocomplete is alphabetical
        boolean word;
    }

    private final Node root = new Node();

    public void add(String word) {
        Node n = root;
        for (char c : word.toCharArray()) n = n.children.computeIfAbsent(c, k -> new Node());
        n.word = true;
    }

    public boolean contains(String word) {
        Node n = find(word);
        return n != null && n.word;
    }

    /** Also drops nodes that no longer lead to a word. Returns false if the word was absent. */
    public boolean remove(String word) {
        if (!contains(word)) return false;
        remove(root, word, 0);
        return true;
    }

    /** Up to limit words that start with prefix, in alphabetical order. Stop as soon as limit is reached. */
    public List<String> autocomplete(String prefix, int limit) {
        List<String> out = new ArrayList<>();
        Node start = find(prefix);
        if (start != null) collect(start, new StringBuilder(prefix), limit, out);
        return out;
    }

    private Node find(String prefix) {
        Node n = root;
        for (int i = 0; i < prefix.length() && n != null; i++) n = n.children.get(prefix.charAt(i));
        return n;
    }

    /** Returns true if n is now useless and its parent should drop it. */
    private boolean remove(Node n, String word, int depth) {
        if (depth == word.length()) {
            n.word = false;
        } else if (remove(n.children.get(word.charAt(depth)), word, depth + 1)) {
            n.children.remove(word.charAt(depth));
        }
        return !n.word && n.children.isEmpty();
    }

    private void collect(Node n, StringBuilder path, int limit, List<String> out) {
        if (out.size() >= limit) return;
        if (n.word) out.add(path.toString());
        n.children.forEach((c, child) -> {
            path.append(c);
            collect(child, path, limit, out);
            path.setLength(path.length() - 1);
        });
    }

    /** Given: number of nodes including the root. Used by the tests. */
    int nodeCount() {
        return nodeCount(root);
    }

    private static int nodeCount(Node n) {
        int count = 1;
        for (Node child : n.children.values()) count += nodeCount(child);
        return count;
    }
}
