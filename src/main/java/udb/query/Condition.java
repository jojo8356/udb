package udb.query;

import java.util.List;

public sealed interface Condition permits Condition.FieldCondition, Condition.LogicalGroup {

    record FieldCondition(String fieldName, String columnName, Op op, Object value) implements Condition {}

    record LogicalGroup(LogicalOp operator, List<Condition> children) implements Condition {
        public enum LogicalOp { AND, OR, NOT }
    }
}
