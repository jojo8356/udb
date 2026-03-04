package udb;

import org.junit.jupiter.api.Test;
import udb.parser.SchemaAST;
import udb.parser.SchemaAST.*;
import udb.parser.SchemaParser;

import static org.junit.jupiter.api.Assertions.*;

class SchemaParserTest {

    @Test
    void parseSimpleModel() {
        SchemaAST ast = SchemaParser.parse("""
            model User {
                id Int @id @auto
                name String
                email String @unique
            }
            """);

        assertEquals(1, ast.models().size());
        ModelDef user = ast.models().getFirst();
        assertEquals("User", user.name());
        assertNull(user.parent());
        assertEquals(3, user.fields().size());

        FieldDef id = user.fields().get(0);
        assertEquals("id", id.name());
        assertEquals("Int", id.typeName());
        assertFalse(id.nullable());
        assertFalse(id.isList());
        assertEquals(2, id.attributes().size());
        assertEquals("id", id.attributes().get(0).name());
        assertEquals("auto", id.attributes().get(1).name());

        FieldDef email = user.fields().get(2);
        assertEquals("email", email.name());
        assertEquals("String", email.typeName());
        assertEquals(1, email.attributes().size());
        assertEquals("unique", email.attributes().getFirst().name());
    }

    @Test
    void parseNullableAndListFields() {
        SchemaAST ast = SchemaParser.parse("""
            model Post {
                id Int @id @auto
                title String
                content String?
                tags Tag[]
            }
            """);

        ModelDef post = ast.models().getFirst();
        assertEquals(4, post.fields().size());

        FieldDef content = post.fields().get(2);
        assertTrue(content.nullable());
        assertFalse(content.isList());

        FieldDef tags = post.fields().get(3);
        assertFalse(tags.nullable());
        assertTrue(tags.isList());
        assertEquals("Tag", tags.typeName());
    }

    @Test
    void parseFieldAttributes() {
        SchemaAST ast = SchemaParser.parse("""
            model Product {
                id Int @id @auto
                name String @length(max: 100)
                price Float @default(0.0)
                code String @map("product_code")
            }
            """);

        ModelDef product = ast.models().getFirst();

        FieldDef name = product.fields().get(1);
        FieldAttribute lengthAttr = name.attributes().getFirst();
        assertEquals("length", lengthAttr.name());
        assertEquals("100", lengthAttr.arg(0));

        FieldDef price = product.fields().get(2);
        FieldAttribute defaultAttr = price.attributes().getFirst();
        assertEquals("default", defaultAttr.name());
        assertEquals("0.0", defaultAttr.arg(0));

        FieldDef code = product.fields().get(3);
        FieldAttribute mapAttr = code.attributes().getFirst();
        assertEquals("map", mapAttr.name());
        assertEquals("product_code", mapAttr.arg(0));
    }

    @Test
    void parseModelAttributes() {
        SchemaAST ast = SchemaParser.parse("""
            model User {
                id Int @id @auto
                name String
                email String
                @@map("users_table")
                @@index([name, email])
            }
            """);

        ModelDef user = ast.models().getFirst();
        assertEquals(2, user.attributes().size());

        ModelAttribute map = user.attributes().get(0);
        assertEquals("map", map.name());
        assertEquals("users_table", map.args().getFirst());

        ModelAttribute index = user.attributes().get(1);
        assertEquals("index", index.name());
        assertEquals(2, index.args().size());
        assertEquals("name", index.args().get(0));
        assertEquals("email", index.args().get(1));
    }

    @Test
    void parseModelExtends() {
        SchemaAST ast = SchemaParser.parse("""
            model Admin extends User {
                level Int
            }
            """);

        ModelDef admin = ast.models().getFirst();
        assertEquals("Admin", admin.name());
        assertEquals("User", admin.parent());
        assertEquals(1, admin.fields().size());
    }

    @Test
    void parseEnum() {
        SchemaAST ast = SchemaParser.parse("""
            enum Role {
                ADMIN
                USER
                MODERATOR
            }
            """);

        assertEquals(1, ast.enums().size());
        EnumDef role = ast.enums().getFirst();
        assertEquals("Role", role.name());
        assertEquals(3, role.values().size());
        assertEquals("ADMIN", role.values().get(0));
        assertEquals("USER", role.values().get(1));
        assertEquals("MODERATOR", role.values().get(2));
    }

    @Test
    void parseDatasource() {
        SchemaAST ast = SchemaParser.parse("""
            datasource db {
                driver "sqlite"
                url "jdbc:sqlite:test.db"
            }
            """);

        assertNotNull(ast.datasource());
        assertEquals("db", ast.datasource().name());
        assertEquals("sqlite", ast.datasource().driver());
        assertEquals("jdbc:sqlite:test.db", ast.datasource().url());
    }

    @Test
    void parseGenerator() {
        SchemaAST ast = SchemaParser.parse("""
            generator client {
                output "src/generated"
                package "com.example.db"
            }
            """);

        assertNotNull(ast.generator());
        assertEquals("client", ast.generator().name());
        assertEquals("src/generated", ast.generator().output());
        assertEquals("com.example.db", ast.generator().packageName());
    }

    @Test
    void parseCompleteSchema() {
        SchemaAST ast = SchemaParser.parse("""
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
                name String @length(max: 50)
                email String @unique
                role Role @default(USER)
                age Int?
                posts Post[]
                @@map("users")
            }

            model Post {
                id Int @id @auto
                title String
                content String? @text
                author User
                createdAt DateTime @default(now)
            }
            """);

        assertNotNull(ast.datasource());
        assertNotNull(ast.generator());
        assertEquals(1, ast.enums().size());
        assertEquals(2, ast.models().size());

        ModelDef user = ast.models().get(0);
        assertEquals("User", user.name());
        assertEquals(6, user.fields().size());
        assertEquals(1, user.attributes().size());

        ModelDef post = ast.models().get(1);
        assertEquals("Post", post.name());
        assertEquals(5, post.fields().size());
    }

    @Test
    void parseComments() {
        SchemaAST ast = SchemaParser.parse("""
            // This is a comment
            model User {
                // Another comment
                id Int @id @auto
                name String // inline comment
            }
            """);

        assertEquals(1, ast.models().size());
        assertEquals(2, ast.models().getFirst().fields().size());
    }

    @Test
    void parseDatasourceWithEnv() {
        SchemaAST ast = SchemaParser.parse("""
            datasource db {
                driver "postgresql"
                url env("DATABASE_URL")
            }
            """);

        assertNotNull(ast.datasource());
        assertEquals("postgresql", ast.datasource().driver());
        assertEquals("env(DATABASE_URL)", ast.datasource().url());
    }
}
