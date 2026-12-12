package com.sysdesign.graphql;

import com.sysdesign.graphql.data.BlogStore;
import com.sysdesign.graphql.exec.Executor;
import com.sysdesign.graphql.exec.Executor.Limits;
import com.sysdesign.graphql.limits.QueryAnalyzer;
import com.sysdesign.graphql.parser.Field;
import com.sysdesign.graphql.parser.QueryParser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GraphQlTest {

    private static final Limits LIMITS = new Limits(6, 5_000);
    private static final String FEED = "{ users(limit: 10) { name posts { title comments { text author { name } } } } }";

    @Test
    void parsesSelectionsAndArguments() {
        List<Field> fields = QueryParser.parse("query Page { user(id: 7, name: \"x\") { name, posts { title } } }");
        Field user = fields.getFirst();
        assertEquals("user", user.name());
        assertEquals(Map.of("id", 7L, "name", "x"), user.args());
        assertEquals(List.of("name", "posts"), user.selections().stream().map(Field::name).toList());
        assertThrows(QueryParser.SyntaxException.class, () -> QueryParser.parse("{ user { name }"));
        assertThrows(QueryParser.SyntaxException.class, () -> QueryParser.parse("{ }"));
    }

    @Test
    void responseHasExactlyTheRequestedShape() {
        Executor.Result result = new Executor(new BlogStore(3), true, LIMITS).execute("{ user(id: 2) { name posts { title } } }");
        assertEquals("{\"data\":{\"user\":{\"name\":\"user2\",\"posts\":[{\"title\":\"Post 4\"},{\"title\":\"Post 5\"},{\"title\":\"Post 6\"}]}}}",
                result.toJson());
        assertEquals("{\"data\":{\"user\":null}}", new Executor(new BlogStore(3), true, LIMITS).execute("{ user(id: 99) { name } }").toJson());
    }

    @Test
    void batchingTurnsNPlusOneIntoOneQueryPerLevel() {
        BlogStore naive = new BlogStore(10);
        BlogStore batched = new BlogStore(10);
        Executor.Result a = new Executor(naive, false, LIMITS).execute(FEED);
        Executor.Result b = new Executor(batched, true, LIMITS).execute(FEED);
        assertEquals(a.toJson(), b.toJson(), "same answer");
        assertEquals(1 + 10 + 30 + 60, naive.queryCount());
        assertEquals(4, batched.queryCount());
    }

    @Test
    void validationRejectsUnknownFieldsAndBadShapes() {
        Executor executor = new Executor(new BlogStore(2), true, LIMITS);
        assertEquals(List.of("Cannot query field 'password' on type 'User'"), executor.execute("{ user(id: 1) { password } }").errors());
        assertEquals(List.of("Field 'user' requires argument 'id'"), executor.execute("{ user { name } }").errors());
        assertEquals(1, executor.execute("{ users { posts } }").errors().size());
        assertEquals(1, executor.execute("{ users { name { first } } }").errors().size());
        assertNull(executor.execute("{ users { posts } }").data(), "nothing executes when validation fails");
    }

    @Test
    void depthAndCostLimits() {
        List<Field> feed = QueryParser.parse(FEED);
        assertEquals(5, QueryAnalyzer.depth(feed));
        assertEquals(4_220, QueryAnalyzer.cost(feed));

        BlogStore store = new BlogStore(3);
        Executor executor = new Executor(store, true, LIMITS);
        assertTrue(executor.execute(FEED).errors().isEmpty());
        assertTrue(executor.execute("{ users { posts { comments { author { posts { comments { author { name } } } } } } } }")
                .errors().getFirst().startsWith("Query depth 8"));
        store.resetLog();
        assertTrue(executor.execute("{ users(limit: 1000) { name posts { title } } }").errors().getFirst().startsWith("Query cost"));
        assertEquals(0, store.queryCount(), "rejected before touching the database");
    }
}
