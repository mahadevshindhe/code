# 001: Flat, uniquely named modules on `sys.path`

**Status:** accepted

**Context.** Topic folders have names such as `06-trees-and-hierarchies`, which Python cannot
import as packages. Capstones need to reuse earlier labs.

**Decision.** Keep the folder names. `scripts/labs.py` appends every `NN-level/topic` folder to
`sys.path`; the test suite and the script launcher both use it. Module names must be unique across
the repository and must not match standard library modules.

**Consequences.**
- Capstones reuse labs directly: `from hash_ring import HashRing`.
- New topic folders are picked up with no configuration.
- Lab files that import other labs must be started through `scripts/labs.py`.
- Editors may flag the imports until the folders are added to their analysis paths.

**Rejected.** Renaming the folders (breaks the documented layout), and a separate `src/` package
(separates the code from its notes).
