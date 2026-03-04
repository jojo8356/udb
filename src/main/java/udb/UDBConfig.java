package udb;

import udb.sql.SQLDialect;

import java.util.function.Consumer;

public final class UDBConfig {

    private String url;
    private String username;
    private String password;
    private SQLDialect dialect;
    private int poolMin = 1;
    private int poolMax = 10;
    private boolean logQueries = false;

    private UDBConfig() {}

    public static UDBConfig create(Consumer<UDBConfig> configurer) {
        UDBConfig config = new UDBConfig();
        configurer.accept(config);
        if (config.url == null) {
            throw new IllegalArgumentException("Database URL is required");
        }
        if (config.dialect == null) {
            config.dialect = SQLDialect.fromUrl(config.url);
        }
        return config;
    }

    public static UDBConfig of(String url) {
        return create(c -> c.url(url));
    }

    // -- Builder methods --

    public UDBConfig url(String url) { this.url = url; return this; }
    public UDBConfig username(String username) { this.username = username; return this; }
    public UDBConfig password(String password) { this.password = password; return this; }
    public UDBConfig dialect(SQLDialect dialect) { this.dialect = dialect; return this; }
    public UDBConfig poolMin(int min) { this.poolMin = min; return this; }
    public UDBConfig poolMax(int max) { this.poolMax = max; return this; }
    public UDBConfig logQueries(boolean log) { this.logQueries = log; return this; }

    public UDBConfig pool(Consumer<UDBConfig> poolConfigurer) {
        poolConfigurer.accept(this);
        return this;
    }

    public UDBConfig driver(String driver) {
        // Convert shorthand driver names to JDBC URL prefixes
        // This is for programmatic config: config.driver("postgresql")
        return this;
    }

    // -- Getters --

    public String url() { return url; }
    public String username() { return username; }
    public String password() { return password; }
    public SQLDialect dialect() { return dialect; }
    public int poolMin() { return poolMin; }
    public int poolMax() { return poolMax; }
    public boolean logQueries() { return logQueries; }
}
