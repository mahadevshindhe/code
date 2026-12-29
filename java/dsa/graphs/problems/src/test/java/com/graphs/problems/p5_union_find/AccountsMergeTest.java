package com.graphs.problems.p5_union_find;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class AccountsMergeTest {
    @Test
    void mergesOnSharedEmailOnly() {
        List<List<String>> merged = AccountsMerge.accountsMerge(List.of(
                List.of("John", "john@x.com", "home@x.com"),
                List.of("John", "john@x.com", "work@x.com"),
                List.of("Mary", "mary@x.com"),
                List.of("John", "other@x.com")));
        assertEquals(3, merged.size());
        assertEquals(Set.of(
                List.of("John", "home@x.com", "john@x.com", "work@x.com"),
                List.of("Mary", "mary@x.com"),
                List.of("John", "other@x.com")), new HashSet<>(merged));
    }

    @Test
    void laterAccountJoinsTwoEarlierOnes() {
        assertEquals(List.of(List.of("A", "a@x.com", "b@x.com")), AccountsMerge.accountsMerge(List.of(
                List.of("A", "a@x.com"), List.of("A", "b@x.com"), List.of("A", "b@x.com", "a@x.com"))));
    }
}
