package com.sysdesign.graphql.parser;

import java.util.List;
import java.util.Map;

/** One selected field: {@code posts(first: 2) { title }} is Field("posts", {first=2}, [Field("title")]). */
public record Field(String name, Map<String, Object> args, List<Field> selections) {

    public boolean isLeaf() {
        return selections.isEmpty();
    }
}
