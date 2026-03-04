package udb;

import org.junit.jupiter.api.Test;
import udb.model.User;
import udb.schema.AnnotationScanner;
import udb.schema.FieldMeta;
import udb.schema.ModelMeta;
import udb.exception.SchemaException;

import static org.junit.jupiter.api.Assertions.*;

class AnnotationScannerTest {

    @Test
    void scanUserModel() {
        ModelMeta meta = AnnotationScanner.scan(User.class);

        assertEquals("users", meta.tableName());
        assertEquals(User.class, meta.modelClass());
        assertNotNull(meta.idField());
        assertEquals("id", meta.idField().name());
        assertTrue(meta.idField().isAutoIncrement());
    }

    @Test
    void scanFieldTypes() {
        ModelMeta meta = AnnotationScanner.scan(User.class);

        FieldMeta nameField = meta.fieldByName("name");
        assertEquals(String.class, nameField.javaType());
        assertEquals("name", nameField.columnName());

        FieldMeta ageField = meta.fieldByName("age");
        assertEquals(Integer.class, ageField.javaType());
        assertTrue(ageField.isNullable());

        FieldMeta emailField = meta.fieldByName("email");
        assertTrue(emailField.isUnique());
    }

    @Test
    void scanDefaults() {
        ModelMeta meta = AnnotationScanner.scan(User.class);

        FieldMeta bioField = meta.fieldByName("bio");
        assertEquals("", bioField.defaultValue());

        FieldMeta roleField = meta.fieldByName("role");
        assertEquals("USER", roleField.defaultValue());
    }

    @Test
    void snakeCaseConversion() {
        assertEquals("user_name", AnnotationScanner.toSnakeCase("userName"));
        assertEquals("created_at", AnnotationScanner.toSnakeCase("createdAt"));
        assertEquals("id", AnnotationScanner.toSnakeCase("id"));
        assertEquals("html_parser", AnnotationScanner.toSnakeCase("htmlParser"));
    }

    @Test
    void unknownFieldThrows() {
        ModelMeta meta = AnnotationScanner.scan(User.class);
        assertThrows(SchemaException.class, () -> meta.fieldByName("nonexistent"));
    }

    @Test
    void noModelAnnotationThrows() {
        assertThrows(SchemaException.class, () -> AnnotationScanner.scan(String.class));
    }
}
