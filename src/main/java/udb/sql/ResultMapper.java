package udb.sql;

import udb.exception.UDBException;
import udb.schema.FieldMeta;
import udb.schema.ModelMeta;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public final class ResultMapper {

    private ResultMapper() {}

    public static <T> List<T> mapAll(ResultSet rs, ModelMeta meta, Class<T> clazz) {
        List<T> results = new ArrayList<>();
        try {
            while (rs.next()) {
                results.add(mapRow(rs, meta, clazz));
            }
        } catch (SQLException e) {
            throw new UDBException("Failed to map results", e);
        }
        return results;
    }

    public static <T> T mapRow(ResultSet rs, ModelMeta meta, Class<T> clazz) {
        try {
            T instance = clazz.getDeclaredConstructor().newInstance();

            for (FieldMeta fm : meta.fields()) {
                Object value = extractValue(rs, fm.columnName(), fm.javaType());
                fm.field().set(instance, value);
            }

            return instance;
        } catch (ReflectiveOperationException e) {
            throw new UDBException("Failed to create instance of " + clazz.getSimpleName()
                    + ". Ensure it has a no-arg constructor.", e);
        } catch (SQLException e) {
            throw new UDBException("Failed to read column value", e);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object extractValue(ResultSet rs, String column, Class<?> type) throws SQLException {
        Object raw = rs.getObject(column);
        if (raw == null || rs.wasNull()) {
            if (type.isPrimitive()) {
                return defaultPrimitive(type);
            }
            return null;
        }

        // int / Integer
        if (type == int.class || type == Integer.class) {
            return rs.getInt(column);
        }
        // long / Long
        if (type == long.class || type == Long.class) {
            return rs.getLong(column);
        }
        // short / Short
        if (type == short.class || type == Short.class) {
            return rs.getShort(column);
        }
        // float / Float
        if (type == float.class || type == Float.class) {
            return rs.getFloat(column);
        }
        // double / Double
        if (type == double.class || type == Double.class) {
            return rs.getDouble(column);
        }
        // boolean / Boolean
        if (type == boolean.class || type == Boolean.class) {
            return rs.getBoolean(column);
        }
        // String
        if (type == String.class) {
            return rs.getString(column);
        }
        // LocalDateTime
        if (type == LocalDateTime.class) {
            String s = rs.getString(column);
            if (s == null) return null;
            return LocalDateTime.parse(s.replace(" ", "T"));
        }
        // LocalDate
        if (type == LocalDate.class) {
            String s = rs.getString(column);
            if (s == null) return null;
            return LocalDate.parse(s);
        }
        // byte[]
        if (type == byte[].class) {
            return rs.getBytes(column);
        }
        // Enum
        if (type.isEnum()) {
            String name = rs.getString(column);
            if (name == null) return null;
            return Enum.valueOf((Class<Enum>) type, name);
        }

        return raw;
    }

    private static Object defaultPrimitive(Class<?> type) {
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == short.class) return (short) 0;
        if (type == float.class) return 0.0f;
        if (type == double.class) return 0.0;
        if (type == boolean.class) return false;
        if (type == byte.class) return (byte) 0;
        if (type == char.class) return '\0';
        return null;
    }
}
