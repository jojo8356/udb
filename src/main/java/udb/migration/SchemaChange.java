package udb.migration;

import java.util.List;

public sealed interface SchemaChange {

    record CreateTable(String tableName, List<ColumnDef> columns) implements SchemaChange {}
    record DropTable(String tableName) implements SchemaChange {}
    record AddColumn(String tableName, ColumnDef column) implements SchemaChange {}
    record DropColumn(String tableName, String columnName) implements SchemaChange {}
    record RenameColumn(String tableName, String oldName, String newName) implements SchemaChange {}
    record AlterColumn(String tableName, ColumnDef oldDef, ColumnDef newDef) implements SchemaChange {}
    record AddIndex(String tableName, String indexName, List<String> columns, boolean unique) implements SchemaChange {}
    record DropIndex(String indexName) implements SchemaChange {}

    record ColumnDef(String name, String sqlType, boolean nullable, boolean primaryKey,
                     boolean autoIncrement, boolean unique, String defaultValue) {}
}
