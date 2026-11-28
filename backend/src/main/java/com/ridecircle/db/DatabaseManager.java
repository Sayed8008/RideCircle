package com.ridecircle.db;

import com.ridecircle.util.AppException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;
import java.util.stream.Collectors;

/**
 * Pure JDBC connection provider, transaction coordinator, and schema initializer.
 */
public class DatabaseManager {

    private final String url;
    private final String username;
    private final String password;
    private final ThreadLocal<Connection> txConnection = new ThreadLocal<>();

    public DatabaseManager(String url, String username, String password) {
        this.url = url;
        this.username = username;
        this.password = password;
    }

    public static DatabaseManager fromProperties() {
        Properties props = new Properties();
        try (InputStream in = DatabaseManager.class.getClassLoader().getResourceAsStream("db.properties")) {
            if (in == null) {
                throw new AppException("Missing db.properties on classpath");
            }
            props.load(in);
            return new DatabaseManager(
                    props.getProperty("db.url"),
                    props.getProperty("db.username"),
                    props.getProperty("db.password")
            );
        } catch (IOException e) {
            throw new AppException("Failed to load db.properties", e);
        }
    }

    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, username, password);
    }

    public void testConnection() {
        try (Connection conn = getConnection(); Statement st = conn.createStatement()) {
            st.execute("SELECT 1");
        } catch (SQLException e) {
            throw new AppException("Cannot connect to MySQL: " + e.getMessage(), e);
        }
    }

    public void initializeSchemaAndSeed() {
        runSqlScript("schema.sql");
        runSqlScript("data.sql");
    }

    public <T> T withConnection(SqlFunction<Connection, T> work) {
        Connection existing = txConnection.get();
        if (existing != null) {
            try {
                return work.apply(existing);
            } catch (RuntimeException ex) {
                throw ex;
            } catch (Exception ex) {
                throw new AppException("Database query failed", ex);
            }
        }
        try (Connection conn = getConnection()) {
            return work.apply(conn);
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new AppException("Database query failed", ex);
        }
    }

    public <T> T inTransaction(SqlFunction<Connection, T> work) {
        if (txConnection.get() != null) {
            try {
                return work.apply(txConnection.get());
            } catch (RuntimeException ex) {
                throw ex;
            } catch (Exception ex) {
                throw new AppException("Database transaction failed", ex);
            }
        }
        try (Connection conn = getConnection()) {
            boolean originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            txConnection.set(conn);
            try {
                T result = work.apply(conn);
                conn.commit();
                return result;
            } catch (RuntimeException ex) {
                rollbackQuietly(conn);
                throw ex;
            } catch (Exception ex) {
                rollbackQuietly(conn);
                throw new AppException("Database transaction failed", ex);
            } finally {
                txConnection.remove();
                try {
                    conn.setAutoCommit(originalAutoCommit);
                } catch (SQLException ignored) {
                }
            }
        } catch (SQLException e) {
            throw new AppException("Database connection failed", e);
        }
    }

    private void rollbackQuietly(Connection conn) {
        try {
            conn.rollback();
        } catch (SQLException ignored) {
        }
    }

    private void runSqlScript(String resourceName) {
        String sql = readResource(resourceName);
        String[] statements = sql.split(";\\s*\\R");
        try (Connection conn = getConnection(); Statement st = conn.createStatement()) {
            for (String raw : statements) {
                String cleaned = stripComments(raw).trim();
                if (!cleaned.isEmpty()) {
                    st.execute(cleaned);
                }
            }
        } catch (SQLException e) {
            throw new AppException("Failed executing " + resourceName + ": " + e.getMessage(), e);
        }
    }

    private String stripComments(String sql) {
        StringBuilder sb = new StringBuilder();
        for (String line : sql.split("\\R")) {
            String trimmed = line.trim();
            if (!trimmed.startsWith("--") && !trimmed.isEmpty()) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }

    private String readResource(String name) {
        try (InputStream in = DatabaseManager.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new AppException("Missing SQL resource: " + name);
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                return reader.lines().collect(Collectors.joining("\n"));
            }
        } catch (IOException e) {
            throw new AppException("Failed reading SQL resource: " + name, e);
        }
    }

    @FunctionalInterface
    public interface SqlFunction<A, R> {
        R apply(A a) throws Exception;
    }
}
