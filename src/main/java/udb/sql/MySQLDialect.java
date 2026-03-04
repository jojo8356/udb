package udb.sql;

import java.time.LocalDate;
import java.time.LocalDateTime;

public class MySQLDialect implements SQLDialect {

    @Override
    public String quote(String identifier) {
        return "`" + identifier + "`";
    }

    @Override
    public String autoIncrementDef() {
        return "INT AUTO_INCREMENT PRIMARY KEY";
    }

    @Override
    public String limitOffsetClause(Integer limit, Integer offset) {
        StringBuilder sb = new StringBuilder();
        if (limit != null) sb.append(" LIMIT ").append(limit);
        if (offset != null) sb.append(" OFFSET ").append(offset);
        return sb.toString();
    }

    @Override
    public String currentTimestampFunc() {
        return "NOW()";
    }

    @Override
    public String typeFor(Class<?> javaType, boolean text, int lengthMax) {
        if (javaType == int.class || javaType == Integer.class) return "INT";
        if (javaType == long.class || javaType == Long.class) return "BIGINT";
        if (javaType == short.class || javaType == Short.class) return "SMALLINT";
        if (javaType == float.class || javaType == Float.class) return "FLOAT";
        if (javaType == double.class || javaType == Double.class) return "DOUBLE";
        if (javaType == boolean.class || javaType == Boolean.class) return "TINYINT(1)";
        if (javaType == String.class) return text ? "TEXT" : "VARCHAR(" + lengthMax + ")";
        if (javaType == LocalDateTime.class) return "DATETIME";
        if (javaType == LocalDate.class) return "DATE";
        if (javaType == byte[].class) return "BLOB";
        if (javaType.isEnum()) return "VARCHAR(50)";
        return "TEXT";
    }

    @Override
    public String booleanLiteral(boolean value) {
        return value ? "1" : "0";
    }

    @Override
    public String upsertPrefix() {
        return "INSERT INTO";
    }

    @Override
    public String onConflictUpdate(String uniqueColumn) {
        return "ON DUPLICATE KEY UPDATE";
    }
}
