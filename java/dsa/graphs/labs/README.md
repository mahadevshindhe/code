# Labs

Each lab is a small working implementation in `src/main/java/com/graphs/labs`, with a test that shows how it behaves.

How to use a lab:

1. Read the matching doc, then the code.
2. Predict what the test expects before you look at the assertion.
3. Do the experiment below. Undo it afterwards.
4. Close the file and rewrite the algorithm from memory until the test passes.

| Lab | Topic | Experiment |
|---|---|---|
| [01](src/main/java/com/graphs/labs/Lab01Representations.java) | Representations | Compare the memory of a list and a matrix for 10,000 vertices and 20,000 edges |
| [02](src/main/java/com/graphs/labs/Lab02Traversal.java) | BFS and DFS | In `bfs`, mark vertices when polled instead of when added. Why does vertex 3 appear twice? |
| [03](src/main/java/com/graphs/labs/Lab03CyclesAndBipartite.java) | Cycles, bipartite | In `directedDfs`, treat `DONE` as a cycle too. Which test fails, and why? |
| [04](src/main/java/com/graphs/labs/Lab04TopologicalSort.java) | Topological sort | Replace the queue in `kahn` with a `PriorityQueue`. What is special about the new order? |
| [05](src/main/java/com/graphs/labs/Lab05UnionFind.java) | Union-Find | Remove path halving and union by size, then time a long chain of unions |
| [06](src/main/java/com/graphs/labs/Lab06ShortestPaths.java) | Shortest paths | In `floydWarshall`, make `via` the innermost loop and run the random test |
| [07](src/main/java/com/graphs/labs/Lab07MinimumSpanningTree.java) | Spanning trees | Change `kruskal` to return the chosen edges |
| [08](src/main/java/com/graphs/labs/Lab08Connectivity.java) | Bridges, SCCs | Skip the parent by vertex instead of by edge. Which test fails? |

Run them all from the `graphs` folder with `mvn -q -pl labs test`. Run one with `mvn -q -pl labs test "-Dtest=Lab02TraversalTest"`.
