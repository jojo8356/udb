package udb.migration;

import udb.migration.SchemaChange.*;
import udb.schema.FieldMeta;
import udb.schema.ModelMeta;
import udb.sql.SQLDialect;

import java.sql.*;
import java.util.*;

public final class DiffEngine {

    private DiffEngine() {}

    public static List<SchemaChange> diff(List<ModelMeta> models, Connection conn, SQLDialect dialect) {
        List<SchemaChange> changes = new ArrayList<>();
        Set<String> existingTables = getExistingTables(conn);

        Set<String> expectedTables = new HashSet<>();
        for (ModelMeta meta : models) {
            expectedTables.add(meta.tableName());
        }

        // Tables to create or alter
        for (ModelMeta meta : models) {
            String tableName = meta.tableName();
            if (!existingTables.contains(tableName)) {
                changes.add(createTableChange(meta, dialect));
            } else {
                changes.addAll(diffTable(meta, conn, dialect));
            }
        }

        // Tables to drop (exist in DB but not in schema)
        for (String table : existingTables) {
            if (!expectedTables.contains(table) && !table.startsWith("_udb_") && !table.startsWith("sqlite_")) {
                changes.add(new DropTable(table));
            }
        }

        return changes;
    }

    private static CreateTable createTableChange(ModelMeta meta, SQLDialect dialect) {
        List<ColumnDef> columns = new ArrayList<>();
        for (FieldMeta f : meta.fields()) {
            columns.add(fieldToColumnDef(f, dialect));
        }
        // FK columns from relations
        Set<String> existingCols = new HashSet<>();
        for (FieldMeta f : meta.fields()) existingCols.add(f.columnName());

        for (var rel : meta.relations()) {
            if (rel.fkColumn() != null && !existingCols.contains(rel.fkColumn())) {
                columns.add(new ColumnDef(rel.fkColumn(),
                        dialect.typeFor(int.class, false, 255),
                        false, false, false, false, null));
            }
        }
        return new CreateTable(meta.tableName(), columns);
    }

    private static List<SchemaChange> diffTable(ModelMeta meta, Connection conn, SQLDialect dialect) {
        List<SchemaChange> changes = new ArrayList<>();
        Map<String, DbColumn> dbColumns = getTableColumns(conn, meta.tableName());

        Set<String> expectedColumns = new HashSet<>();

        for (FieldMeta f : meta.fields()) {
            expectedColumns.add(f.columnName());
            DbColumn dbCol = dbColumns.get(f.columnName());

            if (dbCol == null) {
                // Column doesn't exist in DB — add it
                changes.add(new AddColumn(meta.tableName(), fieldToColumnDef(f, dialect)));
            }
            // Note: SQLite doesn't support ALTER COLUMN, so we skip type changes for now
        }

        // FK columns from relations
        for (var rel : meta.relations()) {
            if (rel.fkColumn() != null && !expectedColumns.contains(rel.fkColumn())) {
                expectedColumns.add(rel.fkColumn());
                if (!dbColumns.containsKey(rel.fkColumn())) {
                    changes.add(new AddColumn(meta.tableName(),
                            new ColumnDef(rel.fkColumn(),
                                    dialect.typeFor(int.class, false, 255),
                                    false, false, false, false, null)));
                }
            }
        }

        // Columns in DB but not in schema — drop
        for (String colName : dbColumns.keySet()) {
            if (!expectedColumns.contains(colName)) {
                changes.add(new DropColumn(meta.tableName(), colName));
            }
        }

        return changes;
    }

    private static ColumnDef fieldToColumnDef(FieldMeta f, SQLDialect dialect) {
        String sqlType;
        if (f.isId() && f.isAutoIncrement()) {
            sqlType = dialect.autoIncrementDef();
        } else {
            sqlType = dialect.typeFor(f.javaType(), f.isText(), f.lengthMax());
        }
        return new ColumnDef(f.columnName(), sqlType, f.isNullable(),
                f.isId(), f.isAutoIncrement(), f.isUnique(), f.defaultValue());
    }

    private static Set<String> getExistingTables(Connection conn) {
        Set<String> tables = new HashSet<>();
        try {
            DatabaseMetaData md = conn.getMetaData();
            ResultSet rs = md.getTables(null, null, "%", new String[]{"TABLE"});
            while (rs.next()) {
                tables.add(rs.getString("TABLE_NAME"));
            }
            rs.close();
        } catch (SQLException e) {
            throw new udb.exception.UDBException("Failed to list tables", e);
        }
        return tables;
    }

    private static Map<String, DbColumn> getTableColumns(Connection conn, String tableName) {
        Map<String, DbColumn> columns = new LinkedHashMap<>();
        try {
            DatabaseMetaData md = conn.getMetaData();
            ResultSet rs = md.getColumns(null, null, tableName, "%");
            while (rs.next()) {
                String name = rs.getString("COLUMN_NAME");
                String type = rs.getString("TYPE_NAME");
                boolean nullable = rs.getInt("NULLABLE") == DatabaseMetaData.columnNullable;
                String defaultVal = rs.getString("COLUMN_DEF");
                columns.put(name, new DbColumn(name, type, nullable, defaultVal));
            }
            rs.close();
        } catch (SQLException e) {
            throw new udb.exception.UDBException("Failed to read table columns: " + tableName, e);
        }
        return columns;
    }

    private record DbColumn(String name, String type, boolean nullable, String defaultValue) {}
}
