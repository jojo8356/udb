package udb;

import org.junit.jupiter.api.*;
import udb.model.User;
import udb.query.ModelAccessor;

import static org.junit.jupiter.api.Assertions.*;

class AggregationTest {

    static UDB db;
    static ModelAccessor<User> users;

    @BeforeAll
    static void setup() {
        db = UDB.connect("jdbc:sqlite::memory:");
        users = db.model(User.class);
        users.createTable();

        users.create(d -> d.set("name", "Alice").set("email", "alice@test.com").set("age", 25));
        users.create(d -> d.set("name", "Bob").set("email", "bob@test.com").set("age", 30));
        users.create(d -> d.set("name", "Charlie").set("email", "charlie@test.com").set("age", 35));
        users.create(d -> d.set("name", "Diana").set("email", "diana@test.com").set("age", 20));
    }

    @AfterAll
    static void cleanup() {
        db.close();
    }

    @Test
    void avgAll() {
        double avg = users.avg("age");
        assertEquals(27.5, avg, 0.01);
    }

    @Test
    void avgWithWhere() {
        double avg = users.avg("age", w -> w.field("age").gte(25));
        assertEquals(30.0, avg, 0.01);
    }

    @Test
    void sumAll() {
        double sum = users.sum("age");
        assertEquals(110.0, sum, 0.01);
    }

    @Test
    void sumWithWhere() {
        double sum = users.sum("age", w -> w.field("age").lt(30));
        assertEquals(45.0, sum, 0.01); // 25 + 20
    }

    @Test
    void minAll() {
        Object min = users.min("age");
        assertNotNull(min);
        assertEquals(20, ((Number) min).intValue());
    }

    @Test
    void maxAll() {
        Object max = users.max("age");
        assertNotNull(max);
        assertEquals(35, ((Number) max).intValue());
    }

    @Test
    void minWithWhere() {
        Object min = users.min("age", w -> w.field("age").gte(25));
        assertNotNull(min);
        assertEquals(25, ((Number) min).intValue());
    }

    @Test
    void maxWithWhere() {
        Object max = users.max("age", w -> w.field("age").lt(35));
        assertNotNull(max);
        assertEquals(30, ((Number) max).intValue());
    }
}
