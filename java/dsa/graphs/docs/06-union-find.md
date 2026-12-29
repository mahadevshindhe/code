# Union-Find

Keeps track of groups that only ever merge. It answers "are these two in the same group?" in almost constant time.

**Use it when** edges arrive one at a time, you need to know which edge closes a cycle, or items are grouped by a transitive "same as" relation.

```
union(0,1)  union(1,2)       union(3,4)
     0                           3
    / \                          |
   1   2                         4       find(2) = 0, find(4) = 3
```

## Template

```java
static class UnionFind {
    final int[] parent;
    final int[] size;
    int components;

    UnionFind(int n) {
        parent = new int[n];
        size = new int[n];
        components = n;
        for (int i = 0; i < n; i++) {
            parent[i] = i;
            size[i] = 1;
        }
    }

    int find(int x) {
        while (parent[x] != x) {
            parent[x] = parent[parent[x]];
            x = parent[x];
        }
        return x;
    }

    boolean union(int a, int b) {
        a = find(a);
        b = find(b);
        if (a == b) return false; // this edge would close a cycle
        if (size[a] < size[b]) {
            int swap = a;
            a = b;
            b = swap;
        }
        parent[b] = a;
        size[a] += size[b];
        components--;
        return true;
    }
}
```

O(α(n)) amortised per operation, which is effectively constant.

## Union-Find or DFS?

DFS is simpler for a graph that never changes. Union-Find wins when edges keep arriving. It cannot remove edges; if a problem removes them, try processing the removals backwards as additions.

## Common mistakes

- Comparing `parent[a] == parent[b]`. Compare `find(a) == find(b)`.
- Linking `a` to `b` instead of linking their roots.
- Using it on directed graphs. Union-Find ignores direction.

Lab: [Lab05UnionFind](../labs/src/main/java/com/graphs/labs/Lab05UnionFind.java)
