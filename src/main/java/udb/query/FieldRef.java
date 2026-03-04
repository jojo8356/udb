package udb.query;

import java.util.List;

public final class FieldRef {

    private final String fieldName;
    private final String columnName;

    FieldRef(String fieldName, String columnName) {
        this.fieldName = fieldName;
        this.columnName = columnName;
    }

    public Condition eq(Object value) {
        return new Condition.FieldCondition(fieldName, columnName, Op.EQ, value);
    }

    public Condition neq(Object value) {
        return new Condition.FieldCondition(fieldName, columnName, Op.NEQ, value);
    }

    public Condition gt(Object value) {
        return new Condition.FieldCondition(fieldName, columnName, Op.GT, value);
    }

    public Condition gte(Object value) {
        return new Condition.FieldCondition(fieldName, columnName, Op.GTE, value);
    }

    public Condition lt(Object value) {
        return new Condition.FieldCondition(fieldName, columnName, Op.LT, value);
    }

    public Condition lte(Object value) {
        return new Condition.FieldCondition(fieldName, columnName, Op.LTE, value);
    }

    public Condition in(Object... values) {
        return new Condition.FieldCondition(fieldName, columnName, Op.IN, List.of(values));
    }

    public Condition notIn(Object... values) {
        return new Condition.FieldCondition(fieldName, columnName, Op.NOT_IN, List.of(values));
    }

    public Condition contains(String value) {
        return new Condition.FieldCondition(fieldName, columnName, Op.LIKE, "%" + value + "%");
    }

    public Condition startsWith(String value) {
        return new Condition.FieldCondition(fieldName, columnName, Op.LIKE, value + "%");
    }

    public Condition endsWith(String value) {
        return new Condition.FieldCondition(fieldName, columnName, Op.LIKE, "%" + value);
    }

    public Condition isNull() {
        return new Condition.FieldCondition(fieldName, columnName, Op.IS_NULL, null);
    }

    public Condition isNotNull() {
        return new Condition.FieldCondition(fieldName, columnName, Op.IS_NOT_NULL, null);
    }
}
