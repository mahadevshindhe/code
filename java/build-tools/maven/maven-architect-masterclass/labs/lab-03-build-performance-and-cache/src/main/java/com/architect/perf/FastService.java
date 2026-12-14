package com.architect.perf;

public class FastService {
    public String computeHashKey(String input) {
        return "KEY-" + Integer.toHexString(input.hashCode());
    }
}
