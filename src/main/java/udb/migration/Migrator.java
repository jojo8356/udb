package udb.migration;

import udb.exception.MigrationException;
import udb.exception.UDBException;
import udb.schema.ModelMeta;
import udb.sql.SQLDialect;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public final class Migrator {

    private static final String MIGRATION_TABLE = "_udb_migrations";

    private final Supplier<Connection> connectionSupplier;
    private final java.util.function.Consumer<Connection> connectionReleaser;
    private final SQLDialect dialect;

    public Migrator(Supplier<Connection> connectionSupplier,
                    java.util.function.Consumer<Connection> connectionReleaser,
                    SQLDialect dialect) {
        this.connectionSupplier = connectionSupplier;
        this.connectionReleaser = connectionReleaser;
        this.dialect = dialect;
    }

    /**
     * Push schema directly (dev mode) — applies all changes without recording migrations.
     */
    public List<String> push(List<ModelMeta> models) {
        Connection conn = connectionSupplier.get();
        try {
            List<SchemaChange> changes = DiffEngine.diff(models, conn, dialect);
            List<String> sqlStatements = MigrationGenerator.toSQL(changes, dialect);

            Statement stmt = conn.createStatement();
            for (String sql : sqlStatements) {
                stmt.execute(sql);
            }
            stmt.close();

            return sqlStatements;
        } catch (SQLException e) {
            throw new MigrationException("Push failed", e);
        } finally {
            connectionReleaser.accept(conn);
        }
    }

    /**
     * Generate a migration (SQL file content) by diffing schema vs DB.
     */
    public String generateMigration(String name, List<ModelMeta> models) {
        Connection conn = connectionSupplier.get();
        try {
            List<SchemaChange> changes = DiffEngine.diff(models, conn, dialect);
            if (changes.isEmpty()) return null;

            List<String> sqlStatements = MigrationGenerator.toSQL(changes, dialect);
            StringBuilder sb = new StringBuilder();
            sb.append("-- Migration: ").append(name).append("\n");
            sb.append("-- Generated: ").append(LocalDateTime.now()).append("\n\n");
            for (String sql : sqlStatements) {
                sb.append(sql).append(";\n\n");
            }
            return sb.toString();
        } finally {
            connectionReleaser.accept(conn);
        }
    }

    /**
     * Apply a migration SQL string and record it.
     */
    public void apply(String migrationName, String sql) {
        Connection conn = connectionSupplier.get();
        try {
            ensureMigrationTable(conn);

            // Check if already applied
            if (isApplied(conn, migrationName)) {
                return;
            }

            conn.setAutoCommit(false);
            try {
                // Execute migration SQL
                Statement stmt = conn.createStatement();
                for (String line : sql.split(";")) {
                    String trimmed = line.trim();
                    if (!trimmed.isEmpty() && !trimmed.startsWith("--")) {
                        stmt.execute(trimmed);
                    }
                }
                stmt.close();

                // Record migration
                recordMigration(conn, migrationName);
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw new MigrationException("Migration failed: " + migrationName, e);
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new MigrationException("Migration failed: " + migrationName, e);
        } finally {
            connectionReleaser.accept(conn);
        }
    }

    /**
     * List applied migrations.
     */
    public List<MigrationRecord> status() {
        Connection conn = connectionSupplier.get();
        try {
            ensureMigrationTable(conn);
            return getAppliedMigrations(conn);
        } finally {
            connectionReleaser.accept(conn);
        }
    }

    /**
     * Reset: drop all tables and clear migration history.
     */
    public void reset() {
        Connection conn = connectionSupplier.get();
        try {
            // Get all tables
            DatabaseMetaData md = conn.getMetaData();
            ResultSet rs = md.getTables(null, null, "%", new String[]{"TABLE"});
            List<String> tables = new ArrayList<>();
            while (rs.next()) {
                tables.add(rs.getString("TABLE_NAME"));
            }
            rs.close();

            Statement stmt = conn.createStatement();
            for (String table : tables) {
                if (!table.startsWith("sqlite_")) {
                    stmt.execute("DROP TABLE IF EXISTS " + dialect.quote(table));
                }
            }
            stmt.close();
        } catch (SQLException e) {
            throw new MigrationException("Reset failed", e);
        } finally {
            connectionReleaser.accept(conn);
        }
    }

    private void ensureMigrationTable(Connection conn) {
        try {
            Statement stmt = conn.createStatement();
            stmt.execute("CREATE TABLE IF NOT EXISTS " + dialect.quote(MIGRATION_TABLE) + " ("
                    + dialect.quote("name") + " TEXT NOT NULL UNIQUE, "
                    + dialect.quote("applied_at") + " TEXT NOT NULL"
                    + ")");
            stmt.close();
        } catch (SQLException e) {
            throw new UDBException("Failed to create migration table", e);
        }
    }

    private boolean isApplied(Connection conn, String name) {
        try {
            PreparedStatement stmt = conn.prepareStatement(
                    "SELECT COUNT(*) FROM " + dialect.quote(MIGRATION_TABLE)
                            + " WHERE " + dialect.quote("name") + " = ?");
            stmt.setString(1, name);
            ResultSet rs = stmt.executeQuery();
            boolean applied = rs.next() && rs.getInt(1) > 0;
            rs.close();
            stmt.close();
            return applied;
        } catch (SQLException e) {
            throw new UDBException("Failed to check migration status", e);
        }
    }

    private void recordMigration(Connection conn, String name) throws SQLException {
        PreparedStatement stmt = conn.prepareStatement(
                "INSERT INTO " + dialect.quote(MIGRATION_TABLE) + " ("
                        + dialect.quote("name") + ", " + dialect.quote("applied_at")
                        + ") VALUES (?, ?)");
        stmt.setString(1, name);
        stmt.setString(2, LocalDateTime.now().toString());
        stmt.executeUpdate();
        stmt.close();
    }

    private List<MigrationRecord> getAppliedMigrations(Connection conn) {
        List<MigrationRecord> records = new ArrayList<>();
        try {
            Statement stmt = conn.createStatement();
            ResultSet rs = stmt.executeQuery(
                    "SELECT " + dialect.quote("name") + ", " + dialect.quote("applied_at")
                            + " FROM " + dialect.quote(MIGRATION_TABLE)
                            + " ORDER BY " + dialect.quote("applied_at"));
            while (rs.next()) {
                records.add(new MigrationRecord(rs.getString("name"), rs.getString("applied_at")));
            }
            rs.close();
            stmt.close();
        } catch (SQLException e) {
            throw new UDBException("Failed to list migrations", e);
        }
        return records;
    }

    public record MigrationRecord(String name, String appliedAt) {}
}
