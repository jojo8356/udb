package udb.query;

import udb.schema.FieldMeta;
import udb.schema.ModelMeta;

import java.util.ArrayList;
import java.util.List;

public final class WhereBuilder {

    private final ModelMeta meta;
    private final List<Condition> conditions = new ArrayList<>();

    WhereBuilder(ModelMeta meta) {
        this.meta = meta;
    }

    public FieldRef field(String name) {
        FieldMeta fm = meta.fieldByName(name);
        return new FieldRef(fm.name(), fm.columnName());
    }

    // -- Logical operators --

    public static Condition and(Condition... conditions) {
        return new Condition.LogicalGroup(Condition.LogicalGroup.LogicalOp.AND, List.of(conditions));
    }

    public static Condition or(Condition... conditions) {
        return new Condition.LogicalGroup(Condition.LogicalGroup.LogicalOp.OR, List.of(conditions));
    }

    public static Condition not(Condition condition) {
        return new Condition.LogicalGroup(Condition.LogicalGroup.LogicalOp.NOT, List.of(condition));
    }

    // -- Internal --

    void addCondition(Condition condition) {
        conditions.add(condition);
    }

    Condition build() {
        if (conditions.isEmpty()) {
            return null;
        }
        if (conditions.size() == 1) {
            return conditions.getFirst();
        }
        return new Condition.LogicalGroup(Condition.LogicalGroup.LogicalOp.AND, List.copyOf(conditions));
    }
}
