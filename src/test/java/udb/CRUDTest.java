package udb;

import org.junit.jupiter.api.*;
import udb.exception.UDBException;
import udb.exception.UniqueConstraintException;
import udb.model.User;
import udb.query.WhereBuilder;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CRUDTest {

    private UDB db;

    @BeforeEach
    void setUp() {
        db = UDB.connect("jdbc:sqlite::memory:");
        db.model(User.class).createTable();
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    // -- Create --

    @Test
    void createWithBuilder() {
        User user = db.model(User.class).create(d -> d
                .set("name", "Alice")
                .set("email", "alice@mail.com")
                .set("age", 25));

        assertNotNull(user);
        assertTrue(user.getId() > 0);
        assertEquals("Alice", user.getName());
        assertEquals("alice@mail.com", user.getEmail());
        assertEquals(25, user.getAge());
    }

    @Test
    void createWithMap() {
        User user = db.model(User.class).create(Map.of(
                "name", "Bob",
                "email", "bob@mail.com",
                "age", 30));

        assertNotNull(user);
        assertEquals("Bob", user.getName());
        assertEquals("bob@mail.com", user.getEmail());
    }

    @Test
    void createManyWithBuilder() {
        List<User> users = db.model(User.class).createMany(
                d -> d.set("name", "Alice").set("email", "a@mail.com").set("age", 25),
                d -> d.set("name", "Bob").set("email", "b@mail.com").set("age", 30),
                d -> d.set("name", "Charlie").set("email", "c@mail.com").set("age", 35));

        assertEquals(3, users.size());
    }

    @Test
    void createManyWithMap() {
        List<User> users = db.model(User.class).createMany(
                Map.of("name", "Alice", "email", "a@mail.com"),
                Map.of("name", "Bob", "email", "b@mail.com"));

        assertEquals(2, users.size());
    }

    @Test
    void createDuplicateEmailThrows() {
        db.model(User.class).create(Map.of("name", "Alice", "email", "same@mail.com"));
        assertThrows(UniqueConstraintException.class, () ->
                db.model(User.class).create(Map.of("name", "Bob", "email", "same@mail.com")));
    }

    // -- FindMany --

    @Test
    void findManyAll() {
        createTestUsers();
        List<User> users = db.model(User.class).findMany();
        assertEquals(3, users.size());
    }

    @Test
    void findManyWithWhereBuilder() {
        createTestUsers();
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> w.field("age").gte(25)));
        assertEquals(2, users.size());
    }

    @Test
    void findManyWithMap() {
        createTestUsers();
        List<User> admins = db.model(User.class).findMany(Map.of("role", "ADMIN"));
        assertEquals(1, admins.size());
        assertEquals("Charlie", admins.getFirst().getName());
    }

    @Test
    void findManyWithMapMultipleFields() {
        createTestUsers();
        List<User> users = db.model(User.class).findMany(Map.of("role", "USER", "name", "Alice"));
        assertEquals(1, users.size());
    }

    @Test
    void findManyWithOrderBy() {
        createTestUsers();
        List<User> users = db.model(User.class).findMany(q -> q
                .orderBy(o -> o.field("name").asc()));
        assertEquals("Alice", users.getFirst().getName());
        assertEquals("Charlie", users.getLast().getName());
    }

    @Test
    void findManyWithSkipTake() {
        createTestUsers();
        List<User> users = db.model(User.class).findMany(q -> q
                .orderBy(o -> o.field("name").asc())
                .skip(1)
                .take(1));
        assertEquals(1, users.size());
        assertEquals("Bob", users.getFirst().getName());
    }

    @Test
    void findManyWithCombinedQuery() {
        createTestUsers();
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> w.field("age").gte(20))
                .orderBy(o -> o.field("age").desc())
                .take(2));
        assertEquals(2, users.size());
        assertEquals("Charlie", users.getFirst().getName());
    }

    // -- FindFirst --

    @Test
    void findFirst() {
        createTestUsers();
        User user = db.model(User.class).findFirst(q -> q
                .where(w -> w.field("age").gte(18))
                .orderBy(o -> o.field("age").asc()));
        assertNotNull(user);
        assertEquals("Alice", user.getName());
    }

    @Test
    void findFirstWithMap() {
        createTestUsers();
        User user = db.model(User.class).findFirst(Map.of("role", "ADMIN"));
        assertNotNull(user);
        assertEquals("Charlie", user.getName());
    }

    @Test
    void findFirstReturnsNullWhenNotFound() {
        User user = db.model(User.class).findFirst(q -> q
                .where(w -> w.field("name").eq("Nobody")));
        assertNull(user);
    }

    // -- FindUnique --

    @Test
    void findUniqueByIdBuilder() {
        createTestUsers();
        User user = db.model(User.class).findUnique(w -> w.field("id").eq(1));
        assertNotNull(user);
        assertEquals("Alice", user.getName());
    }

    @Test
    void findUniqueByMap() {
        createTestUsers();
        User user = db.model(User.class).findUnique(Map.of("email", "bob@mail.com"));
        assertNotNull(user);
        assertEquals("Bob", user.getName());
    }

    @Test
    void findUniqueReturnsNullWhenNotFound() {
        User user = db.model(User.class).findUnique(w -> w.field("id").eq(999));
        assertNull(user);
    }

    // -- Update --

    @Test
    void updateWithBuilder() {
        createTestUsers();
        User updated = db.model(User.class).update(
                w -> w.field("id").eq(1),
                d -> d.set("name", "Alice Updated").set("age", 26));
        assertNotNull(updated);
        assertEquals("Alice Updated", updated.getName());
        assertEquals(26, updated.getAge());
    }

    @Test
    void updateWithMap() {
        createTestUsers();
        User updated = db.model(User.class).update(
                Map.of("id", 1),
                Map.of("name", "Alice Updated"));
        assertNotNull(updated);
        assertEquals("Alice Updated", updated.getName());
    }

    @Test
    void updateMany() {
        createTestUsers();
        int count = db.model(User.class).updateMany(
                w -> w.field("role").eq("USER"),
                d -> d.set("role", "MODERATOR"));
        assertEquals(2, count);
    }

    @Test
    void updateManyWithMap() {
        createTestUsers();
        int count = db.model(User.class).updateMany(
                Map.of("role", "USER"),
                Map.of("role", "MODERATOR"));
        assertEquals(2, count);
    }

    // -- Upsert --

    @Test
    void upsertCreatesWhenNotFound() {
        User user = db.model(User.class).upsert(
                w -> w.field("email").eq("new@mail.com"),
                d -> d.set("name", "New User").set("email", "new@mail.com").set("age", 20),
                d -> d.set("name", "Updated"));
        assertNotNull(user);
        assertEquals("New User", user.getName());
    }

    @Test
    void upsertUpdatesWhenFound() {
        createTestUsers();
        User user = db.model(User.class).upsert(
                w -> w.field("email").eq("alice@mail.com"),
                d -> d.set("name", "New Alice").set("email", "alice@mail.com"),
                d -> d.set("name", "Alice Upserted"));
        assertNotNull(user);
        assertEquals("Alice Upserted", user.getName());
    }

    @Test
    void upsertWithMap() {
        createTestUsers();
        User user = db.model(User.class).upsert(
                Map.of("email", "alice@mail.com"),
                Map.of("name", "New Alice", "email", "alice@mail.com"),
                Map.of("name", "Alice Upserted"));
        assertEquals("Alice Upserted", user.getName());
    }

    // -- Delete --

    @Test
    void deleteWithBuilder() {
        createTestUsers();
        User deleted = db.model(User.class).delete(w -> w.field("id").eq(1));
        assertNotNull(deleted);
        assertEquals("Alice", deleted.getName());
        assertEquals(2, db.model(User.class).count());
    }

    @Test
    void deleteWithMap() {
        createTestUsers();
        User deleted = db.model(User.class).delete(Map.of("id", 1));
        assertNotNull(deleted);
        assertEquals(2, db.model(User.class).count());
    }

    @Test
    void deleteReturnsNullWhenNotFound() {
        User deleted = db.model(User.class).delete(w -> w.field("id").eq(999));
        assertNull(deleted);
    }

    @Test
    void deleteManyWithBuilder() {
        createTestUsers();
        int count = db.model(User.class).deleteMany(w -> w.field("role").eq("USER"));
        assertEquals(2, count);
        assertEquals(1, db.model(User.class).count());
    }

    @Test
    void deleteManyWithMap() {
        createTestUsers();
        int count = db.model(User.class).deleteMany(Map.of("role", "USER"));
        assertEquals(2, count);
    }

    @Test
    void deleteAll() {
        createTestUsers();
        int count = db.model(User.class).deleteAll();
        assertEquals(3, count);
        assertEquals(0, db.model(User.class).count());
    }

    // -- Count / Exists --

    @Test
    void count() {
        createTestUsers();
        assertEquals(3, db.model(User.class).count());
    }

    @Test
    void countWithBuilder() {
        createTestUsers();
        assertEquals(2, db.model(User.class).count(w -> w.field("role").eq("USER")));
    }

    @Test
    void countWithMap() {
        createTestUsers();
        assertEquals(1, db.model(User.class).count(Map.of("role", "ADMIN")));
    }

    @Test
    void existsTrue() {
        createTestUsers();
        assertTrue(db.model(User.class).exists(w -> w.field("email").eq("alice@mail.com")));
    }

    @Test
    void existsFalse() {
        assertFalse(db.model(User.class).exists(w -> w.field("email").eq("nobody@mail.com")));
    }

    @Test
    void existsWithMap() {
        createTestUsers();
        assertTrue(db.model(User.class).exists(Map.of("email", "alice@mail.com")));
        assertFalse(db.model(User.class).exists(Map.of("email", "nobody@mail.com")));
    }

    // -- Map with unknown field --

    @Test
    void mapWithUnknownFieldThrows() {
        assertThrows(Exception.class, () ->
                db.model(User.class).findMany(Map.of("fake", 1)));
    }

    // -- Helper --

    private void createTestUsers() {
        db.model(User.class).create(Map.of("name", "Alice", "email", "alice@mail.com", "age", 20, "role", "USER"));
        db.model(User.class).create(Map.of("name", "Bob", "email", "bob@mail.com", "age", 25, "role", "USER"));
        db.model(User.class).create(Map.of("name", "Charlie", "email", "charlie@mail.com", "age", 35, "role", "ADMIN"));
    }
}
