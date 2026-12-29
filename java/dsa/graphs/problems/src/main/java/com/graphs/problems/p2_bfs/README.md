# BFS: fewest steps

Read first: [02-bfs.md](../../../../../../../../docs/02-bfs.md). Worked example: [Lab02Traversal](../../../../../../../../labs/src/main/java/com/graphs/labs/Lab02Traversal.java).

## Rotting Oranges

Medium · [Code](RottingOranges.java) · [LeetCode 994](https://leetcode.com/problems/rotting-oranges/)

In a grid, `0` is empty, `1` is a fresh orange and `2` is a rotten one. Each minute, fresh oranges next to a rotten one rot. Return the minutes until none are fresh, or `-1` if some never rot.

<details><summary>Hint 1</summary>

All rotten oranges spread at the same time.

</details>

<details><summary>Hint 2</summary>

Start one BFS with every rotten orange in the queue, and count levels.

</details>

<details><summary>Hint 3</summary>

Count fresh oranges up front to detect the `-1` case.

</details>

<details><summary>Target complexity</summary>

O(rows * cols)

</details>

## 01 Matrix

Medium · [Code](ZeroOneMatrix.java) · [LeetCode 542](https://leetcode.com/problems/01-matrix/)

For each cell of a binary matrix, return its distance (4 directions) to the nearest `0`. At least one `0` exists.

<details><summary>Hint 1</summary>

A BFS from every `1` is too slow.

</details>

<details><summary>Hint 2</summary>

Reverse it: start one BFS from all the zeros together.

</details>

<details><summary>Target complexity</summary>

O(rows * cols)

</details>

## Shortest Path in Binary Matrix

Medium · [Code](ShortestPathBinaryMatrix.java) · [LeetCode 1091](https://leetcode.com/problems/shortest-path-in-binary-matrix/)

Moving in 8 directions through `0` cells of a square grid, return the number of cells on the shortest path from top-left to bottom-right, or `-1`.

<details><summary>Hint 1</summary>

Every move costs the same, so BFS gives the shortest path.

</details>

<details><summary>Hint 2</summary>

The answer counts cells, not moves. Check whether the start or end is blocked.

</details>

<details><summary>Target complexity</summary>

O(n^2)

</details>

## Open the Lock

Medium · [Code](OpenTheLock.java) · [LeetCode 752](https://leetcode.com/problems/open-the-lock/)

A lock has 4 wheels, each `0` to `9` and wrapping around. One move turns one wheel by one step. Starting at `"0000"`, return the fewest moves to reach `target` without ever showing a code in `deadends`, or `-1`.

<details><summary>Hint 1</summary>

Nobody gives you a graph here. What are the vertices, and what is an edge?

</details>

<details><summary>Hint 2</summary>

Each code is a vertex with 8 neighbours. Run BFS, treating dead ends as visited.

</details>

<details><summary>Target complexity</summary>

O(10^4 * 8)

</details>

## Word Ladder

Hard · [Code](WordLadder.java) · [LeetCode 127](https://leetcode.com/problems/word-ladder/)

Change one letter at a time from `beginWord` to `endWord`; every intermediate word and `endWord` must be in `wordList`. Return the number of words in the shortest sequence, both ends included, or `0`.

<details><summary>Hint 1</summary>

Words are vertices; an edge joins words that differ by one letter.

</details>

<details><summary>Hint 2</summary>

Generate neighbours by trying 26 letters in each position instead of comparing all pairs.

</details>

<details><summary>Hint 3</summary>

For extra speed, search from both ends.

</details>

<details><summary>Target complexity</summary>

O(N * L * 26) neighbour checks, for N words of length L

</details>
