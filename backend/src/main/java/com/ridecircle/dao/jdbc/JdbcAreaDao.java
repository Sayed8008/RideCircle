package com.ridecircle.dao.jdbc;

import com.ridecircle.dao.AreaDao;
import com.ridecircle.db.DatabaseManager;
import com.ridecircle.model.Area;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcAreaDao implements AreaDao {

    private final DatabaseManager db;

    public JdbcAreaDao(DatabaseManager db) {
        this.db = db;
    }

    @Override
    public List<Area> findAll() {
        return db.withConnection(conn -> {
            List<Area> list = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement("SELECT area_id, area_name FROM areas ORDER BY area_name");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
            return list;
        });
    }

    @Override
    public Optional<Area> findById(Integer areaId) {
        return db.withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT area_id, area_name FROM areas WHERE area_id = ?")) {
                ps.setInt(1, areaId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public Optional<Area> findByName(String areaName) {
        return db.withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT area_id, area_name FROM areas WHERE area_name = ?")) {
                ps.setString(1, areaName);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.empty();
                }
            }
        });
    }

    private Area map(ResultSet rs) throws SQLException {
        return new Area(rs.getInt("area_id"), rs.getString("area_name"));
    }
}
