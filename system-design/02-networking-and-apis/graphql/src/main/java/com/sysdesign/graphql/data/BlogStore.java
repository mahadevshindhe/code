package com.sysdesign.graphql.data;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Stand-in for the database: every method is one SQL query, and they are counted and logged. */
public final class BlogStore {

    public record User(long id, String name, String email, String bio) {
    }

    public record Post(long id, long authorId, String title, String body) {
    }

    public record Comment(long id, long postId, long authorId, String text) {
    }

    private final List<User> users = new ArrayList<>();
    private final List<Post> posts = new ArrayList<>();
    private final List<Comment> comments = new ArrayList<>();
    private final List<String> log = new ArrayList<>();

    /** {@code userCount} users with 3 posts each and 2 comments per post. */
    public BlogStore(int userCount) {
        for (long u = 1; u <= userCount; u++) {
            users.add(new User(u, "user" + u, "user" + u + "@example.com", "Bio of user " + u + ". " + "Lorem ipsum ".repeat(10)));
            for (int p = 0; p < 3; p++) {
                long postId = posts.size() + 1;
                posts.add(new Post(postId, u, "Post " + postId, "Body of post " + postId + ". " + "Lorem ipsum dolor sit amet ".repeat(20)));
                for (int c = 0; c < 2; c++) {
                    comments.add(new Comment(comments.size() + 1, postId, (postId + c) % userCount + 1, "Comment on post " + postId));
                }
            }
        }
    }

    public List<User> users(int limit) {
        log.add("SELECT * FROM users LIMIT " + limit);
        return users.stream().limit(limit).toList();
    }

    public Map<Long, List<User>> usersByIds(Collection<Long> ids) {
        log.add("SELECT * FROM users WHERE id IN " + ids(ids));
        return users.stream().filter(u -> ids.contains(u.id())).collect(Collectors.groupingBy(User::id));
    }

    public Map<Long, List<Post>> postsByAuthorIds(Collection<Long> authorIds) {
        log.add("SELECT * FROM posts WHERE author_id IN " + ids(authorIds));
        return posts.stream().filter(p -> authorIds.contains(p.authorId())).collect(Collectors.groupingBy(Post::authorId));
    }

    public Map<Long, List<Comment>> commentsByPostIds(Collection<Long> postIds) {
        log.add("SELECT * FROM comments WHERE post_id IN " + ids(postIds));
        return comments.stream().filter(c -> postIds.contains(c.postId())).collect(Collectors.groupingBy(Comment::postId));
    }

    public List<String> log() {
        return log;
    }

    public int queryCount() {
        return log.size();
    }

    public void resetLog() {
        log.clear();
    }

    private static String ids(Collection<Long> ids) {
        String all = ids.stream().map(String::valueOf).collect(Collectors.joining(","));
        return "(" + (all.length() > 40 ? all.substring(0, 37) + "..." : all) + ")";
    }
}
