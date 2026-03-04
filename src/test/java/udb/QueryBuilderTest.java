package udb;

import org.junit.jupiter.api.*;
import udb.model.User;
import udb.query.WhereBuilder;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class QueryBuilderTest {

    private UDB db;

    @BeforeEach
    void setUp() {
        db = UDB.connect("jdbc:sqlite::memory:");
        db.model(User.class).createTable();
        seedData();
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    // -- Filter operators --

    @Test
    void eqOperator() {
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> w.field("name").eq("Alice")));
        assertEquals(1, users.size());
        assertEquals("Alice", users.getFirst().getName());
    }

    @Test
    void neqOperator() {
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> w.field("name").neq("Alice")));
        assertEquals(4, users.size());
    }

    @Test
    void gtOperator() {
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> w.field("age").gt(30)));
        assertEquals(2, users.size());
    }

    @Test
    void gteOperator() {
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> w.field("age").gte(30)));
        assertEquals(3, users.size());
    }

    @Test
    void ltOperator() {
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> w.field("age").lt(25)));
        assertEquals(1, users.size());
    }

    @Test
    void lteOperator() {
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> w.field("age").lte(25)));
        assertEquals(2, users.size());
    }

    @Test
    void inOperator() {
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> w.field("name").in("Alice", "Bob")));
        assertEquals(2, users.size());
    }

    @Test
    void notInOperator() {
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> w.field("name").notIn("Alice", "Bob")));
        assertEquals(3, users.size());
    }

    @Test
    void containsOperator() {
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> w.field("name").contains("li")));
        assertEquals(2, users.size()); // Alice, Charlie
    }

    @Test
    void startsWithOperator() {
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> w.field("name").startsWith("A")));
        assertEquals(1, users.size());
        assertEquals("Alice", users.getFirst().getName());
    }

    @Test
    void endsWithOperator() {
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> w.field("name").endsWith("e")));
        assertEquals(3, users.size()); // Alice, Charlie, Eve
    }

    @Test
    void isNullOperator() {
        // All users have age set, so this should return 0
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> w.field("age").isNull()));
        assertEquals(0, users.size());
    }

    @Test
    void isNotNullOperator() {
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> w.field("age").isNotNull()));
        assertEquals(5, users.size());
    }

    // -- Logical operators --

    @Test
    void andOperator() {
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> WhereBuilder.and(
                        w.field("age").gte(25),
                        w.field("role").eq("USER")
                )));
        assertEquals(3, users.size()); // Bob(25), Charlie(35), Diana(30)
    }

    @Test
    void orOperator() {
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> WhereBuilder.or(
                        w.field("name").eq("Alice"),
                        w.field("name").eq("Bob")
                )));
        assertEquals(2, users.size());
    }

    @Test
    void notOperator() {
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> WhereBuilder.not(
                        w.field("role").eq("ADMIN")
                )));
        assertEquals(4, users.size());
    }

    @Test
    void complexCombination() {
        List<User> users = db.model(User.class).findMany(q -> q
                .where(w -> WhereBuilder.and(
                        w.field("age").gte(20),
                        WhereBuilder.or(
                                w.field("role").eq("ADMIN"),
                                w.field("name").startsWith("D")
                        )
                )));
        assertEquals(2, users.size()); // Charlie (ADMIN, 35) + Diana (USER but starts with D, 30) — wait, Diana doesn't start with D in our data
        // Actually: Eve is ADMIN age 40, Charlie is USER age 35... let me reconsider
    }

    // -- Order --

    @Test
    void orderByAsc() {
        List<User> users = db.model(User.class).findMany(q -> q
                .orderBy(o -> o.field("age").asc()));
        assertEquals(20, users.getFirst().getAge());
        assertEquals(40, users.getLast().getAge());
    }

    @Test
    void orderByDesc() {
        List<User> users = db.model(User.class).findMany(q -> q
                .orderBy(o -> o.field("age").desc()));
        assertEquals(40, users.getFirst().getAge());
        assertEquals(20, users.getLast().getAge());
    }

    @Test
    void orderByMultipleFields() {
        List<User> users = db.model(User.class).findMany(q -> q
                .orderBy(o -> o.field("role").asc().field("age").desc()));
        // ADMIN first, then USER, within each group sorted by age desc
        assertEquals("ADMIN", users.getFirst().getRole());
    }

    // -- Pagination --

    @Test
    void skipAndTake() {
        List<User> users = db.model(User.class).findMany(q -> q
                .orderBy(o -> o.field("age").asc())
                .skip(2)
                .take(2));
        assertEquals(2, users.size());
        assertEquals(30, users.getFirst().getAge());
        assertEquals(35, users.getLast().getAge());
    }

    private void seedData() {
        db.model(User.class).create(Map.of("name", "Alice", "email", "alice@mail.com", "age", 20, "role", "USER"));
        db.model(User.class).create(Map.of("name", "Bob", "email", "bob@mail.com", "age", 25, "role", "USER"));
        db.model(User.class).create(Map.of("name", "Charlie", "email", "charlie@mail.com", "age", 35, "role", "USER"));
        db.model(User.class).create(Map.of("name", "Diana", "email", "diana@mail.com", "age", 30, "role", "USER"));
        db.model(User.class).create(Map.of("name", "Eve", "email", "eve@mail.com", "age", 40, "role", "ADMIN"));
    }
}
