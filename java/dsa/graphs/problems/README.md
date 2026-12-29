# Practice problems

32 problems grouped by pattern, easier ones first within each group. Each class has an empty method, and its tests fail until you solve it.

Run one problem from the `graphs` folder:

```
mvn -q -pl problems test "-Dtest=NumberOfIslandsTest"
```

Suggested routine:

1. Read the statement and name the pattern before you open a hint. The [pattern guide](../docs/pattern-recognition.md) helps.
2. State the vertices, the edges and the target complexity.
3. Solve it, run the test, then tick it off below.
4. If you needed a hint, solve it again from scratch a few days later.

To practise recognition, pick problems from different groups instead of working straight down the list.

A test that runs longer than 20 seconds fails. That usually means a missing `visited` check.

## Progress

### Traversal and grids

[Statements and hints](src/main/java/com/graphs/problems/p1_traversal/README.md)

- [ ] [Flood Fill](src/main/java/com/graphs/problems/p1_traversal/FloodFill.java) (Easy)
- [ ] [Number of Islands](src/main/java/com/graphs/problems/p1_traversal/NumberOfIslands.java) (Medium)
- [ ] [Clone Graph](src/main/java/com/graphs/problems/p1_traversal/CloneGraph.java) (Medium)
- [ ] [Surrounded Regions](src/main/java/com/graphs/problems/p1_traversal/SurroundedRegions.java) (Medium)
- [ ] [Pacific Atlantic Water Flow](src/main/java/com/graphs/problems/p1_traversal/PacificAtlantic.java) (Medium)

### BFS: fewest steps

[Statements and hints](src/main/java/com/graphs/problems/p2_bfs/README.md)

- [ ] [Rotting Oranges](src/main/java/com/graphs/problems/p2_bfs/RottingOranges.java) (Medium)
- [ ] [01 Matrix](src/main/java/com/graphs/problems/p2_bfs/ZeroOneMatrix.java) (Medium)
- [ ] [Shortest Path in Binary Matrix](src/main/java/com/graphs/problems/p2_bfs/ShortestPathBinaryMatrix.java) (Medium)
- [ ] [Open the Lock](src/main/java/com/graphs/problems/p2_bfs/OpenTheLock.java) (Medium)
- [ ] [Word Ladder](src/main/java/com/graphs/problems/p2_bfs/WordLadder.java) (Hard)

### Cycles and bipartite graphs

[Statements and hints](src/main/java/com/graphs/problems/p3_cycles_bipartite/README.md)

- [ ] [Is Graph Bipartite?](src/main/java/com/graphs/problems/p3_cycles_bipartite/IsGraphBipartite.java) (Medium)
- [ ] [Possible Bipartition](src/main/java/com/graphs/problems/p3_cycles_bipartite/PossibleBipartition.java) (Medium)
- [ ] [Find Eventual Safe States](src/main/java/com/graphs/problems/p3_cycles_bipartite/EventualSafeStates.java) (Medium)

### Topological sort

[Statements and hints](src/main/java/com/graphs/problems/p4_topological_sort/README.md)

- [ ] [Course Schedule](src/main/java/com/graphs/problems/p4_topological_sort/CourseSchedule.java) (Medium)
- [ ] [Course Schedule II](src/main/java/com/graphs/problems/p4_topological_sort/CourseScheduleII.java) (Medium)
- [ ] [Parallel Courses](src/main/java/com/graphs/problems/p4_topological_sort/ParallelCourses.java) (Medium)
- [ ] [Alien Dictionary](src/main/java/com/graphs/problems/p4_topological_sort/AlienDictionary.java) (Hard)

### Union-Find

[Statements and hints](src/main/java/com/graphs/problems/p5_union_find/README.md)

- [ ] [Number of Provinces](src/main/java/com/graphs/problems/p5_union_find/NumberOfProvinces.java) (Medium)
- [ ] [Redundant Connection](src/main/java/com/graphs/problems/p5_union_find/RedundantConnection.java) (Medium)
- [ ] [Satisfiability of Equality Equations](src/main/java/com/graphs/problems/p5_union_find/EqualityEquations.java) (Medium)
- [ ] [Accounts Merge](src/main/java/com/graphs/problems/p5_union_find/AccountsMerge.java) (Medium)

### Weighted shortest paths

[Statements and hints](src/main/java/com/graphs/problems/p6_shortest_path/README.md)

- [ ] [Network Delay Time](src/main/java/com/graphs/problems/p6_shortest_path/NetworkDelayTime.java) (Medium)
- [ ] [Find the City With the Fewest Reachable Neighbours](src/main/java/com/graphs/problems/p6_shortest_path/FindTheCity.java) (Medium)
- [ ] [Cheapest Flights Within K Stops](src/main/java/com/graphs/problems/p6_shortest_path/CheapestFlights.java) (Medium)
- [ ] [Path With Minimum Effort](src/main/java/com/graphs/problems/p6_shortest_path/PathWithMinimumEffort.java) (Medium)
- [ ] [Minimum Cost to Make a Valid Path](src/main/java/com/graphs/problems/p6_shortest_path/MinCostValidPath.java) (Hard)

### Minimum spanning trees

[Statements and hints](src/main/java/com/graphs/problems/p7_mst/README.md)

- [ ] [Connecting Cities With Minimum Cost](src/main/java/com/graphs/problems/p7_mst/ConnectingCities.java) (Medium)
- [ ] [Min Cost to Connect All Points](src/main/java/com/graphs/problems/p7_mst/MinCostConnectPoints.java) (Medium)
- [ ] [Optimize Water Distribution in a Village](src/main/java/com/graphs/problems/p7_mst/OptimizeWater.java) (Hard)

### Bridges, cut vertices and SCCs

[Statements and hints](src/main/java/com/graphs/problems/p8_connectivity/README.md)

- [ ] [Critical Connections in a Network](src/main/java/com/graphs/problems/p8_connectivity/CriticalConnections.java) (Hard)
- [ ] [Critical Cities](src/main/java/com/graphs/problems/p8_connectivity/CriticalCities.java) (Hard)
- [ ] [Minimum Flights to Add](src/main/java/com/graphs/problems/p8_connectivity/MinimumFlightsToAdd.java) (Hard)
