package com.sysdesign.graphql.exec;

import java.util.Map;
import java.util.Set;

/**
 * The type system, equivalent to this SDL:
 * <pre>
 * type Query   { user(id: ID!): User   users(limit: Int = 10): [User!]! }
 * type User    { id: ID!  name: String!  email: String!  bio: String  posts: [Post!]! }
 * type Post    { id: ID!  title: String!  body: String!  author: User!  comments: [Comment!]! }
 * type Comment { id: ID!  text: String!  author: User! }
 * </pre>
 */
public final class Schema {

    private Schema() {
    }

    /** Return type of a field; {@code list} fields multiply the cost of everything below them. */
    public record FieldDef(String type, boolean list, Set<String> requiredArgs) {
        static FieldDef scalar(String type) {
            return new FieldDef(type, false, Set.of());
        }

        static FieldDef one(String type) {
            return new FieldDef(type, false, Set.of());
        }

        static FieldDef many(String type) {
            return new FieldDef(type, true, Set.of());
        }
    }

    public static final Set<String> SCALARS = Set.of("ID", "String", "Int");

    public static final Map<String, Map<String, FieldDef>> TYPES = Map.of(
            "Query", Map.of(
                    "user", new FieldDef("User", false, Set.of("id")),
                    "users", FieldDef.many("User")),
            "User", Map.of(
                    "id", FieldDef.scalar("ID"), "name", FieldDef.scalar("String"),
                    "email", FieldDef.scalar("String"), "bio", FieldDef.scalar("String"),
                    "posts", FieldDef.many("Post")),
            "Post", Map.of(
                    "id", FieldDef.scalar("ID"), "title", FieldDef.scalar("String"), "body", FieldDef.scalar("String"),
                    "author", FieldDef.one("User"), "comments", FieldDef.many("Comment")),
            "Comment", Map.of(
                    "id", FieldDef.scalar("ID"), "text", FieldDef.scalar("String"), "author", FieldDef.one("User")));
}
