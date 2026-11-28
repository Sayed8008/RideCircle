package com.ridecircle.dao.jdbc;

import com.ridecircle.dao.RatingDao;
import com.ridecircle.db.DatabaseManager;
import com.ridecircle.model.RideRating;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class JdbcRatingDao implements RatingDao {

    private final DatabaseManager db;

    public JdbcRatingDao(DatabaseManager db) {
        this.db = db;
    }

    @Override
    public RideRating insert(RideRating rating) {
        return db.withConnection(conn -> {
            String sql = "INSERT INTO ride_ratings (ride_id, rater_id, ratee_id, stars, tag) VALUES (?, ?, ?, ?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, rating.getRideId());
                ps.setLong(2, rating.getRaterId());
                ps.setLong(3, rating.getRateeId());
                ps.setInt(4, rating.getStars());
                ps.setString(5, rating.getTag());
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        rating.setRatingId(keys.getLong(1));
                    }
                }
            }
            return rating;
        });
    }

    @Override
    public double averageForUser(Long userId) {
        return db.withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT COALESCE(AVG(stars), 5.0) FROM ride_ratings WHERE ratee_id = ?")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getDouble(1) : 5.0;
                }
            }
        });
    }

    @Override
    public int countForUser(Long userId) {
        return db.withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM ride_ratings WHERE ratee_id = ?")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getInt(1) : 0;
                }
            }
        });
    }

    @Override
    public Map<Integer, Integer> breakdownForUser(Long userId) {
        return db.withConnection(conn -> {
            Map<Integer, Integer> map = new LinkedHashMap<>();
            for (int s = 5; s >= 1; s--) {
                map.put(s, 0);
            }
            try (PreparedStatement ps = conn.prepareStatement("SELECT stars, COUNT(*) AS cnt FROM ride_ratings WHERE ratee_id = ? GROUP BY stars")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        map.put(rs.getInt("stars"), rs.getInt("cnt"));
                    }
                }
            }
            return map;
        });
    }

    @Override
    public List<RideRating> findRecentForUser(Long userId, int limit) {
        return db.withConnection(conn -> {
            String sql = """
                    SELECT rt.rating_id, rt.ride_id, rt.rater_id, rt.ratee_id, rt.stars, rt.tag, rt.created_at,
                           u.name AS rater_name
                      FROM ride_ratings rt
                      JOIN users u ON rt.rater_id = u.user_id
                     WHERE rt.ratee_id = ?
                     ORDER BY rt.created_at DESC
                     LIMIT ?
                    """;
            List<RideRating> list = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setLong(1, userId);
                ps.setInt(2, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        RideRating r = new RideRating();
                        r.setRatingId(rs.getLong("rating_id"));
                        r.setRideId(rs.getLong("ride_id"));
                        r.setRaterId(rs.getLong("rater_id"));
                        r.setRateeId(rs.getLong("ratee_id"));
                        r.setRaterName(rs.getString("rater_name"));
                        r.setStars(rs.getInt("stars"));
                        r.setTag(rs.getString("tag"));
                        Timestamp cr = rs.getTimestamp("created_at");
                        if (cr != null) r.setCreatedAt(cr.toLocalDateTime());
                        list.add(r);
                    }
                }
            }
            return list;
        });
    }

    @Override
    public boolean existsByRideAndRater(Long rideId, Long raterId) {
        return db.withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM ride_ratings WHERE ride_id = ? AND rater_id = ?")) {
                ps.setLong(1, rideId);
                ps.setLong(2, raterId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            }
        });
    }
}
