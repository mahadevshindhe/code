package com.sysdesign.graphql.exec;

import com.sysdesign.graphql.data.BlogStore;
import com.sysdesign.graphql.data.BlogStore.Comment;
import com.sysdesign.graphql.data.BlogStore.Post;
import com.sysdesign.graphql.data.BlogStore.User;
import com.sysdesign.graphql.limits.QueryAnalyzer;
import com.sysdesign.graphql.parser.Field;
import com.sysdesign.graphql.parser.QueryParser;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Executes a query level by level. With {@code batched = true} each relation is loaded with one
 * query for all parents at that level, which is what DataLoader (graphql-java) and
 * {@code @BatchMapping} (Spring for GraphQL) do. With {@code false} every parent loads its own children: N+1.
 */
public final class Executor {

    public record Limits(int maxDepth, long maxCost) {
    }

    public record Result(Map<String, Object> data, List<String> errors) {
        public String toJson() {
            Map<String, Object> body = new LinkedHashMap<>();
            if (data != null) {
                body.put("data", data);
            }
            if (!errors.isEmpty()) {
                body.put("errors", errors.stream().map(e -> Map.of("message", e)).toList());
            }
            return Json.write(body);
        }
    }

    private final BlogStore store;
    private final boolean batched;
    private final Limits limits;

    public Executor(BlogStore store, boolean batched, Limits limits) {
        this.store = store;
        this.batched = batched;
        this.limits = limits;
    }

    public Result execute(String query) {
        List<Field> fields;
        try {
            fields = QueryParser.parse(query);
        } catch (QueryParser.SyntaxException e) {
            return new Result(null, List.of("Syntax error: " + e.getMessage()));
        }
        List<String> errors = QueryAnalyzer.validate(fields);
        if (!errors.isEmpty()) {
            return new Result(null, errors);
        }
        int depth = QueryAnalyzer.depth(fields);
        if (depth > limits.maxDepth()) {
            return new Result(null, List.of("Query depth " + depth + " exceeds the maximum of " + limits.maxDepth()));
        }
        long cost = QueryAnalyzer.cost(fields);
        if (cost > limits.maxCost()) {
            return new Result(null, List.of("Query cost " + cost + " exceeds the maximum of " + limits.maxCost()));
        }

        Map<String, Object> data = new LinkedHashMap<>();
        for (Field f : fields) {
            switch (f.name()) {
                case "user" -> {
                    long id = ((Number) f.args().get("id")).longValue();
                    List<User> found = store.usersByIds(List.of(id)).getOrDefault(id, List.of());
                    data.put("user", found.isEmpty() ? null : render(found, f.selections()).getFirst());
                }
                case "users" -> {
                    int limit = ((Number) f.args().getOrDefault("limit", 10L)).intValue();
                    data.put("users", render(store.users(limit), f.selections()));
                }
                default -> throw new IllegalStateException("validated away: " + f.name());
            }
        }
        return new Result(data, List.of());
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> render(List<?> objects, List<Field> selections) {
        List<Map<String, Object>> out = new ArrayList<>();
        objects.forEach(o -> out.add(new LinkedHashMap<>()));
        if (objects.isEmpty()) {
            return out;
        }
        for (Field f : selections) {
            if (f.isLeaf()) {
                for (int i = 0; i < objects.size(); i++) {
                    out.get(i).put(f.name(), scalar(objects.get(i), f.name()));
                }
                continue;
            }
            switch (objects.getFirst()) {
                case User u when f.name().equals("posts") ->
                        relation((List<User>) objects, out, f, User::id, store::postsByAuthorIds, false);
                case Post p when f.name().equals("comments") ->
                        relation((List<Post>) objects, out, f, Post::id, store::commentsByPostIds, false);
                case Post p when f.name().equals("author") ->
                        relation((List<Post>) objects, out, f, Post::authorId, store::usersByIds, true);
                case Comment c when f.name().equals("author") ->
                        relation((List<Comment>) objects, out, f, Comment::authorId, store::usersByIds, true);
                default -> throw new IllegalStateException("no resolver for " + f.name());
            }
        }
        return out;
    }

    /** Loads children for all parents (one query when batched, one per parent otherwise), renders them in one pass, then hands each parent its slice. */
    private <P> void relation(List<P> parents, List<Map<String, Object>> out, Field f, Function<P, Long> key,
                              Function<Collection<Long>, ? extends Map<Long, ? extends List<?>>> loader, boolean single) {
        Map<Long, List<?>> byKey = new HashMap<>();
        if (batched) {
            LinkedHashSet<Long> keys = new LinkedHashSet<>();
            parents.forEach(p -> keys.add(key.apply(p)));
            byKey.putAll(loader.apply(keys));
        } else {
            for (P p : parents) {
                byKey.putAll(loader.apply(List.of(key.apply(p))));
            }
        }
        List<Object> flat = new ArrayList<>();
        int[] starts = new int[parents.size() + 1];
        for (int i = 0; i < parents.size(); i++) {
            starts[i] = flat.size();
            List<?> children = byKey.getOrDefault(key.apply(parents.get(i)), List.of());
            flat.addAll(single && !children.isEmpty() ? children.subList(0, 1) : children);
        }
        starts[parents.size()] = flat.size();
        List<Map<String, Object>> rendered = render(flat, f.selections());
        for (int i = 0; i < parents.size(); i++) {
            List<Map<String, Object>> mine = rendered.subList(starts[i], starts[i + 1]);
            out.get(i).put(f.name(), single ? (mine.isEmpty() ? null : mine.getFirst()) : new ArrayList<>(mine));
        }
    }

    private static Object scalar(Object o, String field) {
        return switch (o) {
            case User u -> switch (field) {
                case "id" -> u.id();
                case "name" -> u.name();
                case "email" -> u.email();
                default -> u.bio();
            };
            case Post p -> switch (field) {
                case "id" -> p.id();
                case "title" -> p.title();
                default -> p.body();
            };
            case Comment c -> switch (field) {
                case "id" -> c.id();
                default -> c.text();
            };
            default -> throw new IllegalStateException("unknown type " + o.getClass());
        };
    }
}
