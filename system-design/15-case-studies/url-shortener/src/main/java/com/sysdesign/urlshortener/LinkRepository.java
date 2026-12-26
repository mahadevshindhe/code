package com.sysdesign.urlshortener;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class LinkRepository {

    private final JdbcClient jdbc;
    private final JdbcTemplate jdbcTemplate;

    public LinkRepository(JdbcClient jdbc, JdbcTemplate jdbcTemplate) {
        this.jdbc = jdbc;
        this.jdbcTemplate = jdbcTemplate;
    }

    public long nextId() {
        return jdbc.sql("SELECT nextval('link_id_seq')").query(Long.class).single();
    }

    /** Empty when the code is already taken. The primary key decides, so concurrent requests cannot both win. */
    public Optional<Link> insert(String code, String longUrl, Integer expiresInDays) {
        return jdbc.sql("""
                        INSERT INTO links (code, long_url, expires_at)
                        VALUES (:code, :longUrl, now() + make_interval(days => CAST(:days AS int)))
                        ON CONFLICT (code) DO NOTHING
                        RETURNING *
                        """)
                .param("code", code)
                .param("longUrl", longUrl)
                .param("days", expiresInDays)
                .query(Link.class)
                .optional();
    }

    public Optional<Link> find(String code) {
        return jdbc.sql("SELECT * FROM links WHERE code = :code").param("code", code).query(Link.class).optional();
    }

    /** All or nothing, so the caller can safely retry the whole batch. */
    @Transactional
    public void addClicks(Map<String, Long> clicksByCode) {
        // Sorted: two instances updating the same rows in different orders could deadlock.
        List<Object[]> rows = new TreeMap<>(clicksByCode).entrySet().stream()
                .map(e -> new Object[] {e.getValue(), e.getKey()})
                .toList();
        jdbcTemplate.batchUpdate("UPDATE links SET clicks = clicks + ? WHERE code = ?", rows);
    }
}
