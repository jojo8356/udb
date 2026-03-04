package udb.schema;

import java.lang.reflect.Field;

public final class RelationMeta {

    private final Field field;
    private final String name;
    private final RelationType type;
    private final Class<?> targetModel;
    private final String fkColumn;
    private final String joinTable;

    RelationMeta(Field field, String name, RelationType type, Class<?> targetModel,
                 String fkColumn, String joinTable) {
        this.field = field;
        this.name = name;
        this.type = type;
        this.targetModel = targetModel;
        this.fkColumn = fkColumn;
        this.joinTable = joinTable;
    }

    public Field field() { return field; }
    public String name() { return name; }
    public RelationType type() { return type; }
    public Class<?> targetModel() { return targetModel; }
    public String fkColumn() { return fkColumn; }
    public String joinTable() { return joinTable; }
}
