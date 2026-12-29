package com.graphs.problems.p2_bfs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class WordLadderTest {
    @Test
    void findsShortestLadder() {
        assertEquals(5, WordLadder.ladderLength("hit", "cog", List.of("hot", "dot", "dog", "lot", "log", "cog")));
    }

    @Test
    void endWordMissing() {
        assertEquals(0, WordLadder.ladderLength("hit", "cog", List.of("hot", "dot", "dog", "lot", "log")));
    }

    @Test
    void directNeighbour() {
        assertEquals(2, WordLadder.ladderLength("a", "c", List.of("a", "b", "c")));
    }
}
