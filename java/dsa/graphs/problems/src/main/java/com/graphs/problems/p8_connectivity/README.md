# Bridges, cut vertices and SCCs

Read first: [09-connectivity.md](../../../../../../../../docs/09-connectivity.md). Worked example: [Lab08Connectivity](../../../../../../../../labs/src/main/java/com/graphs/labs/Lab08Connectivity.java).

## Critical Connections in a Network

Hard · [Code](CriticalConnections.java) · [LeetCode 1192](https://leetcode.com/problems/critical-connections-in-a-network/)

Servers `0..n-1` are joined by undirected connections. Return every connection whose removal disconnects some servers, in any order. Either end may come first.

<details><summary>Hint 1</summary>

Removing each edge and searching again is O(E * (V + E)). Aim for a single DFS.

</details>

<details><summary>Hint 2</summary>

Track discovery time and `low`. Tree edge `u - v` is a bridge when `low[v] > discovered[u]`.

</details>

<details><summary>Target complexity</summary>

O(V + E)

</details>

## Critical Cities

Hard · [Code](CriticalCities.java)

Cities `0..n-1` are joined by two-way roads. A city is critical if closing it, with all its roads, disconnects cities that could reach each other before. Return the critical cities in ascending order.

<details><summary>Hint 1</summary>

These are articulation points.

</details>

<details><summary>Hint 2</summary>

A non-root `u` is critical when some DFS child `v` has `low[v] >= discovered[u]`.

</details>

<details><summary>Hint 3</summary>

The DFS root is a special case: it is critical when it has more than one DFS child.

</details>

<details><summary>Target complexity</summary>

O(V + E)

</details>

## Minimum Flights to Add

Hard · [Code](MinimumFlightsToAdd.java)

One-way flights join airports `0..n-1`. Return the fewest one-way flights to add so that every airport is reachable from `start`.

<details><summary>Hint 1</summary>

Airports that can all reach each other behave like one airport.

</details>

<details><summary>Hint 2</summary>

Compress strongly connected components into a DAG. Which components does nobody fly into?

</details>

<details><summary>Hint 3</summary>

Count the components with in-degree 0, leaving out the one that contains `start`.

</details>

<details><summary>Target complexity</summary>

O(V + E)

</details>
