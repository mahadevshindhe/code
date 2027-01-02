package com.trees.labs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class Lab08SkipListTest {
    @Test
    void behavesLikeTreeSet() {
        Random random = new Random(1);
        TreeSet<Integer> expected = new TreeSet<>();
        Lab08SkipList<Integer> list = new Lab08SkipList<>();
        for (int i = 0; i < 20_000; i++) {
            int key = random.nextInt(500);
            if (random.nextBoolean()) assertEquals(expected.add(key), list.add(key));
            else assertEquals(expected.remove(key), list.remove(key));
            int probe = random.nextInt(520) - 10;
            assertEquals(expected.ceiling(probe), list.ceiling(probe));
            assertEquals(expected.contains(probe), list.contains(probe));
        }
        assertEquals(new ArrayList<>(expected), list.toList());
    }
}
