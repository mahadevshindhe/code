package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab06ImplicitTreapTest {
    @Test
    void behavesLikeAList() {
        Random random = new Random(1);
        List<Integer> expected = new ArrayList<>();
        Lab06ImplicitTreap<Integer> treap = new Lab06ImplicitTreap<>();
        for (int i = 0; i < 3_000; i++) {
            int action = random.nextInt(4);
            if (expected.isEmpty() || action < 2) {
                int index = random.nextInt(expected.size() + 1);
                treap.add(index, i);
                expected.add(index, i);
            } else if (action == 2) {
                int index = random.nextInt(expected.size());
                treap.remove(index);
                expected.remove(index);
            } else {
                int from = random.nextInt(expected.size());
                int to = from + random.nextInt(expected.size() - from);
                treap.reverse(from, to);
                Collections.reverse(expected.subList(from, to + 1));
            }
            assertEquals(expected.size(), treap.size());
            if (i % 10 == 0) assertEquals(expected, treap.toList());
        }
        assertEquals(expected, treap.toList());
    }
}
