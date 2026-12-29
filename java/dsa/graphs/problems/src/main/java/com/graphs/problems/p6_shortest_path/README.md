# Weighted shortest paths

Read first: [07-shortest-paths.md](../../../../../../../../docs/07-shortest-paths.md). Worked example: [Lab06ShortestPaths](../../../../../../../../labs/src/main/java/com/graphs/labs/Lab06ShortestPaths.java).

## Network Delay Time

Medium · [Code](NetworkDelayTime.java) · [LeetCode 743](https://leetcode.com/problems/network-delay-time/)

Each directed edge `[u, v, w]` carries a signal from `u` to `v` in `w` time. Nodes are `1..n`. Return the time until all nodes receive a signal sent from `k`, or `-1`.

<details><summary>Hint 1</summary>

Weights are non-negative and there is one source.

</details>

<details><summary>Hint 2</summary>

The answer is the largest of the shortest distances.

</details>

<details><summary>Target complexity</summary>

O(E log V)

</details>

## Find the City With the Fewest Reachable Neighbours

Medium · [Code](FindTheCity.java) · [LeetCode 1334](https://leetcode.com/problems/find-the-city-with-the-smallest-number-of-neighbors-at-a-threshold-distance/)

In an undirected weighted graph on `0..n-1`, find the city that can reach the fewest other cities within `distanceThreshold`. On a tie, return the largest number.

<details><summary>Hint 1</summary>

You need distances between all pairs, and `n` is small.

</details>

<details><summary>Hint 2</summary>

Floyd-Warshall: the intermediate vertex is the outermost loop.

</details>

<details><summary>Target complexity</summary>

O(n^3)

</details>

## Cheapest Flights Within K Stops

Medium · [Code](CheapestFlights.java) · [LeetCode 787](https://leetcode.com/problems/cheapest-flights-within-k-stops/)

Flights are directed edges `[from, to, price]`. Return the cheapest price from `src` to `dst` with at most `k` stops in between, or `-1`.

<details><summary>Hint 1</summary>

At most `k` stops means at most `k + 1` edges.

</details>

<details><summary>Hint 2</summary>

Run `k + 1` Bellman-Ford passes. Read from a copy of the previous pass so one pass adds only one edge.

</details>

<details><summary>Hint 3</summary>

Plain Dijkstra fails: a cheaper route to a city may already have used too many stops.

</details>

<details><summary>Target complexity</summary>

O(k * E)

</details>

## Path With Minimum Effort

Medium · [Code](PathWithMinimumEffort.java) · [LeetCode 1631](https://leetcode.com/problems/path-with-minimum-effort/)

Walk from top-left to bottom-right of a height grid in 4 directions. A route's effort is its largest height difference between neighbouring cells. Return the smallest possible effort.

<details><summary>Hint 1</summary>

Dijkstra still works if the cost of a path is a maximum instead of a sum.

</details>

<details><summary>Hint 2</summary>

New cost = `max(cost so far, height difference)`.

</details>

<details><summary>Target complexity</summary>

O(rows * cols * log(rows * cols))

</details>

## Minimum Cost to Make a Valid Path

Hard · [Code](MinCostValidPath.java) · [LeetCode 1368](https://leetcode.com/problems/minimum-cost-to-make-at-least-one-valid-path-in-a-grid/)

Each cell has an arrow: `1` right, `2` left, `3` down, `4` up. Changing one cell's arrow costs 1. Return the minimum cost for the arrows to lead from top-left to bottom-right.

<details><summary>Hint 1</summary>

Every cell has edges to all its neighbours. What does each edge cost?

</details>

<details><summary>Hint 2</summary>

Following the arrow costs 0, any other direction costs 1. That calls for 0-1 BFS with a deque.

</details>

<details><summary>Target complexity</summary>

O(rows * cols)

</details>
