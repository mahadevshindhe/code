# Graph study track: design

**Intent:** learn graph algorithms, then practise recognising which pattern a new problem needs (interview style).

**Goals**
- `docs/`: about 10 short pages (when to use, diagram, Java template, complexity, mistakes) plus a clue-to-pattern page.
- `labs/`: 8 worked implementations with passing tests.
- `problems/`: about 30 stubs grouped by pattern, easy to hard, with statement, collapsed hints, target complexity and tests that fail until solved. A checklist tracks progress.

**Non-goals:** reference solutions, max flow, other advanced topics.

**Constraints:** Java, Maven, JUnit 5, like the sibling topics. Unsolved problems must never break the labs.

**Approaches**
- One Maven project with `labs` and `problems` modules (chosen): one setup, isolated failures.
- One project per lab: repeated setup.
- Plain Java files: no tests.

**Builder's calls:** package names, problem selection, test cases, library versions (match `java-concurrency`).
