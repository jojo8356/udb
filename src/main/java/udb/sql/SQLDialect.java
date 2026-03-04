package udb.sql;

import java.time.LocalDate;
import java.time.LocalDateTime;

public interface SQLDialect {

    String quote(String identifier);

    String autoIncrementDef();

    String limitOffsetClause(Integer limit, Integer offset);

    String currentTimestampFunc();

    String typeFor(Class<?> javaType, boolean text, int lengthMax);

    String booleanLiteral(boolean value);

    String upsertPrefix();

    default String onConflictUpdate(String uniqueColumn) {
        return "ON CONFLICT(" + quote(uniqueColumn) + ") DO UPDATE SET";
    }

    static SQLDialect fromUrl(String url) {
        if (url.startsWith("jdbc:sqlite:") || url.startsWith("sqlite:")) {
            return new SQLiteDialect();
        }
        if (url.startsWith("jdbc:postgresql:") || url.startsWith("postgresql:")) {
            return new PostgreSQLDialect();
        }
        if (url.startsWith("jdbc:mysql:") || url.startsWith("mysql:")) {
            return new MySQLDialect();
        }
        if (url.startsWith("jdbc:mariadb:") || url.startsWith("mariadb:")) {
            return new MariaDBDialect();
        }
        throw new IllegalArgumentException("Unknown database dialect for URL: " + url);
    }
}
