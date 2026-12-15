package com.sysdesign.indexing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * B+ tree as used by PostgreSQL, InnoDB and most relational indexes: values live only in leaves,
 * leaves are chained for range scans, and every node is one page. {@link #pageReads} counts nodes
 * visited, the unit that costs a disk or buffer-pool access.
 */
public final class BPlusTree<K extends Comparable<K>, V> {

    private abstract class Node {
        final List<K> keys = new ArrayList<>();
    }

    private final class Leaf extends Node {
        final List<V> values = new ArrayList<>();
        Leaf next;
    }

    /** children.get(i) holds keys below keys.get(i); children.get(i + 1) holds keys from keys.get(i) up. */
    private final class Inner extends Node {
        final List<Node> children = new ArrayList<>();
    }

    private final class Split {
        final K separator;
        final Node right;

        Split(K separator, Node right) {
            this.separator = separator;
            this.right = right;
        }
    }

    private final int maxKeys;
    private Node root = new Leaf();
    private int size;

    public long pageReads;
    public long splits;

    /** @param maxKeys keys per page; a real 8 KB page with 8-byte keys holds a few hundred */
    public BPlusTree(int maxKeys) {
        if (maxKeys < 3) {
            throw new IllegalArgumentException("maxKeys must be at least 3");
        }
        this.maxKeys = maxKeys;
    }

    public V get(K key) {
        Leaf leaf = findLeaf(key);
        int i = Collections.binarySearch(leaf.keys, key);
        return i >= 0 ? leaf.values.get(i) : null;
    }

    public void put(K key, V value) {
        Split s = insert(root, key, value);
        if (s != null) { // root split: the only way the tree grows taller
            Inner newRoot = new Inner();
            newRoot.keys.add(s.separator);
            newRoot.children.add(root);
            newRoot.children.add(s.right);
            root = newRoot;
        }
    }

    /** Keys in [from, toExclusive): descend once, then follow the leaf chain. */
    public List<V> range(K from, K toExclusive) {
        List<V> out = new ArrayList<>();
        Leaf leaf = findLeaf(from);
        while (leaf != null) {
            for (int i = 0; i < leaf.keys.size(); i++) {
                K k = leaf.keys.get(i);
                if (k.compareTo(toExclusive) >= 0) {
                    return out;
                }
                if (k.compareTo(from) >= 0) {
                    out.add(leaf.values.get(i));
                }
            }
            leaf = leaf.next;
            if (leaf != null) {
                pageReads++;
            }
        }
        return out;
    }

    public int height() {
        int h = 1;
        for (Node n = root; n instanceof Inner in; n = in.children.get(0)) {
            h++;
        }
        return h;
    }

    public int size() {
        return size;
    }

    private Leaf findLeaf(K key) {
        Node n = root;
        pageReads++;
        while (n instanceof Inner in) {
            n = in.children.get(childIndex(in, key));
            pageReads++;
        }
        return (Leaf) n;
    }

    private int childIndex(Inner in, K key) {
        int i = Collections.binarySearch(in.keys, key);
        return i >= 0 ? i + 1 : -i - 1;
    }

    private Split insert(Node n, K key, V value) {
        if (n instanceof Leaf leaf) {
            int i = Collections.binarySearch(leaf.keys, key);
            if (i >= 0) {
                leaf.values.set(i, value);
                return null;
            }
            leaf.keys.add(-i - 1, key);
            leaf.values.add(-i - 1, value);
            size++;
            if (leaf.keys.size() <= maxKeys) {
                return null;
            }
            splits++;
            int mid = leaf.keys.size() / 2;
            Leaf right = new Leaf();
            right.keys.addAll(leaf.keys.subList(mid, leaf.keys.size()));
            right.values.addAll(leaf.values.subList(mid, leaf.values.size()));
            leaf.keys.subList(mid, leaf.keys.size()).clear();
            leaf.values.subList(mid, leaf.values.size()).clear();
            right.next = leaf.next;
            leaf.next = right;
            return new Split(right.keys.get(0), right); // leaf split copies the first right key up
        }
        Inner in = (Inner) n;
        int ci = childIndex(in, key);
        Split s = insert(in.children.get(ci), key, value);
        if (s == null) {
            return null;
        }
        in.keys.add(ci, s.separator);
        in.children.add(ci + 1, s.right);
        if (in.keys.size() <= maxKeys) {
            return null;
        }
        splits++;
        int mid = in.keys.size() / 2;
        K separator = in.keys.get(mid); // inner split moves the middle key up
        Inner right = new Inner();
        right.keys.addAll(in.keys.subList(mid + 1, in.keys.size()));
        right.children.addAll(in.children.subList(mid + 1, in.children.size()));
        in.keys.subList(mid, in.keys.size()).clear();
        in.children.subList(mid + 1, in.children.size()).clear();
        return new Split(separator, right);
    }
}
