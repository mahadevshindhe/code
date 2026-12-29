# Topological sort

Read first: [05-topological-sort.md](../../../../../../../../docs/05-topological-sort.md). Worked example: [Lab04TopologicalSort](../../../../../../../../labs/src/main/java/com/graphs/labs/Lab04TopologicalSort.java).

## Course Schedule

Medium · [Code](CourseSchedule.java) · [LeetCode 207](https://leetcode.com/problems/course-schedule/)

There are `numCourses` courses, and `[a, b]` means `b` must be taken before `a`. Can you finish them all?

<details><summary>Hint 1</summary>

Draw an edge `b -> a`. When is it impossible?

</details>

<details><summary>Hint 2</summary>

It is possible exactly when the directed graph has no cycle.

</details>

<details><summary>Target complexity</summary>

O(V + E)

</details>

## Course Schedule II

Medium · [Code](CourseScheduleII.java) · [LeetCode 210](https://leetcode.com/problems/course-schedule-ii/)

As in Course Schedule, but return any valid order of all courses, or an empty array if there is none.

<details><summary>Hint 1</summary>

Use Kahn's algorithm: keep a queue of courses with no remaining prerequisites.

</details>

<details><summary>Hint 2</summary>

If the order is shorter than `numCourses`, there was a cycle.

</details>

<details><summary>Target complexity</summary>

O(V + E)

</details>

## Parallel Courses

Medium · [Code](ParallelCourses.java) · [LeetCode 1136](https://leetcode.com/problems/parallel-courses/) (premium)

Courses are numbered `1..n`, and `[a, b]` means `a` comes before `b`. You may take any number of courses per semester once their prerequisites are done. Return the fewest semesters, or `-1` if impossible.

<details><summary>Hint 1</summary>

Process Kahn's queue level by level.

</details>

<details><summary>Hint 2</summary>

The answer is the number of levels, which is the longest chain.

</details>

<details><summary>Target complexity</summary>

O(V + E)

</details>

## Alien Dictionary

Hard · [Code](AlienDictionary.java) · [LeetCode 269](https://leetcode.com/problems/alien-dictionary/) (premium)

`words` is sorted by an unknown alphabet. Return any letter order consistent with it, containing each letter that appears exactly once, or `""` if the input is contradictory.

<details><summary>Hint 1</summary>

Only the first differing letter of two neighbouring words tells you anything.

</details>

<details><summary>Hint 2</summary>

`["abc", "ab"]` is invalid: a longer word cannot come before its own prefix.

</details>

<details><summary>Hint 3</summary>

Include letters that have no ordering constraint.

</details>

<details><summary>Target complexity</summary>

O(total letters)

</details>
