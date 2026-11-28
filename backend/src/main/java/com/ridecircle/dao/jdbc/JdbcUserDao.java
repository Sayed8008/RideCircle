package com.ridecircle.dao.jdbc;

import com.ridecircle.dao.UserDao;
import com.ridecircle.db.DatabaseManager;
import com.ridecircle.model.RideFinder;
import com.ridecircle.model.RideHost;
import com.ridecircle.model.User;
import com.ridecircle.model.enums.Role;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;

public class JdbcUserDao implements UserDao {

    private final DatabaseManager db;

    public JdbcUserDao(DatabaseManager db) {
        this.db = db;
    }

    @Override
    public User insert(User user) {
        return db.withConnection(conn -> {
            String sql = "INSERT INTO users (name, student_id, email, password_hash, role) VALUES (?, ?, ?, ?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, user.getName());
                ps.setString(2, user.getStudentId());
                ps.setString(3, user.getEmail());
                ps.setString(4, user.getPasswordHash());
                ps.setString(5, user.getRole().name());
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        user.setUserId(keys.getLong(1));
                    }
                }
            }
            return user;
        });
    }

    @Override
    public Optional<User> findById(Long userId) {
        return findSingle("SELECT user_id, name, student_id, email, password_hash, role FROM users WHERE user_id = ?", ps -> ps.setLong(1, userId));
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return findSingle("SELECT user_id, name, student_id, email, password_hash, role FROM users WHERE email = ?", ps -> ps.setString(1, email));
    }

    @Override
    public Optional<User> findByEmailAndRole(String email, Role role) {
        return findSingle("SELECT user_id, name, student_id, email, password_hash, role FROM users WHERE email = ? AND role = ?", ps -> {
            ps.setString(1, email);
            ps.setString(2, role.name());
        });
    }

    @Override
    public boolean existsByEmail(String email) {
        return exists("SELECT 1 FROM users WHERE email = ?", email);
    }

    @Override
    public boolean existsByStudentId(String studentId) {
        return exists("SELECT 1 FROM users WHERE student_id = ?", studentId);
    }

    private boolean exists(String sql, String value) {
        return db.withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, value);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            }
        });
    }

    private Optional<User> findSingle(String sql, StatementBinder binder) {
        return db.withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                binder.bind(ps);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.empty();
                }
            }
        });
    }

    private User map(ResultSet rs) throws SQLException {
        Role role = Role.valueOf(rs.getString("role"));
        User user = (role == Role.HOST) ? new RideHost() : new RideFinder();
        user.setUserId(rs.getLong("user_id"));
        user.setName(rs.getString("name"));
        user.setStudentId(rs.getString("student_id"));
        user.setEmail(rs.getString("email"));
        user.setPasswordHash(rs.getString("password_hash"));
        user.setRole(role);
        return user;
    }

    @FunctionalInterface
    private interface StatementBinder {
        void bind(PreparedStatement ps) throws SQLException;
    }
}
