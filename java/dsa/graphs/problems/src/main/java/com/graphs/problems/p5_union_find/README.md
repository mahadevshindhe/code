# Union-Find

Read first: [06-union-find.md](../../../../../../../../docs/06-union-find.md). Worked example: [Lab05UnionFind](../../../../../../../../labs/src/main/java/com/graphs/labs/Lab05UnionFind.java).

## Number of Provinces

Medium · [Code](NumberOfProvinces.java) · [LeetCode 547](https://leetcode.com/problems/number-of-provinces/)

`isConnected[i][j] == 1` means cities `i` and `j` are directly connected. A province is a group of directly or indirectly connected cities. Count them.

<details><summary>Hint 1</summary>

Start with `n` provinces.

</details>

<details><summary>Hint 2</summary>

Every successful union reduces the count by one.

</details>

<details><summary>Target complexity</summary>

O(n^2)

</details>

## Redundant Connection

Medium · [Code](RedundantConnection.java) · [LeetCode 684](https://leetcode.com/problems/redundant-connection/)

A tree on vertices `1..n` had one extra edge added. Return the edge that can be removed to leave a tree. If several qualify, return the one that appears last.

<details><summary>Hint 1</summary>

Add edges one at a time.

</details>

<details><summary>Hint 2</summary>

The first edge whose ends are already connected closes the cycle. Why is it also the last in the input?

</details>

<details><summary>Target complexity</summary>

O(n) amortised, nearly

</details>

## Satisfiability of Equality Equations

Medium · [Code](EqualityEquations.java) · [LeetCode 990](https://leetcode.com/problems/satisfiability-of-equality-equations/)

Each equation is `"a==b"` or `"a!=b"` over single lowercase letters. Can all of them hold at once?

<details><summary>Hint 1</summary>

Equality is transitive, so it forms groups.

</details>

<details><summary>Hint 2</summary>

Process every `==` first, then check each `!=`.

</details>

<details><summary>Target complexity</summary>

O(n)

</details>

## Accounts Merge

Medium · [Code](AccountsMerge.java) · [LeetCode 721](https://leetcode.com/problems/accounts-merge/)

Each account is `[name, email1, email2, ...]`. Accounts sharing an email belong to one person; equal names alone prove nothing. Merge them and return `[name, emails in sorted order...]`, accounts in any order.

<details><summary>Hint 1</summary>

What should you union: accounts or emails?

</details>

<details><summary>Hint 2</summary>

Map each email to the first account that had it. Seeing it again means those two accounts join.

</details>

<details><summary>Target complexity</summary>

O(N log N) for N emails

</details>
