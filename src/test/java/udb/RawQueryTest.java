package udb;

import org.junit.jupiter.api.*;
import udb.model.User;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RawQueryTest {

    private UDB db;

    @BeforeEach
    void setUp() {
        db = UDB.connect("jdbc:sqlite::memory:");
        db.model(User.class).createTable();
        db.model(User.class).create(Map.of("name", "Alice", "email", "alice@mail.com", "age", 25));
        db.model(User.class).create(Map.of("name", "Bob", "email", "bob@mail.com", "age", 30));
        db.model(User.class).create(Map.of("name", "Charlie", "email", "charlie@mail.com", "age", 35));
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    @Test
    void rawSelectWithPositionalParams() {
        List<User> users = db.raw(User.class,
                "SELECT * FROM \"users\" WHERE \"age\" > ?", 27);
        assertEquals(2, users.size());
    }

    @Test
    void rawSelectWithNamedParams() {
        List<User> users = db.raw(User.class,
                "SELECT * FROM \"users\" WHERE \"age\" > :minAge AND \"name\" LIKE :pattern",
                Map.of("minAge", 27, "pattern", "%o%"));
        assertEquals(1, users.size());
        assertEquals("Bob", users.getFirst().getName());
    }

    @Test
    void rawExec() {
        int affected = db.rawExec(
                "UPDATE \"users\" SET \"role\" = ? WHERE \"age\" > ?", "SENIOR", 28);
        assertEquals(2, affected);
    }

    @Test
    void rawScalar() {
        Object count = db.rawScalar(Object.class, "SELECT COUNT(*) FROM \"users\"");
        assertNotNull(count);
        assertTrue(((Number) count).longValue() == 3);
    }
}
