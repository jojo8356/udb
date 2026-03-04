package udb.migration;

import udb.migration.SchemaChange.*;
import udb.sql.SQLDialect;
import utools.UConvert;

import java.util.ArrayList;
import java.util.List;

public final class MigrationGenerator {

    private MigrationGenerator() {}

    public static List<String> toSQL(List<SchemaChange> changes, SQLDialect dialect) {
        List<String> statements = new ArrayList<>();
        for (SchemaChange change : changes) {
            statements.addAll(changeToSQL(change, dialect));
        }
        return statements;
    }

    private static List<String> changeToSQL(SchemaChange change, SQLDialect dialect) {
        return switch (change) {
            case CreateTable ct -> List.of(createTableSQL(ct, dialect));
            case DropTable dt -> List.of("DROP TABLE IF EXISTS " + dialect.quote(dt.tableName()));
            case AddColumn ac -> List.of(addColumnSQL(ac, dialect));
            case DropColumn dc -> List.of("ALTER TABLE " + dialect.quote(dc.tableName())
                    + " DROP COLUMN " + dialect.quote(dc.columnName()));
            case RenameColumn rc -> List.of("ALTER TABLE " + dialect.quote(rc.tableName())
                    + " RENAME COLUMN " + dialect.quote(rc.oldName())
                    + " TO " + dialect.quote(rc.newName()));
            case AlterColumn ac -> alterColumnSQL(ac, dialect);
            case AddIndex ai -> List.of(addIndexSQL(ai, dialect));
            case DropIndex di -> List.of("DROP INDEX IF EXISTS " + dialect.quote(di.indexName()));
        };
    }

    private static String createTableSQL(CreateTable ct, SQLDialect dialect) {
        StringBuilder sql = new StringBuilder("CREATE TABLE IF NOT EXISTS ");
        sql.append(dialect.quote(ct.tableName())).append(" (\n");

        List<String> colDefs = new ArrayList<>();
        for (ColumnDef col : ct.columns()) {
            colDefs.add("  " + columnDefSQL(col, dialect));
        }
        sql.append(String.join(",\n", colDefs));
        sql.append("\n)");
        return sql.toString();
    }

    private static String addColumnSQL(AddColumn ac, SQLDialect dialect) {
        return "ALTER TABLE " + dialect.quote(ac.tableName())
                + " ADD COLUMN " + columnDefSQL(ac.column(), dialect);
    }

    private static String columnDefSQL(ColumnDef col, SQLDialect dialect) {
        StringBuilder sb = new StringBuilder();
        sb.append(dialect.quote(col.name())).append(" ");

        if (col.primaryKey() && col.autoIncrement()) {
            sb.append(col.sqlType());
        } else {
            sb.append(col.sqlType());
            if (col.primaryKey()) sb.append(" PRIMARY KEY");
            if (!col.nullable() && !col.primaryKey()) sb.append(" NOT NULL");
            if (col.unique()) sb.append(" UNIQUE");
            if (col.defaultValue() != null) {
                sb.append(" DEFAULT ");
                if ("now".equals(col.defaultValue())) {
                    sb.append(dialect.currentTimestampFunc());
                } else if ("true".equals(col.defaultValue()) || "false".equals(col.defaultValue())) {
                    sb.append(dialect.booleanLiteral(UConvert.toBool(col.defaultValue())));
                } else {
                    sb.append("'").append(col.defaultValue()).append("'");
                }
            }
        }
        return sb.toString();
    }

    private static List<String> alterColumnSQL(AlterColumn ac, SQLDialect dialect) {
        // For PostgreSQL/MySQL — SQLite doesn't support ALTER COLUMN
        String sql = "ALTER TABLE " + dialect.quote(ac.tableName())
                + " ALTER COLUMN " + columnDefSQL(ac.newDef(), dialect);
        return List.of(sql);
    }

    private static String addIndexSQL(AddIndex ai, SQLDialect dialect) {
        StringBuilder sql = new StringBuilder("CREATE ");
        if (ai.unique()) sql.append("UNIQUE ");
        sql.append("INDEX IF NOT EXISTS ").append(dialect.quote(ai.indexName()));
        sql.append(" ON ").append(dialect.quote(ai.tableName())).append(" (");
        for (int i = 0; i < ai.columns().size(); i++) {
            if (i > 0) sql.append(", ");
            sql.append(dialect.quote(ai.columns().get(i)));
        }
        sql.append(")");
        return sql.toString();
    }
}
