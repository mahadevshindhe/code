package com.sysdesign.flyway;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.configuration.FluentConfiguration;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/** Small helpers around the Flyway API and plain JDBC; Spring Boot does the Flyway part for you. */
public final class Migrations {

    public static final String CLASSPATH = "classpath:db/migration";

    private Migrations() {
    }

    public static String url(String dbName) {
        return "jdbc:h2:mem:" + dbName + ";DB_CLOSE_DELAY=-1";
    }

    /** @param target highest version to apply, or null for all */
    public static Flyway flyway(String url, String target, String location) {
        FluentConfiguration cfg = Flyway.configure()
                .dataSource(url, "sa", "")
                .locations(location);
        if (target != null) {
            cfg = cfg.target(target);
        }
        return cfg.load();
    }

    /** One line per migration, like {@code flyway info}. */
    public static List<String> info(Flyway flyway) {
        List<String> out = new ArrayList<>();
        for (MigrationInfo m : flyway.info().all()) {
            out.add(String.format("%-4s %-28s %-10s %s",
                    m.getVersion() == null ? "R" : m.getVersion().getVersion(),
                    m.getDescription(), m.getType(), m.getState().getDisplayName()));
        }
        return out;
    }

    /** Rows as "col1 | col2" strings. */
    public static List<String> query(String url, String sql) throws SQLException {
        try (Connection c = DriverManager.getConnection(url, "sa", "");
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(sql)) {
            int cols = rs.getMetaData().getColumnCount();
            List<String> rows = new ArrayList<>();
            while (rs.next()) {
                StringBuilder row = new StringBuilder();
                for (int i = 1; i <= cols; i++) {
                    row.append(i > 1 ? " | " : "").append(rs.getString(i));
                }
                rows.add(row.toString());
            }
            return rows;
        }
    }
}
