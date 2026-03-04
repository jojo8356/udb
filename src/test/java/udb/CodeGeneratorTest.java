package udb;

import org.junit.jupiter.api.Test;
import udb.codegen.CodeGenerator;
import udb.parser.SchemaAST;
import udb.parser.SchemaParser;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CodeGeneratorTest {

    private Map<String, String> generate(String schema) {
        SchemaAST ast = SchemaParser.parse(schema);
        CodeGenerator gen = new CodeGenerator(ast, "com.example.db");
        return gen.generate();
    }

    @Test
    void generatesModelClass() {
        Map<String, String> files = generate("""
            model User {
                id Int @id @auto
                name String
                email String @unique
                age Int?
            }
            """);

        assertTrue(files.containsKey("User.java"));
        String code = files.get("User.java");
        assertTrue(code.contains("package com.example.db;"));
        assertTrue(code.contains("import udb.annotation.*;"));
        assertTrue(code.contains("@Model(table = \"users\")"));
        assertTrue(code.contains("public class User {"));
        assertTrue(code.contains("@Id"));
        assertTrue(code.contains("int id;"));
        assertTrue(code.contains("String name;"));
        assertTrue(code.contains("@Unique"));
        assertTrue(code.contains("String email;"));
        assertTrue(code.contains("@Nullable"));
        assertTrue(code.contains("Integer age;"));
        assertTrue(code.contains("public User() {}"));
        assertTrue(code.contains("public String getName()"));
        assertTrue(code.contains("public void setName(String name)"));
    }

    @Test
    void generatesModelWithCustomTable() {
        Map<String, String> files = generate("""
            model User {
                id Int @id @auto
                @@map("app_users")
            }
            """);

        String code = files.get("User.java");
        assertTrue(code.contains("@Model(table = \"app_users\")"));
    }

    @Test
    void generatesModelWithInheritance() {
        Map<String, String> files = generate("""
            model Admin extends User {
                level Int
            }
            """);

        String code = files.get("Admin.java");
        assertTrue(code.contains("public class Admin extends User {"));
    }

    @Test
    void generatesEnumClass() {
        Map<String, String> files = generate("""
            enum Role {
                ADMIN
                USER
                MODERATOR
            }
            """);

        assertTrue(files.containsKey("Role.java"));
        String code = files.get("Role.java");
        assertTrue(code.contains("package com.example.db;"));
        assertTrue(code.contains("public enum Role {"));
        assertTrue(code.contains("ADMIN, USER, MODERATOR"));
    }

    @Test
    void generatesUDBClient() {
        Map<String, String> files = generate("""
            model User {
                id Int @id @auto
                name String
            }
            model Post {
                id Int @id @auto
                title String
            }
            """);

        assertTrue(files.containsKey("UDBClient.java"));
        String code = files.get("UDBClient.java");
        assertTrue(code.contains("package com.example.db;"));
        assertTrue(code.contains("public final class UDBClient extends UDB {"));
        assertTrue(code.contains("public final ModelAccessor<User> user;"));
        assertTrue(code.contains("public final ModelAccessor<Post> post;"));
        assertTrue(code.contains("this.user = model(User.class);"));
        assertTrue(code.contains("this.post = model(Post.class);"));
        assertTrue(code.contains("public static UDBClient connect(UDBConfig config)"));
    }

    @Test
    void typeMapping() {
        Map<String, String> files = generate("""
            model TypeTest {
                id Int @id @auto
                longVal Long
                floatVal Float
                doubleVal Double
                boolVal Boolean
                strVal String
                dateTime DateTime
                date Date
                data Bytes
                jsonData Json
            }
            """);

        String code = files.get("TypeTest.java");
        assertTrue(code.contains("long longVal;"));
        assertTrue(code.contains("float floatVal;"));
        assertTrue(code.contains("double doubleVal;"));
        assertTrue(code.contains("boolean boolVal;"));
        assertTrue(code.contains("String strVal;"));
        assertTrue(code.contains("java.time.LocalDateTime dateTime;"));
        assertTrue(code.contains("java.time.LocalDate date;"));
        assertTrue(code.contains("byte[] data;"));
        assertTrue(code.contains("String jsonData;")); // Json maps to String
    }

    @Test
    void nullableTypesUseBoxed() {
        Map<String, String> files = generate("""
            model NullTest {
                id Int @id @auto
                intVal Int?
                longVal Long?
                floatVal Float?
                doubleVal Double?
                boolVal Boolean?
            }
            """);

        String code = files.get("NullTest.java");
        assertTrue(code.contains("Integer intVal;"));
        assertTrue(code.contains("Long longVal;"));
        assertTrue(code.contains("Float floatVal;"));
        assertTrue(code.contains("Double doubleVal;"));
        assertTrue(code.contains("Boolean boolVal;"));
    }

    @Test
    void listFieldsGenerateListType() {
        Map<String, String> files = generate("""
            model User {
                id Int @id @auto
                posts Post[]
            }
            """);

        String code = files.get("User.java");
        assertTrue(code.contains("java.util.List<Post> posts;"));
    }

    @Test
    void fieldAnnotations() {
        Map<String, String> files = generate("""
            model Product {
                id Int @id @auto
                name String @length(max: 100)
                description String @text
                code String @map("product_code")
                price Float @default(0.0)
                updatedAt DateTime @updatedAt
            }
            """);

        String code = files.get("Product.java");
        assertTrue(code.contains("@Length(max = 100)"));
        assertTrue(code.contains("@Text"));
        assertTrue(code.contains("@MapName(\"product_code\")"));
        assertTrue(code.contains("@Default(\"0.0\")"));
        assertTrue(code.contains("@UpdatedAt"));
    }

    @Test
    void completeSchemaGeneration() {
        Map<String, String> files = generate("""
            datasource db {
                driver "sqlite"
                url "jdbc:sqlite:app.db"
            }
            generator client {
                output "src/generated"
                package "com.example"
            }
            enum Role {
                ADMIN
                USER
            }
            model User {
                id Int @id @auto
                name String
                role Role
                posts Post[]
            }
            model Post {
                id Int @id @auto
                title String
                author User
            }
            """);

        assertEquals(4, files.size()); // User.java, Post.java, Role.java, UDBClient.java
        assertTrue(files.containsKey("User.java"));
        assertTrue(files.containsKey("Post.java"));
        assertTrue(files.containsKey("Role.java"));
        assertTrue(files.containsKey("UDBClient.java"));
    }
}
