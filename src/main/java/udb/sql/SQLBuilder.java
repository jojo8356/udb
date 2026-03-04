package udb.sql;

import udb.query.Condition;
import udb.query.Condition.FieldCondition;
import udb.query.Condition.LogicalGroup;
import udb.query.Op;
import udb.query.OrderEntry;
import udb.query.QueryBuilder;
import udb.schema.FieldMeta;
import udb.schema.ModelMeta;
import utools.UConvert;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class SQLBuilder {

    private SQLBuilder() {}

    public record PreparedSQL(String sql, List<Object> params) {}

    // -- SELECT --

    public static PreparedSQL buildSelect(ModelMeta meta, QueryBuilder<?> query, SQLDialect dialect) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT ");

        // Columns
        List<String> selectFields = query != null ? query.selectFields() : null;
        if (selectFields != null && !selectFields.isEmpty()) {
            sql.append(selectFields.stream()
                    .map(name -> dialect.quote(meta.fieldByName(name).columnName()))
                    .collect(Collectors.joining(", ")));
        } else {
            sql.append(meta.fields().stream()
                    .map(f -> dialect.quote(f.columnName()))
                    .collect(Collectors.joining(", ")));
        }

        sql.append(" FROM ").append(dialect.quote(meta.tableName()));

        // WHERE
        if (query != null && query.whereCondition() != null) {
            sql.append(" WHERE ");
            appendCondition(sql, params, query.whereCondition(), dialect);
        }

        // ORDER BY
        if (query != null && !query.orderEntries().isEmpty()) {
            sql.append(" ORDER BY ");
            sql.append(query.orderEntries().stream()
                    .map(e -> dialect.quote(e.columnName()) + " " + e.direction().name())
                    .collect(Collectors.joining(", ")));
        }

        // LIMIT / OFFSET
        if (query != null) {
            sql.append(dialect.limitOffsetClause(query.takeLimit(), query.skipOffset()));
        }

        return new PreparedSQL(sql.toString(), params);
    }

    public static PreparedSQL buildSelectAll(ModelMeta meta, SQLDialect dialect) {
        return buildSelect(meta, null, dialect);
    }

    // -- SELECT with Map where --

    public static PreparedSQL buildSelectWithMap(ModelMeta meta, Map<String, Object> where, SQLDialect dialect) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT ");

        sql.append(meta.fields().stream()
                .map(f -> dialect.quote(f.columnName()))
                .collect(Collectors.joining(", ")));
        sql.append(" FROM ").append(dialect.quote(meta.tableName()));

        if (!where.isEmpty()) {
            sql.append(" WHERE ");
            appendMapWhere(sql, params, where, meta, dialect);
        }

        return new PreparedSQL(sql.toString(), params);
    }

    // -- INSERT --

    public static PreparedSQL buildInsert(ModelMeta meta, Map<String, Object> values, SQLDialect dialect) {
        List<Object> params = new ArrayList<>();
        List<String> columns = new ArrayList<>();
        List<String> placeholders = new ArrayList<>();

        for (FieldMeta f : meta.fields()) {
            if (f.isId() && f.isAutoIncrement()) continue;

            Object value = values.get(f.name());
            if (value != null || !f.isId()) {
                columns.add(dialect.quote(f.columnName()));
                if (value != null) {
                    placeholders.add("?");
                    params.add(convertValue(value));
                } else if (f.defaultValue() != null) {
                    if ("now".equals(f.defaultValue())) {
                        placeholders.add(dialect.currentTimestampFunc());
                    } else {
                        placeholders.add("?");
                        params.add(f.defaultValue());
                    }
                } else if (f.isNullable()) {
                    placeholders.add("?");
                    params.add(null);
                } else {
                    continue;
                }
            }
        }

        // Remove trailing empty entries
        while (columns.size() > placeholders.size()) {
            columns.removeLast();
        }

        StringBuilder sql = new StringBuilder("INSERT INTO ");
        sql.append(dialect.quote(meta.tableName()));
        sql.append(" (").append(String.join(", ", columns)).append(")");
        sql.append(" VALUES (").append(String.join(", ", placeholders)).append(")");

        return new PreparedSQL(sql.toString(), params);
    }

    // -- UPDATE --

    public static PreparedSQL buildUpdate(ModelMeta meta, Condition where, Map<String, Object> data,
                                          SQLDialect dialect) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("UPDATE ");
        sql.append(dialect.quote(meta.tableName()));
        sql.append(" SET ");

        List<String> setClauses = new ArrayList<>();
        for (Map.Entry<String, Object> entry : data.entrySet()) {
            FieldMeta fm = meta.fieldByName(entry.getKey());
            setClauses.add(dialect.quote(fm.columnName()) + " = ?");
            params.add(convertValue(entry.getValue()));
        }
        sql.append(String.join(", ", setClauses));

        if (where != null) {
            sql.append(" WHERE ");
            appendCondition(sql, params, where, dialect);
        }

        return new PreparedSQL(sql.toString(), params);
    }

    public static PreparedSQL buildUpdateWithMap(ModelMeta meta, Map<String, Object> where,
                                                  Map<String, Object> data, SQLDialect dialect) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("UPDATE ");
        sql.append(dialect.quote(meta.tableName()));
        sql.append(" SET ");

        List<String> setClauses = new ArrayList<>();
        for (Map.Entry<String, Object> entry : data.entrySet()) {
            FieldMeta fm = meta.fieldByName(entry.getKey());
            setClauses.add(dialect.quote(fm.columnName()) + " = ?");
            params.add(convertValue(entry.getValue()));
        }
        sql.append(String.join(", ", setClauses));

        if (!where.isEmpty()) {
            sql.append(" WHERE ");
            appendMapWhere(sql, params, where, meta, dialect);
        }

        return new PreparedSQL(sql.toString(), params);
    }

    // -- DELETE --

    public static PreparedSQL buildDelete(ModelMeta meta, Condition where, SQLDialect dialect) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("DELETE FROM ");
        sql.append(dialect.quote(meta.tableName()));

        if (where != null) {
            sql.append(" WHERE ");
            appendCondition(sql, params, where, dialect);
        }

        return new PreparedSQL(sql.toString(), params);
    }

    public static PreparedSQL buildDeleteWithMap(ModelMeta meta, Map<String, Object> where, SQLDialect dialect) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("DELETE FROM ");
        sql.append(dialect.quote(meta.tableName()));

        if (!where.isEmpty()) {
            sql.append(" WHERE ");
            appendMapWhere(sql, params, where, meta, dialect);
        }

        return new PreparedSQL(sql.toString(), params);
    }

    // -- COUNT --

    public static PreparedSQL buildCount(ModelMeta meta, Condition where, SQLDialect dialect) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM ");
        sql.append(dialect.quote(meta.tableName()));

        if (where != null) {
            sql.append(" WHERE ");
            appendCondition(sql, params, where, dialect);
        }

        return new PreparedSQL(sql.toString(), params);
    }

    public static PreparedSQL buildCountWithMap(ModelMeta meta, Map<String, Object> where, SQLDialect dialect) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM ");
        sql.append(dialect.quote(meta.tableName()));

        if (!where.isEmpty()) {
            sql.append(" WHERE ");
            appendMapWhere(sql, params, where, meta, dialect);
        }

        return new PreparedSQL(sql.toString(), params);
    }

    // -- CREATE TABLE (DDL) --

    public static String buildCreateTable(ModelMeta meta, SQLDialect dialect) {
        StringBuilder sql = new StringBuilder("CREATE TABLE IF NOT EXISTS ");
        sql.append(dialect.quote(meta.tableName()));
        sql.append(" (\n");

        List<String> columnDefs = new ArrayList<>();
        List<String> constraints = new ArrayList<>();

        for (FieldMeta f : meta.fields()) {
            StringBuilder col = new StringBuilder("  ");
            col.append(dialect.quote(f.columnName()));
            col.append(" ");

            if (f.isId() && f.isAutoIncrement()) {
                col.append(dialect.autoIncrementDef());
            } else {
                col.append(dialect.typeFor(f.javaType(), f.isText(), f.lengthMax()));
                if (f.isId()) col.append(" PRIMARY KEY");
                if (!f.isNullable() && !f.isId()) col.append(" NOT NULL");
                if (f.isUnique()) col.append(" UNIQUE");
                if (f.defaultValue() != null) {
                    col.append(" DEFAULT ");
                    if ("now".equals(f.defaultValue())) {
                        col.append(dialect.currentTimestampFunc());
                    } else if ("true".equals(f.defaultValue()) || "false".equals(f.defaultValue())) {
                        col.append(dialect.booleanLiteral(UConvert.toBool(f.defaultValue())));
                    } else {
                        col.append("'").append(f.defaultValue()).append("'");
                    }
                }
            }

            columnDefs.add(col.toString());
        }

        // FK constraints from relations (skip if column already exists as a regular field)
        java.util.Set<String> existingColumns = new java.util.HashSet<>();
        for (FieldMeta f : meta.fields()) {
            existingColumns.add(f.columnName());
        }
        for (var rel : meta.relations()) {
            if (rel.fkColumn() != null && !existingColumns.contains(rel.fkColumn())) {
                String fkType = dialect.typeFor(int.class, false, 255);
                columnDefs.add("  " + dialect.quote(rel.fkColumn()) + " " + fkType);
            }
        }

        sql.append(String.join(",\n", columnDefs));
        if (!constraints.isEmpty()) {
            sql.append(",\n");
            sql.append(String.join(",\n", constraints));
        }
        sql.append("\n)");

        return sql.toString();
    }

    // -- Condition rendering --

    @SuppressWarnings("unchecked")
    private static void appendCondition(StringBuilder sql, List<Object> params,
                                         Condition condition, SQLDialect dialect) {
        switch (condition) {
            case FieldCondition fc -> {
                sql.append(dialect.quote(fc.columnName()));
                switch (fc.op()) {
                    case IS_NULL -> sql.append(" IS NULL");
                    case IS_NOT_NULL -> sql.append(" IS NOT NULL");
                    case IN, NOT_IN -> {
                        sql.append(" ").append(fc.op().sql()).append(" (");
                        List<Object> values = (List<Object>) fc.value();
                        for (int i = 0; i < values.size(); i++) {
                            if (i > 0) sql.append(", ");
                            sql.append("?");
                            params.add(convertValue(values.get(i)));
                        }
                        sql.append(")");
                    }
                    default -> {
                        sql.append(" ").append(fc.op().sql()).append(" ?");
                        params.add(convertValue(fc.value()));
                    }
                }
            }
            case LogicalGroup lg -> {
                switch (lg.operator()) {
                    case NOT -> {
                        sql.append("NOT (");
                        appendCondition(sql, params, lg.children().getFirst(), dialect);
                        sql.append(")");
                    }
                    case AND, OR -> {
                        sql.append("(");
                        for (int i = 0; i < lg.children().size(); i++) {
                            if (i > 0) sql.append(" ").append(lg.operator().name()).append(" ");
                            appendCondition(sql, params, lg.children().get(i), dialect);
                        }
                        sql.append(")");
                    }
                }
            }
        }
    }

    private static void appendMapWhere(StringBuilder sql, List<Object> params,
                                        Map<String, Object> where, ModelMeta meta, SQLDialect dialect) {
        boolean first = true;
        for (Map.Entry<String, Object> entry : where.entrySet()) {
            if (!first) sql.append(" AND ");
            first = false;
            FieldMeta fm = meta.fieldByName(entry.getKey());
            sql.append(dialect.quote(fm.columnName())).append(" = ?");
            params.add(convertValue(entry.getValue()));
        }
    }

    private static Object convertValue(Object value) {
        if (value == null) return null;
        if (value instanceof Enum<?> e) return e.name();
        return value;
    }
}
