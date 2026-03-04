package udb;

import org.junit.jupiter.api.*;
import udb.model.User;

import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class TransactionTest {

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

    @Test
    void transactionCommits() {
        db.transaction(tx -> {
            tx.model(User.class).create(Map.of("name", "Alice", "email", "alice@mail.com"));
            tx.model(User.class).create(Map.of("name", "Bob", "email", "bob@mail.com"));
        });

        assertEquals(2, db.model(User.class).count());
    }

    @Test
    void transactionRollsBackOnException() {
        db.model(User.class).create(Map.of("name", "Existing", "email", "existing@mail.com"));

        assertThrows(RuntimeException.class, () -> {
            db.transaction((Consumer<UDB>) tx -> {
                tx.model(User.class).create(Map.of("name", "New", "email", "new@mail.com"));
                throw new RuntimeException("Simulated error");
            });
        });

        // Only the pre-existing record should remain
        assertEquals(1, db.model(User.class).count());
    }

    @Test
    void transactionWithResult() {
        User result = db.transaction(tx -> {
            User user = tx.model(User.class).create(Map.of("name", "Alice", "email", "alice@mail.com"));
            return user;
        });

        assertNotNull(result);
        assertEquals("Alice", result.getName());
        assertEquals(1, db.model(User.class).count());
    }
}
