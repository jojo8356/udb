package udb.connection;

import udb.exception.UDBException;
import utools.UStr;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class ConnectionPool implements AutoCloseable {

    private final String url;
    private final String username;
    private final String password;
    private final int maxSize;
    private final BlockingQueue<Connection> available;
    private final AtomicInteger totalCreated = new AtomicInteger(0);
    private volatile boolean closed = false;

    public ConnectionPool(String url, String username, String password, int maxSize) {
        this.url = normalizeUrl(url);
        this.username = username;
        this.password = password;
        // SQLite in-memory requires a single connection (each connection gets its own DB)
        this.maxSize = isInMemorySqlite(this.url) ? 1 : maxSize;
        this.available = new ArrayBlockingQueue<>(this.maxSize);
    }

    private static boolean isInMemorySqlite(String url) {
        return url.contains("sqlite") && (url.contains(":memory:") || url.contains("mode=memory"));
    }

    public Connection acquire() {
        if (closed) throw new UDBException("Connection pool is closed");

        // Try to reuse an existing connection
        Connection conn = available.poll();
        if (conn != null) {
            try {
                if (!conn.isClosed()) return conn;
            } catch (SQLException ignored) {}
            totalCreated.decrementAndGet();
        }

        // Create a new connection if under max
        if (totalCreated.get() < maxSize) {
            return createConnection();
        }

        // Wait for a connection to be released
        try {
            conn = available.poll(30, TimeUnit.SECONDS);
            if (conn == null) {
                throw new UDBException("Timeout waiting for database connection");
            }
            if (conn.isClosed()) {
                totalCreated.decrementAndGet();
                return createConnection();
            }
            return conn;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UDBException("Interrupted while waiting for connection", e);
        } catch (SQLException e) {
            throw new UDBException("Failed to check connection", e);
        }
    }

    public void release(Connection conn) {
        if (conn == null) return;
        if (closed) {
            closeQuietly(conn);
            return;
        }
        try {
            if (!conn.isClosed()) {
                available.offer(conn);
                return;
            }
        } catch (SQLException ignored) {}
        totalCreated.decrementAndGet();
    }

    @Override
    public void close() {
        closed = true;
        Connection conn;
        while ((conn = available.poll()) != null) {
            closeQuietly(conn);
        }
    }

    private Connection createConnection() {
        try {
            Connection conn;
            if (!UStr.isNullOrEmpty(username)) {
                conn = DriverManager.getConnection(url, username, password);
            } else {
                conn = DriverManager.getConnection(url);
            }
            totalCreated.incrementAndGet();
            return conn;
        } catch (SQLException e) {
            throw new UDBException("Connection failed: " + url, e);
        }
    }

    private static void closeQuietly(Connection conn) {
        try {
            conn.close();
        } catch (SQLException ignored) {}
    }

    private static String normalizeUrl(String url) {
        if (url.startsWith("jdbc:")) return url;
        if (url.startsWith("sqlite:")) return "jdbc:" + url;
        if (url.startsWith("postgresql://")) return "jdbc:" + url;
        if (url.startsWith("mysql://")) return "jdbc:" + url;
        if (url.startsWith("mariadb://")) return "jdbc:" + url;
        return url;
    }
}
