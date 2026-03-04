# UDB

Minimalist Java ORM inspired by Prisma — zero boilerplate, auto-detected relations.

## Features

- **Fluent Query API** — `db.model(User.class).findMany(q -> q.where(w -> w.field("age").gte(18)))`
- **Schema DSL** — Prisma-like `schema.udb` with code generation for typed access
- **Auto-detected Relations** — OneToMany, ManyToOne, OneToOne from field types
- **Eager Loading** — `include("posts")`, nested `include("posts", "posts.comments")`
- **4 SQL Dialects** — SQLite, PostgreSQL, MySQL, MariaDB
- **Migrations** — Schema diffing, migration generation, push (dev mode)
- **Transactions** — Lambda-based with auto commit/rollback
- **Raw SQL** — Positional and named parameters
- **Aggregations** — `avg()`, `sum()`, `min()`, `max()` with optional filters
- **Zero Dependencies** — Only JDBC from the JDK; drivers are user-provided

## Requirements

- Java 21+
- Maven

## Quick Start

### 1. Define a model

```java
import udb.annotation.*;

@Model
public class User {
    @Id int id;
    String name;
    @Unique String email;
    Integer age;

    public User() {}
}
```

### 2. Connect and query

```java
import udb.UDB;

UDB db = UDB.connect("jdbc:sqlite:app.db");
db.push(User.class); // Create table

// Create
var user = db.model(User.class).create(d -> d
    .set("name", "Alice")
    .set("email", "alice@example.com")
    .set("age", 25));

// Find
var users = db.model(User.class).findMany(q -> q
    .where(w -> w.field("age").gte(18))
    .orderBy(o -> o.asc("name"))
    .take(10));

// Update
db.model(User.class).update(
    w -> w.field("email").eq("alice@example.com"),
    d -> d.set("age", 26));

// Delete
db.model(User.class).delete(w -> w.field("id").eq(1));

db.close();
```

### 3. Map-based queries

```java
// Create with Map
var user = db.model(User.class).create(Map.of(
    "name", "Bob",
    "email", "bob@example.com"));

// Find with Map
var results = db.model(User.class).findMany(Map.of("role", "ADMIN"));
```

## Relations

```java
@Model
public class Post {
    @Id int id;
    String title;
    int authorId;
    Author author;      // ManyToOne (auto-detected)

    public Post() {}
}

@Model
public class Author {
    @Id int id;
    String name;
    List<Post> posts;    // OneToMany (auto-detected)

    public Author() {}
}

// Eager loading
var authors = db.model(Author.class).findMany(q -> q
    .include("posts"));

// Nested includes
var authors = db.model(Author.class).findMany(q -> q
    .include("posts", "posts.comments"));
```

## Transactions

```java
db.transaction(tx -> {
    tx.model(User.class).create(d -> d.set("name", "Alice").set("email", "a@test.com"));
    tx.model(User.class).create(d -> d.set("name", "Bob").set("email", "b@test.com"));
    // Auto-commit on success, auto-rollback on exception
});

// With return value
long count = db.transaction(tx ->
    tx.model(User.class).count());
```

## Raw SQL

```java
// Positional params
var users = db.raw(User.class, "SELECT * FROM users WHERE age > ?", 18);

// Named params
var users = db.raw(User.class,
    "SELECT * FROM users WHERE age > :minAge",
    Map.of("minAge", 18));

// Execute
db.rawExec("UPDATE users SET role = ?", "ADMIN");

// Scalar
long count = db.rawScalar(Long.class, "SELECT COUNT(*) FROM users");
```

## Aggregations

```java
var users = db.model(User.class);

double avgAge = users.avg("age");
double totalAge = users.sum("age");
Object youngest = users.min("age");
Object oldest = users.max("age");

// With filters
double avgAdult = users.avg("age", w -> w.field("age").gte(18));
```

## Migrations

```java
// Dev mode: push schema directly
db.pushDiff(User.class, Post.class);

// Generate migration SQL
var migrator = db.migrator();
String sql = migrator.generateMigration("add_posts", List.of(userMeta, postMeta));

// Apply migration
migrator.apply("001_init", sqlContent);

// Check status
var applied = migrator.status();

// Reset (drops all tables)
migrator.reset();
```

## Schema DSL

Define your schema in `schema.udb`:

```prisma
datasource db {
    driver "sqlite"
    url "jdbc:sqlite:app.db"
}

generator client {
    output "src/generated"
    package "com.example.db"
}

enum Role {
    ADMIN
    USER
}

model User {
    id    Int     @id @auto
    name  String  @length(max: 50)
    email String  @unique
    role  Role    @default(USER)
    age   Int?
    posts Post[]
    @@map("users")
}

model Post {
    id      Int      @id @auto
    title   String
    content String?  @text
    author  User
    @@index([title])
}
```

Parse and generate typed code:

```java
SchemaAST ast = SchemaParser.parse(schemaContent);
CodeGenerator gen = new CodeGenerator(ast, "com.example.db");
Map<String, String> files = gen.generate();
// files: User.java, Post.java, Role.java, UDBClient.java
```

## Annotations

| Annotation | Target | Description |
|---|---|---|
| `@Model` | Class | Marks a class as a database model |
| `@Id` | Field | Primary key (auto-increment by default) |
| `@Unique` | Field | Unique constraint |
| `@Nullable` | Field | Allow null values |
| `@Default("value")` | Field | Default value |
| `@Length(max=255)` | Field | String length constraint |
| `@Text` | Field | Use TEXT column type |
| `@MapName("col")` | Field/Class | Custom column/table name |
| `@UpdatedAt` | Field | Auto-update timestamp |
| `@Index` | Field | Database index |

## Project Structure

```
src/main/java/udb/
├── UDB.java                 // Main client
├── UDBConfig.java           // Configuration
├── annotation/              // 11 annotations
├── codegen/                 // Code generator
├── connection/              // Connection pool
├── exception/               // 5 exception types
├── migration/               // Diff engine, migrator
├── parser/                  // Schema DSL lexer/parser
├── query/                   // Query builder, model accessor
├── schema/                  // Metadata, annotation scanner
└── sql/                     // SQL dialects, builder, mapper
```

## License

MIT
