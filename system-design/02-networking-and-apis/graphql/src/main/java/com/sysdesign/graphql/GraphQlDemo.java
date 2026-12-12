package com.sysdesign.graphql;

import com.sysdesign.graphql.data.BlogStore;
import com.sysdesign.graphql.exec.Executor;
import com.sysdesign.graphql.exec.Executor.Limits;
import com.sysdesign.graphql.exec.Json;
import com.sysdesign.graphql.limits.QueryAnalyzer;
import com.sysdesign.graphql.parser.QueryParser;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Runs every GraphQL scenario in order. */
public class GraphQlDemo {

    static final Limits LIMITS = new Limits(6, 5_000);

    static final String FEED = """
            query Feed {
              users(limit: 10) {
                name
                posts { title comments { text author { name } } }
              }
            }""";

    public static void main(String[] args) {
        exactFields();
        nPlusOne();
        validation();
        limits();
    }

    static void exactFields() {
        header("1. Ask for exactly what the screen needs (vs REST over/under-fetching)");
        BlogStore store = new BlogStore(10);
        String query = "{ user(id: 1) { name posts { title } } }";
        String graphql = new Executor(store, true, LIMITS).execute(query).toJson();
        System.out.println("query:    " + query);
        System.out.println("response: " + graphql);

        BlogStore.User user = store.usersByIds(List.of(1L)).get(1L).getFirst();
        List<BlogStore.Post> posts = store.postsByAuthorIds(List.of(1L)).get(1L);
        String restUser = Json.write(restUser(user));
        String restPosts = Json.write(posts.stream().map(GraphQlDemo::restPost).toList());
        System.out.printf("REST: GET /users/1 (%d bytes) + GET /users/1/posts (%d bytes) = 2 round trips, %d bytes%n",
                bytes(restUser), bytes(restPosts), bytes(restUser) + bytes(restPosts));
        System.out.printf("GraphQL: 1 round trip, %d bytes%n", bytes(graphql));
    }

    static void nPlusOne() {
        header("2. The N+1 problem and batching (DataLoader)");
        System.out.println(FEED);
        for (boolean batched : new boolean[]{false, true}) {
            BlogStore store = new BlogStore(10);
            new Executor(store, batched, LIMITS).execute(FEED);
            System.out.printf("%n%s: %d database queries%n", batched ? "batched (DataLoader)" : "naive resolvers", store.queryCount());
            List<String> log = store.log();
            log.stream().limit(batched ? log.size() : 4).forEach(sql -> System.out.println("  " + sql));
            if (!batched) {
                System.out.println("  ... " + (log.size() - 4) + " more");
            }
        }
    }

    static void validation() {
        header("3. Validation against the schema, before anything executes");
        Executor executor = new Executor(new BlogStore(3), true, LIMITS);
        for (String q : List.of("{ user(id: 1) { name password } }", "{ user { name } }", "{ users { posts } }", "{ users { name }")) {
            System.out.printf("%-36s -> %s%n", q, executor.execute(q).toJson());
        }
    }

    static void limits() {
        header("4. Depth and cost limits (max depth 6, max cost 5000)");
        String deep = "{ users { posts { comments { author { posts { comments { author { name } } } } } } } }";
        String wide = "{ users(limit: 1000) { name posts { title comments { text } } } }";
        Executor executor = new Executor(new BlogStore(3), true, LIMITS);
        for (String q : List.of(FEED, deep, wide)) {
            var fields = QueryParser.parse(q);
            String verdict = executor.execute(q).errors().stream().findFirst().orElse("allowed");
            System.out.printf("depth %d, cost %6d -> %s%n", QueryAnalyzer.depth(fields), QueryAnalyzer.cost(fields), verdict);
        }
    }

    static Map<String, Object> restUser(BlogStore.User u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.id());
        m.put("name", u.name());
        m.put("email", u.email());
        m.put("bio", u.bio());
        return m;
    }

    static Map<String, Object> restPost(BlogStore.Post p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.id());
        m.put("authorId", p.authorId());
        m.put("title", p.title());
        m.put("body", p.body());
        return m;
    }

    static int bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8).length;
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }
}
