package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Locale;

/**
 * A Java migration, for logic that is awkward in SQL. Flyway finds it on the classpath in package
 * {@code db.migration}, the same location as the SQL files, and versions it by its class name.
 * Keep it self-contained: don't call application services or entities, they will change later
 * and this migration must still run against an empty database years from now.
 */
public class V5__Lowercase_emails extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws Exception {
        try (Statement select = context.getConnection().createStatement();
             ResultSet rs = select.executeQuery("SELECT id, email FROM customer");
             PreparedStatement update = context.getConnection().prepareStatement("UPDATE customer SET email = ? WHERE id = ?")) {
            while (rs.next()) {
                update.setString(1, rs.getString("email").toLowerCase(Locale.ROOT));
                update.setLong(2, rs.getLong("id"));
                update.addBatch();
            }
            update.executeBatch();
        }
    }
}
