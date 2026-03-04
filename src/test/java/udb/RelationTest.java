package udb;

import org.junit.jupiter.api.*;
import udb.model.Article;
import udb.model.Author;
import udb.model.Comment;
import udb.query.ModelAccessor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class RelationTest {

    static UDB db;
    static ModelAccessor<Author> authors;
    static ModelAccessor<Article> articles;
    static ModelAccessor<Comment> comments;

    @BeforeAll
    static void setup() {
        db = UDB.connect("jdbc:sqlite::memory:");
        authors = db.model(Author.class);
        articles = db.model(Article.class);
        comments = db.model(Comment.class);

        authors.createTable();
        articles.createTable();
        comments.createTable();

        // Seed data
        Author a1 = authors.create(Map.of("name", "Alice"));
        Author a2 = authors.create(Map.of("name", "Bob"));

        articles.create(Map.of("title", "Java Basics", "authorId", a1.getId()));
        articles.create(Map.of("title", "Advanced Java", "authorId", a1.getId()));
        articles.create(Map.of("title", "Python 101", "authorId", a2.getId()));

        // Comments on first article
        Article first = articles.findFirst(q -> q.where(w -> w.field("title").eq("Java Basics")));
        comments.create(Map.of("text", "Great article!", "articleId", first.getId()));
        comments.create(Map.of("text", "Very helpful", "articleId", first.getId()));
    }

    @AfterAll
    static void cleanup() {
        db.close();
    }

    @Test
    @Order(1)
    void includeOneToMany() {
        List<Author> result = authors.findMany(q -> q.include("articles"));

        Author alice = result.stream().filter(a -> a.getName().equals("Alice")).findFirst().orElseThrow();
        assertNotNull(alice.getArticles());
        assertEquals(2, alice.getArticles().size());

        Author bob = result.stream().filter(a -> a.getName().equals("Bob")).findFirst().orElseThrow();
        assertNotNull(bob.getArticles());
        assertEquals(1, bob.getArticles().size());
        assertEquals("Python 101", bob.getArticles().getFirst().getTitle());
    }

    @Test
    @Order(2)
    void includeManyToOne() {
        List<Article> result = articles.findMany(q -> q.include("author"));

        for (Article article : result) {
            assertNotNull(article.getAuthor(), "Author should be loaded for " + article.getTitle());
        }

        Article python = result.stream()
                .filter(a -> a.getTitle().equals("Python 101")).findFirst().orElseThrow();
        assertEquals("Bob", python.getAuthor().getName());
    }

    @Test
    @Order(3)
    void includeNestedRelation() {
        List<Author> result = authors.findMany(q -> q.include("articles", "articles.comments"));

        Author alice = result.stream().filter(a -> a.getName().equals("Alice")).findFirst().orElseThrow();
        assertNotNull(alice.getArticles());
        assertEquals(2, alice.getArticles().size());

        Article javaBasics = alice.getArticles().stream()
                .filter(a -> a.getTitle().equals("Java Basics")).findFirst().orElseThrow();
        assertNotNull(javaBasics.getComments());
        assertEquals(2, javaBasics.getComments().size());
    }

    @Test
    @Order(4)
    void includeWithFindFirst() {
        Author alice = authors.findFirst(q -> q
                .where(w -> w.field("name").eq("Alice"))
                .include("articles"));

        assertNotNull(alice);
        assertNotNull(alice.getArticles());
        assertEquals(2, alice.getArticles().size());
    }

    @Test
    @Order(5)
    void includeReturnsEmptyListWhenNoRelated() {
        // Create an author with no articles
        Author lonely = authors.create(Map.of("name", "Charlie"));

        List<Author> result = authors.findMany(q -> q
                .where(w -> w.field("name").eq("Charlie"))
                .include("articles"));

        assertEquals(1, result.size());
        assertNotNull(result.getFirst().getArticles());
        assertTrue(result.getFirst().getArticles().isEmpty());
    }

    @Test
    @Order(6)
    void unknownRelationThrows() {
        assertThrows(Exception.class, () ->
                authors.findMany(q -> q.include("nonexistent")));
    }
}
