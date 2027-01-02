# Trees

Tree data structures for a Java architect: how they work, how to build them, and how to choose one for a real system.

| Folder | What it is for |
|---|---|
| [docs](docs/) | 8 guides: comparison tables, diagrams, complexity, real uses, common mistakes |
| [labs](labs/README.md) | 27 coding labs, each with starter code, tests and a complete solution |

## Study order

| Step | Read | Labs |
|---|---|---|
| 1 | [Foundations](docs/01-foundations.md) | 01, 02, 03, 23 |
| 2 | [Balanced trees](docs/02-balanced-trees.md) | 04 to 08 |
| 3 | [Range queries](docs/03-range-queries.md) | 09 to 12 |
| 4 | [String trees](docs/04-string-trees.md) | 13 to 15 |
| 5 | [Storage trees](docs/05-storage-trees.md) | 16 to 18 |
| 6 | [Spatial and integrity trees](docs/06-spatial-and-merkle.md) | 19 to 21 |
| 7 | [Advanced techniques](docs/07-advanced-techniques.md) | 22, 24 to 26 |
| 8 | [Architect guide](docs/08-architect-guide.md): choosing, memory, concurrency, interview questions | 27 |

Short on time? For system design work, read 2, 5, 6 and 8 and do labs 04, 09, 14, 17, 18, 21 and 27.

## Commands

Needs JDK 21 or newer and Maven. Run from the `labs` folder.

```
mvn -q test                                          # the solutions: everything passes
mvn -q test -Pstarter "-Dtest=Lab04AvlTreeTest"      # your code in src/starter
```
