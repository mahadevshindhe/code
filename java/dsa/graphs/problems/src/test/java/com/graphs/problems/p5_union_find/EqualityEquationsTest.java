package com.graphs.problems.p5_union_find;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class EqualityEquationsTest {
    @Test
    void directContradiction() {
        assertFalse(EqualityEquations.equationsPossible(new String[] {"a==b", "b!=a"}));
    }

    @Test
    void inequalityListedBeforeTheEqualities() {
        assertFalse(EqualityEquations.equationsPossible(new String[] {"a!=c", "a==b", "b==c"}));
    }

    @Test
    void consistent() {
        assertTrue(EqualityEquations.equationsPossible(new String[] {"a==b", "b!=c", "c==c"}));
    }

    @Test
    void variableUnequalToItself() {
        assertFalse(EqualityEquations.equationsPossible(new String[] {"a!=a"}));
    }
}
