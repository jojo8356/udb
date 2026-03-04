package udb;

import udb.connection.ConnectionPool;
import udb.exception.UDBException;
import udb.migration.Migrator;
import udb.query.ModelAccessor;
import udb.schema.AnnotationScanner;
import udb.schema.ModelMeta;
import udb.sql.SQLDialect;
import udb.sql.ResultMapper;

import java.sql.*;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;

public class UDB implements AutoCloseable {

    private final UDBConfig config;
    private final ConnectionPool pool;
    private final Map<Class<?>, ModelMeta> metaCache = new ConcurrentHashMap<>();

    private UDB(UDBConfig config) {
        this.config = config;
        this.pool = new ConnectionPool(config.url(), config.username(), config.password(), config.poolMax());
    }

    // -- Factory methods --

    public static UDB connect(String url) {
        return new UDB(UDBConfig.of(url));
    }

    public static UDB connect(Consumer<UDBConfig> configurer) {
        UDBConfig config = UDBConfig.create(configurer);
        return new UDB(config);
    }

    public static UDB connect(UDBConfig config) {
        return new UDB(config);
    }

    // -- Model accessor --

    @SuppressWarnings("unchecked")
    public <T> ModelAccessor<T> model(Class<T> modelClass) {
        ModelMeta meta = metaCache.computeIfAbsent(modelClass, AnnotationScanner::scan);
        return new ModelAccessor<>(this, meta, modelClass);
    }

    public ModelMeta metaFor(Class<?> modelClass) {
        return metaCache.computeIfAbsent(modelClass, AnnotationScanner::scan);
    }

    // -- Push (sync schema to DB) --

    public void push(Class<?>... modelClasses) {
        for (Class<?> clazz : modelClasses) {
            model(clazz).createTable();
        }
    }

    /**
     * Smart push: diff schema vs DB and apply only needed changes.
     */
    public List<String> pushDiff(Class<?>... modelClasses) {
        List<ModelMeta> models = new java.util.ArrayList<>();
        for (Class<?> clazz : modelClasses) {
            models.add(metaFor(clazz));
        }
        return migrator().push(models);
    }

    public Migrator migrator() {
        return new Migrator(this::acquireConnection, this::releaseConnection, dialect());
    }

    // -- Raw SQL --

    public <T> List<T> raw(Class<T> resultClass, String sql, Object... params) {
        ModelMeta meta = metaCache.computeIfAbsent(resultClass, AnnotationScanner::scan);
        Connection conn = acquireConnection();
        try {
            PreparedStatement stmt = conn.prepareStatement(sql);
            for (int i = 0; i < params.length; i++) {
                stmt.setObject(i + 1, params[i]);
            }
            if (config.logQueries()) {
                System.out.println("[UDB] " + sql);
            }
            ResultSet rs = stmt.executeQuery();
            List<T> results = ResultMapper.mapAll(rs, meta, resultClass);
            rs.close();
            stmt.close();
            return results;
        } catch (SQLException e) {
            throw new UDBException("Raw query failed: " + sql, e);
        } finally {
            releaseConnection(conn);
        }
    }

    public <T> List<T> raw(Class<T> resultClass, String sql, Map<String, Object> namedParams) {
        // Replace :paramName with ? and collect values in order
        StringBuilder resolvedSql = new StringBuilder();
        List<Object> params = new java.util.ArrayList<>();
        int i = 0;
        while (i < sql.length()) {
            if (sql.charAt(i) == ':' && i + 1 < sql.length() && Character.isLetter(sql.charAt(i + 1))) {
                int start = i + 1;
                int end = start;
                while (end < sql.length() && (Character.isLetterOrDigit(sql.charAt(end)) || sql.charAt(end) == '_')) {
                    end++;
                }
                String paramName = sql.substring(start, end);
                if (!namedParams.containsKey(paramName)) {
                    throw new UDBException("Missing named parameter: " + paramName);
                }
                resolvedSql.append('?');
                params.add(namedParams.get(paramName));
                i = end;
            } else {
                resolvedSql.append(sql.charAt(i));
                i++;
            }
        }

        return raw(resultClass, resolvedSql.toString(), params.toArray());
    }

    @SuppressWarnings("unchecked")
    public <T> T rawScalar(Class<T> type, String sql, Object... params) {
        Connection conn = acquireConnection();
        try {
            PreparedStatement stmt = conn.prepareStatement(sql);
            for (int i = 0; i < params.length; i++) {
                stmt.setObject(i + 1, params[i]);
            }
            if (config.logQueries()) {
                System.out.println("[UDB] " + sql);
            }
            ResultSet rs = stmt.executeQuery();
            T result = null;
            if (rs.next()) {
                result = (T) rs.getObject(1);
            }
            rs.close();
            stmt.close();
            return result;
        } catch (SQLException e) {
            throw new UDBException("Raw scalar query failed: " + sql, e);
        } finally {
            releaseConnection(conn);
        }
    }

    public int rawExec(String sql, Object... params) {
        Connection conn = acquireConnection();
        try {
            PreparedStatement stmt = conn.prepareStatement(sql);
            for (int i = 0; i < params.length; i++) {
                stmt.setObject(i + 1, params[i]);
            }
            if (config.logQueries()) {
                System.out.println("[UDB] " + sql);
            }
            int affected = stmt.executeUpdate();
            stmt.close();
            return affected;
        } catch (SQLException e) {
            throw new UDBException("Raw exec failed: " + sql, e);
        } finally {
            releaseConnection(conn);
        }
    }

    // -- Transactions --

    public void transaction(Consumer<UDB> txFn) {
        Connection conn = acquireConnection();
        try {
            conn.setAutoCommit(false);
            TransactionUDB txDb = new TransactionUDB(config, conn);
            try {
                txFn.accept(txDb);
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new UDBException("Transaction failed", e);
        } finally {
            releaseConnection(conn);
        }
    }

    public <R> R transaction(Function<UDB, R> txFn) {
        Connection conn = acquireConnection();
        try {
            conn.setAutoCommit(false);
            TransactionUDB txDb = new TransactionUDB(config, conn);
            try {
                R result = txFn.apply(txDb);
                conn.commit();
                return result;
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new UDBException("Transaction failed", e);
        } finally {
            releaseConnection(conn);
        }
    }

    // -- Connection management (package-private) --

    public Connection acquireConnection() {
        return pool.acquire();
    }

    public void releaseConnection(Connection conn) {
        pool.release(conn);
    }

    public SQLDialect dialect() {
        return config.dialect();
    }

    public boolean logQueries() {
        return config.logQueries();
    }

    @Override
    public void close() {
        pool.close();
    }

    // -- Transaction UDB (uses a single connection) --

    private static final class TransactionUDB extends UDB {
        private final Connection txConnection;

        TransactionUDB(UDBConfig config, Connection conn) {
            super(config);
            this.txConnection = conn;
        }

        @Override
        public Connection acquireConnection() {
            return txConnection;
        }

        @Override
        public void releaseConnection(Connection conn) {
            // Don't release — we're in a transaction
        }

        @Override
        public void close() {
            // Don't close — the parent manages the connection
        }
    }
}
