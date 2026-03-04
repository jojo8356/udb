package udb.sql;

import java.time.LocalDate;
import java.time.LocalDateTime;

public final class SQLiteDialect implements SQLDialect {

    @Override
    public String quote(String identifier) {
        return "\"" + identifier + "\"";
    }

    @Override
    public String autoIncrementDef() {
        return "INTEGER PRIMARY KEY AUTOINCREMENT";
    }

    @Override
    public String limitOffsetClause(Integer limit, Integer offset) {
        StringBuilder sb = new StringBuilder();
        if (limit != null) {
            sb.append(" LIMIT ").append(limit);
        }
        if (offset != null) {
            if (limit == null) sb.append(" LIMIT -1");
            sb.append(" OFFSET ").append(offset);
        }
        return sb.toString();
    }

    @Override
    public String currentTimestampFunc() {
        return "CURRENT_TIMESTAMP";
    }

    @Override
    public String typeFor(Class<?> javaType, boolean text, int lengthMax) {
        if (javaType == int.class || javaType == Integer.class
                || javaType == long.class || javaType == Long.class
                || javaType == short.class || javaType == Short.class
                || javaType == boolean.class || javaType == Boolean.class) {
            return "INTEGER";
        }
        if (javaType == float.class || javaType == Float.class
                || javaType == double.class || javaType == Double.class) {
            return "REAL";
        }
        if (javaType == String.class || javaType == LocalDateTime.class || javaType == LocalDate.class) {
            return "TEXT";
        }
        if (javaType == byte[].class) {
            return "BLOB";
        }
        if (javaType.isEnum()) {
            return "TEXT";
        }
        return "TEXT";
    }

    @Override
    public String booleanLiteral(boolean value) {
        return value ? "1" : "0";
    }

    @Override
    public String upsertPrefix() {
        return "INSERT OR REPLACE INTO";
    }

    @Override
    public String onConflictUpdate(String uniqueColumn) {
        return "ON CONFLICT(\"" + uniqueColumn + "\") DO UPDATE SET";
    }
}
