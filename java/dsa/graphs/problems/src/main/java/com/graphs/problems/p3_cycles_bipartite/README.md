# Cycles and bipartite graphs

Read first: [04-cycles-and-bipartite.md](../../../../../../../../docs/04-cycles-and-bipartite.md). Worked example: [Lab03CyclesAndBipartite](../../../../../../../../labs/src/main/java/com/graphs/labs/Lab03CyclesAndBipartite.java).

## Is Graph Bipartite?

Medium · [Code](IsGraphBipartite.java) · [LeetCode 785](https://leetcode.com/problems/is-graph-bipartite/)

`graph[u]` lists the neighbours of `u` in an undirected graph that may be disconnected. Can the vertices be split into two groups so that every edge crosses between them?

<details><summary>Hint 1</summary>

Try to colour the graph with two colours.

</details>

<details><summary>Hint 2</summary>

Restart from every uncoloured vertex, because the graph may be disconnected.

</details>

<details><summary>Target complexity</summary>

O(V + E)

</details>

## Possible Bipartition

Medium · [Code](PossibleBipartition.java) · [LeetCode 886](https://leetcode.com/problems/possible-bipartition/)

People are numbered `1..n`. Each pair in `dislikes` cannot share a group. Can everyone be split into two groups?

<details><summary>Hint 1</summary>

Build a graph of dislikes. What property must it have?

</details>

<details><summary>Hint 2</summary>

People are numbered from 1, so size your arrays carefully.

</details>

<details><summary>Target complexity</summary>

O(V + E)

</details>

## Find Eventual Safe States

Medium · [Code](EventualSafeStates.java) · [LeetCode 802](https://leetcode.com/problems/find-eventual-safe-states/)

In a directed graph, a vertex is safe if every path from it ends at a vertex with no outgoing edges. Return the safe vertices in ascending order.

<details><summary>Hint 1</summary>

Which vertices are unsafe? Those that can reach a cycle.

</details>

<details><summary>Hint 2</summary>

Use three states: unseen, in progress, done. A vertex is safe once all its neighbours are safe.

</details>

<details><summary>Target complexity</summary>

O(V + E)

</details>
