package udb;

import org.junit.jupiter.api.*;
import udb.migration.DiffEngine;
import udb.migration.MigrationGenerator;
import udb.migration.Migrator;
import udb.migration.SchemaChange;
import udb.model.User;
import udb.schema.ModelMeta;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MigrationTest {

    @Test
    void pushCreatesTableFromScratch() {
        try (UDB db = UDB.connect("jdbc:sqlite::memory:")) {
            List<String> sqls = db.pushDiff(User.class);

            assertFalse(sqls.isEmpty());
            assertTrue(sqls.getFirst().contains("CREATE TABLE"));

            // Verify table exists by inserting
            var users = db.model(User.class);
            users.create(d -> d.set("name", "Alice").set("email", "alice@test.com"));
            assertEquals(1, users.count());
        }
    }

    @Test
    void pushIsIdempotent() {
        try (UDB db = UDB.connect("jdbc:sqlite::memory:")) {
            // First push creates
            List<String> first = db.pushDiff(User.class);
            assertFalse(first.isEmpty());

            // Second push does nothing
            List<String> second = db.pushDiff(User.class);
            assertTrue(second.isEmpty(), "Second push should produce no changes");
        }
    }

    @Test
    void diffDetectsNewTable() {
        try (UDB db = UDB.connect("jdbc:sqlite::memory:")) {
            ModelMeta userMeta = db.metaFor(User.class);
            var conn = db.acquireConnection();
            try {
                List<SchemaChange> changes = DiffEngine.diff(List.of(userMeta), conn, db.dialect());
                assertEquals(1, changes.size());
                assertInstanceOf(SchemaChange.CreateTable.class, changes.getFirst());
            } finally {
                db.releaseConnection(conn);
            }
        }
    }

    @Test
    void diffDetectsNoChanges() {
        try (UDB db = UDB.connect("jdbc:sqlite::memory:")) {
            db.push(User.class); // Create normally
            ModelMeta userMeta = db.metaFor(User.class);
            var conn = db.acquireConnection();
            try {
                List<SchemaChange> changes = DiffEngine.diff(List.of(userMeta), conn, db.dialect());
                assertTrue(changes.isEmpty());
            } finally {
                db.releaseConnection(conn);
            }
        }
    }

    @Test
    void generateMigrationSQL() {
        try (UDB db = UDB.connect("jdbc:sqlite::memory:")) {
            ModelMeta userMeta = db.metaFor(User.class);
            Migrator migrator = db.migrator();

            String sql = migrator.generateMigration("init", List.of(userMeta));
            assertNotNull(sql);
            assertTrue(sql.contains("CREATE TABLE"));
            assertTrue(sql.contains("Migration: init"));
        }
    }

    @Test
    void applyMigration() {
        try (UDB db = UDB.connect("jdbc:sqlite::memory:")) {
            Migrator migrator = db.migrator();
            String sql = "CREATE TABLE IF NOT EXISTS \"test_table\" (\"id\" INTEGER PRIMARY KEY AUTOINCREMENT, \"name\" TEXT)";
            migrator.apply("001_create_test", sql);

            var status = migrator.status();
            assertEquals(1, status.size());
            assertEquals("001_create_test", status.getFirst().name());
        }
    }

    @Test
    void applyMigrationIsIdempotent() {
        try (UDB db = UDB.connect("jdbc:sqlite::memory:")) {
            Migrator migrator = db.migrator();
            String sql = "CREATE TABLE IF NOT EXISTS \"test_table\" (\"id\" INTEGER PRIMARY KEY AUTOINCREMENT)";
            migrator.apply("001_init", sql);
            migrator.apply("001_init", sql); // Should not fail

            var status = migrator.status();
            assertEquals(1, status.size());
        }
    }

    @Test
    void resetDropsAllTables() {
        try (UDB db = UDB.connect("jdbc:sqlite::memory:")) {
            db.push(User.class);
            var users = db.model(User.class);
            users.create(d -> d.set("name", "Test").set("email", "test@test.com"));

            db.migrator().reset();

            // Table should be gone — pushDiff should recreate
            List<String> sqls = db.pushDiff(User.class);
            assertFalse(sqls.isEmpty());
            assertTrue(sqls.getFirst().contains("CREATE TABLE"));
        }
    }

    @Test
    void migrationSQLGeneration() {
        try (UDB db = UDB.connect("jdbc:sqlite::memory:")) {
            ModelMeta userMeta = db.metaFor(User.class);
            var conn = db.acquireConnection();
            try {
                List<SchemaChange> changes = DiffEngine.diff(List.of(userMeta), conn, db.dialect());
                List<String> sqls = MigrationGenerator.toSQL(changes, db.dialect());

                assertFalse(sqls.isEmpty());
                String createSQL = sqls.getFirst();
                assertTrue(createSQL.contains("CREATE TABLE"));
                assertTrue(createSQL.contains("\"users\""));
                assertTrue(createSQL.contains("\"id\""));
                assertTrue(createSQL.contains("\"name\""));
                assertTrue(createSQL.contains("\"email\""));
            } finally {
                db.releaseConnection(conn);
            }
        }
    }
}
