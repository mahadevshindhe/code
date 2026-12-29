# Traversal and grids

Read first: [10-grids-and-implicit-graphs.md](../../../../../../../../docs/10-grids-and-implicit-graphs.md). Worked example: [Lab02Traversal](../../../../../../../../labs/src/main/java/com/graphs/labs/Lab02Traversal.java).

## Flood Fill

Easy · [Code](FloodFill.java) · [LeetCode 733](https://leetcode.com/problems/flood-fill/)

Starting at cell `(sr, sc)`, repaint its connected region (4 directions, same starting colour) with `color`. Return the image.

<details><summary>Hint 1</summary>

Each cell is a vertex; its neighbours are up, down, left and right.

</details>

<details><summary>Hint 2</summary>

What happens if the new colour equals the old colour? Handle that before you recurse.

</details>

<details><summary>Target complexity</summary>

O(rows * cols)

</details>

## Number of Islands

Medium · [Code](NumberOfIslands.java) · [LeetCode 200](https://leetcode.com/problems/number-of-islands/)

Given a grid of `'1'` (land) and `'0'` (water), count the islands. Land connects horizontally and vertically, not diagonally.

<details><summary>Hint 1</summary>

This is counting connected components.

</details>

<details><summary>Hint 2</summary>

Scan every cell. When you meet unvisited land, count one island and mark all of it.

</details>

<details><summary>Target complexity</summary>

O(rows * cols)

</details>

## Clone Graph

Medium · [Code](CloneGraph.java) · [LeetCode 133](https://leetcode.com/problems/clone-graph/)

Return a deep copy of a connected undirected graph, given one of its nodes. Return `null` for `null`.

<details><summary>Hint 1</summary>

You need to know whether a node was already copied.

</details>

<details><summary>Hint 2</summary>

Keep a map from original node to its copy, and add the copy to the map before visiting neighbours.

</details>

<details><summary>Target complexity</summary>

O(V + E)

</details>

## Surrounded Regions

Medium · [Code](SurroundedRegions.java) · [LeetCode 130](https://leetcode.com/problems/surrounded-regions/)

Change every `'O'` region that is fully surrounded by `'X'` into `'X'`, in place. A region touching the border is not surrounded.

<details><summary>Hint 1</summary>

Finding surrounded regions directly is awkward. Which regions are easy to find?

</details>

<details><summary>Hint 2</summary>

Start from the border: mark every `'O'` reachable from it as safe, then flip the rest.

</details>

<details><summary>Target complexity</summary>

O(rows * cols)

</details>

## Pacific Atlantic Water Flow

Medium · [Code](PacificAtlantic.java) · [LeetCode 417](https://leetcode.com/problems/pacific-atlantic-water-flow/)

Water flows to a neighbouring cell of equal or lower height. The Pacific touches the top and left edges, the Atlantic the bottom and right edges. Return every `[row, col]` that can reach both oceans, in any order.

<details><summary>Hint 1</summary>

Searching from every cell repeats a lot of work. Reverse the question.

</details>

<details><summary>Hint 2</summary>

Climb from each ocean to cells of equal or greater height, then intersect the two visited sets.

</details>

<details><summary>Target complexity</summary>

O(rows * cols)

</details>
