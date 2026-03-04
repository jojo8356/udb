package udb.schema;

import java.lang.reflect.Field;

public final class FieldMeta {

    private final Field field;
    private final String name;
    private final String columnName;
    private final Class<?> javaType;
    private final boolean id;
    private final boolean autoIncrement;
    private final boolean unique;
    private final boolean nullable;
    private final boolean text;
    private final boolean updatedAt;
    private final String defaultValue;
    private final int lengthMin;
    private final int lengthMax;

    FieldMeta(Field field, String name, String columnName, Class<?> javaType,
              boolean id, boolean autoIncrement, boolean unique, boolean nullable,
              boolean text, boolean updatedAt, String defaultValue,
              int lengthMin, int lengthMax) {
        this.field = field;
        this.name = name;
        this.columnName = columnName;
        this.javaType = javaType;
        this.id = id;
        this.autoIncrement = autoIncrement;
        this.unique = unique;
        this.nullable = nullable;
        this.text = text;
        this.updatedAt = updatedAt;
        this.defaultValue = defaultValue;
        this.lengthMin = lengthMin;
        this.lengthMax = lengthMax;
    }

    public Field field() { return field; }
    public String name() { return name; }
    public String columnName() { return columnName; }
    public Class<?> javaType() { return javaType; }
    public boolean isId() { return id; }
    public boolean isAutoIncrement() { return autoIncrement; }
    public boolean isUnique() { return unique; }
    public boolean isNullable() { return nullable; }
    public boolean isText() { return text; }
    public boolean isUpdatedAt() { return updatedAt; }
    public String defaultValue() { return defaultValue; }
    public int lengthMin() { return lengthMin; }
    public int lengthMax() { return lengthMax; }

    public boolean isRelation() {
        return false;
    }

    public boolean isPrimitive() {
        return javaType.isPrimitive();
    }
}
