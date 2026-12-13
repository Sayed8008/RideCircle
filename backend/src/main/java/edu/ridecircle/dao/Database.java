package edu.ridecircle.dao;

import java.sql.*;

/** One JDBC connection per operation; credentials come only from the environment. */
public final class Database {
	private Database() {
	}

	public static Connection open() throws SQLException {
		String url = System.getenv().getOrDefault("RIDECIRCLE_DB_URL",
				"jdbc:mysql://localhost:3306/ridecircle_fresh?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true");
		return DriverManager.getConnection(url, System.getenv().getOrDefault("RIDECIRCLE_DB_USER", "ridecircle"),
				System.getenv().getOrDefault("RIDECIRCLE_DB_PASSWORD", ""));
	}

	public interface Work<T> {
		T run(Connection c) throws Exception;
	}

	public static <T> T transaction(Work<T> work) {
		try (Connection c = open()) {
			c.setAutoCommit(false);
			c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
			try {
				T result = work.run(c);
				c.commit();
				return result;
			} catch (Exception e) {
				c.rollback();
				throw e;
			}
		} catch (Exception e) {
			throw e instanceof RuntimeException re ? re
					: new IllegalStateException("Database operation failed", e);
		}
	}

	public static void update(Connection c, String sql, Object... args) throws SQLException {
		try (PreparedStatement p = prepare(c, sql, args)) {
			p.executeUpdate();
		}
	}

	public static PreparedStatement prepare(Connection c, String sql, Object... args) throws SQLException {
		PreparedStatement p = c.prepareStatement(sql);
		for (int i = 0; i < args.length; i++)
			p.setObject(i + 1, args[i]);
		return p;
	}

	public static long insert(Connection c, String sql, Object... args) throws SQLException {
		try (PreparedStatement p = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
			for (int i = 0; i < args.length; i++)
				p.setObject(i + 1, args[i]);
			p.executeUpdate();
			try (ResultSet r = p.getGeneratedKeys()) {
				if (r.next())
					return r.getLong(1);
			}
			throw new SQLException("No generated ID");
		}
	}

	public static void require(boolean ok, String message) {
		if (!ok)
			throw new IllegalArgumentException(message);
	}

	public static void lockUsers(Connection c, long... ids) throws SQLException {
		java.util.Arrays.sort(ids);
		for (long id : ids)
			try (PreparedStatement p = prepare(c, "SELECT id FROM users WHERE id=? FOR UPDATE", id);
					ResultSet r = p.executeQuery()) {
				require(r.next(), "Unknown user: " + id);
			}
	}
}
