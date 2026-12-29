# Graph Study Track Implementation Plan

**Goal:** Docs, tested labs and test-driven practice stubs for graph algorithms.

**Architecture:** One Maven parent with two modules. `labs` always passes; `problems` fails until solved.

**Tech Stack:** Java 21, JUnit 5.12.2, Maven

**Spec:** `docs/superpowers/specs/2026-12-29-graph-study-track-design.md`

## Global Constraints
- No reference solutions in the repo.
- Unsolved problems must never break the labs.

## Review Focus
- Unsolved or looping solution: a test times out instead of hanging (`junit-platform.properties`).
- Disconnected graphs, unreachable targets, self-loops, parallel edges: pinned in lab and problem tests.

## Tasks
- [x] **1. Labs:** `com.graphs.labs.Lab01Representations` to `Lab08Connectivity`, each with a test. Check: `mvn -pl labs test` passes.
- [x] **2. Problems:** 32 stubs in 8 pattern packages under `com.graphs.problems`, one README per pattern, a checklist. Check: every test fails on the stubs and passes with throwaway solutions kept outside the repo.
- [x] **3. Docs:** 10 topic pages and `pattern-recognition.md`. Check: every Java template compiles and every relative link resolves.
