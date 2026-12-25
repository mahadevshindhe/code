# Python DSA for Advanced Solution Architects

A hands-on learning repository for mastering data structures,
algorithms, performance engineering, and distributed-systems
fundamentals using Python.

## Learning approach

For every topic: 1. Read the concept and record the architectural use
case. 2. Implement the data structure or algorithm from scratch where
practical. 3. State time and space complexity. 4. Add unit tests,
including boundary and failure cases. 5. Benchmark when performance is
relevant. 6. Document trade-offs and when not to use the approach.

## Roadmap

  -------------------------------------------------------------------------------------
  Level                   Folder                                Topics
  ----------------------- ------------------------------------- -----------------------
  1                       `01-python-fundamentals`              Python collections,
                                                                functions, generators,
                                                                OOP, memory and
                                                                built-ins

  2                       `02-complexity-analysis`              Big O, amortized
                                                                analysis, recurrence
                                                                relations and Master
                                                                theorem

  3                       `03-linear-data-structures`           Arrays, strings, linked
                                                                lists, stacks, queues
                                                                and deques

  4                       `04-hashing-and-lookup`               Hash tables, collision
                                                                handling, Bloom filters
                                                                and consistent hashing

  5                       `05-searching-and-sorting`            Search, comparison
                                                                sorting, linear-time
                                                                sorting and external
                                                                sorting

  6                       `06-trees-and-hierarchies`            Binary trees, balanced
                                                                trees, heaps, tries,
                                                                B-trees and B+ trees

  7                       `07-graph-algorithms`                 BFS, DFS, shortest
                                                                paths, spanning trees
                                                                and topological sorting

  8                       `08-problem-solving-patterns`         Two pointers, sliding
                                                                window, prefix sums,
                                                                greedy and backtracking

  9                       `09-dynamic-programming`              Memoization,
                                                                tabulation, classic DP
                                                                and optimization

  10                      `10-advanced-algorithms`              String matching,
                                                                union-find, bit
                                                                manipulation and
                                                                randomized algorithms

  11                      `11-distributed-systems-algorithms`   Consensus, leader
                                                                election, clocks,
                                                                quorums, gossip, CRDTs
                                                                and Merkle trees

  12                      `12-performance-engineering`          Profiling, memory,
                                                                concurrency, asyncio
                                                                and benchmarking

  13                      `13-enterprise-capstone-labs`         Architecture-oriented
                                                                implementation projects
  -------------------------------------------------------------------------------------

`00-getting-started` contains setup notes. `tests` contains automated
tests. `docs` contains architecture notes and learning records. `data`
is for small, non-sensitive sample datasets.

## Prerequisites

-   Windows 10/11
-   Python 3.11 or later
-   PowerShell 5.1 or PowerShell 7+
-   Git (recommended)
-   A code editor such as VS Code or PyCharm

## Create the workspace

Save `setup-dsa-workspace.ps1` in the directory where you want the
project created, then run:

``` powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
.\setup-dsa-workspace.ps1
```

By default, this creates `python-dsa-solution-architect` under the
current directory. To choose another location:

``` powershell
.\setup-dsa-workspace.ps1 -ProjectPath "C:\learning\python-dsa-solution-architect"
```

The script creates the directory structure, `.gitignore`,
`requirements.txt`, `pyproject.toml`, a learning tracker, and a starter
README. It preserves existing files unless `-Force` is supplied. Use
`-Force` carefully because it overwrites the generated starter files.

## Python environment setup

Open PowerShell in the newly created project root:

``` powershell
py -3 -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install --upgrade pip
pip install -r requirements.txt
```

If PowerShell blocks activation, use this for the current terminal
session:

``` powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
.\.venv\Scripts\Activate.ps1
```

## Run tests

``` powershell
python -m pytest
```

Run one test file:

``` powershell
python -m pytest tests/unit/test_example.py -v
```

## Suggested implementation convention

Use this pattern inside each topic folder:

``` text
topic-name/
├── README.md          # Concept, complexity, use cases and trade-offs
├── implementations/   # Python implementations
├── exercises/         # Practice problems and solutions
└── benchmarks/        # Performance experiments, when applicable
```

For small topics, keep the structure lightweight rather than creating
empty subfolders unnecessarily.

## Recommended Python code standards

-   Prefer readable, typed Python.
-   Use meaningful names and docstrings.
-   Keep implementations small and testable.
-   Include edge cases: empty input, one item, duplicates, invalid input
    and large input where relevant.
-   Record expected time and space complexity.
-   Separate correctness tests from performance benchmarks.
-   Do not commit secrets, production data or large generated datasets.

## Architect's definition of done

A topic is complete when you can: - Explain how the structure or
algorithm works. - Select it appropriately and explain alternatives. -
Analyze time and space complexity. - Implement and test it in Python. -
Explain operational implications such as memory, latency, throughput and
failure behavior. - Relate it to a real enterprise scenario.

## Suggested 12-week sequence

  Weeks   Focus
  ------- -------------------------------------
  1       Python fundamentals and complexity
  2--3    Linear structures and hashing
  4       Searching and sorting
  5       Trees
  6       Graphs
  7       Problem-solving patterns
  8       Dynamic programming
  9       Advanced algorithms
  10      Distributed-systems algorithms
  11      Performance engineering
  12      Enterprise capstone labs and review

The schedule is a guide; spend more time on topics that are new or
important to your current architecture work.

## Enterprise capstone labs

1.  API rate limiter --- hash maps, queues and sliding windows.
2.  Distributed cache simulator --- hashing and consistent hashing.
3.  Log analytics engine --- heaps, maps and sorting.
4.  Service dependency analyzer --- graph traversal and topological
    sorting.
5.  Autocomplete engine --- trie.
6.  Duplicate detection engine --- hashing and Bloom filters.
7.  Workflow scheduler --- DAGs and priority queues.
8.  Distributed key-value store simulator --- partitioning and consensus
    concepts.
9.  Large dataset processor --- external sorting and heaps.
10. In-memory search engine --- inverted indexes and tries.

## Important scope note

This repository is an educational lab, not production-ready
infrastructure. In particular, consensus, distributed locking,
replication and rate limiting require careful treatment of failures,
timeouts, retries, persistence, security and observability before
production use.
