# Minimum spanning trees

Read first: [08-minimum-spanning-tree.md](../../../../../../../../docs/08-minimum-spanning-tree.md). Worked example: [Lab07MinimumSpanningTree](../../../../../../../../labs/src/main/java/com/graphs/labs/Lab07MinimumSpanningTree.java).

## Connecting Cities With Minimum Cost

Medium · [Code](ConnectingCities.java) · [LeetCode 1135](https://leetcode.com/problems/connecting-cities-with-minimum-cost/) (premium)

Cities are `1..n` and `[a, b, cost]` is a possible two-way road. Return the minimum cost to connect every city, or `-1`.

<details><summary>Hint 1</summary>

This is a minimum spanning tree with a disconnected case.

</details>

<details><summary>Hint 2</summary>

Kruskal: sort by cost and keep edges that join two components. You need exactly `n - 1`.

</details>

<details><summary>Target complexity</summary>

O(E log E)

</details>

## Min Cost to Connect All Points

Medium · [Code](MinCostConnectPoints.java) · [LeetCode 1584](https://leetcode.com/problems/min-cost-to-connect-all-points/)

Connecting two points costs their Manhattan distance, `|x1 - x2| + |y1 - y2|`. Return the minimum cost to connect all points.

<details><summary>Hint 1</summary>

Every pair of points is an edge, so the graph is dense.

</details>

<details><summary>Hint 2</summary>

Prim with a plain array, not a heap, takes O(n^2) and never stores the edges.

</details>

<details><summary>Target complexity</summary>

O(n^2)

</details>

## Optimize Water Distribution in a Village

Hard · [Code](OptimizeWater.java) · [LeetCode 1168](https://leetcode.com/problems/optimize-water-distribution-in-a-village/) (premium)

Supply water to houses `1..n`. Building a well in house `i` costs `wells[i - 1]`, and a two-way pipe `[a, b, cost]` joins two houses. Return the minimum total cost.

<details><summary>Hint 1</summary>

Wells are costs on vertices, but spanning trees only know about edges.

</details>

<details><summary>Hint 2</summary>

Add a virtual house `0`; a well in house `i` becomes a pipe from `0` to `i`.

</details>

<details><summary>Target complexity</summary>

O((n + P) log(n + P)) for P pipes

</details>
