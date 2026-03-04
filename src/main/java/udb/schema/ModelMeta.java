package udb.schema;

import udb.exception.SchemaException;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class ModelMeta {

    private final Class<?> modelClass;
    private final String tableName;
    private final List<FieldMeta> fields;
    private final FieldMeta idField;
    private final List<RelationMeta> relations;
    private final Map<String, FieldMeta> fieldsByName;
    private final Map<String, FieldMeta> fieldsByColumn;

    ModelMeta(Class<?> modelClass, String tableName, List<FieldMeta> fields,
              FieldMeta idField, List<RelationMeta> relations) {
        this.modelClass = modelClass;
        this.tableName = tableName;
        this.fields = Collections.unmodifiableList(fields);
        this.idField = idField;
        this.relations = Collections.unmodifiableList(relations);
        this.fieldsByName = fields.stream()
                .collect(Collectors.toUnmodifiableMap(FieldMeta::name, f -> f));
        this.fieldsByColumn = fields.stream()
                .collect(Collectors.toUnmodifiableMap(FieldMeta::columnName, f -> f));
    }

    public Class<?> modelClass() { return modelClass; }
    public String tableName() { return tableName; }
    public List<FieldMeta> fields() { return fields; }
    public FieldMeta idField() { return idField; }
    public List<RelationMeta> relations() { return relations; }

    public FieldMeta fieldByName(String name) {
        FieldMeta f = fieldsByName.get(name);
        if (f == null) {
            throw new SchemaException("Unknown field: " + name + " on model " + modelClass.getSimpleName());
        }
        return f;
    }

    public FieldMeta fieldByColumn(String column) {
        return fieldsByColumn.get(column);
    }

    public void validateField(String name) {
        if (!fieldsByName.containsKey(name)) {
            throw new SchemaException("Unknown field: " + name + " on model " + modelClass.getSimpleName());
        }
    }
}
