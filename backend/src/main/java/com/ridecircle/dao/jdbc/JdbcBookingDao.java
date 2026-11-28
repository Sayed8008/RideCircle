package com.ridecircle.dao.jdbc;

import com.ridecircle.dao.BookingDao;
import com.ridecircle.db.DatabaseManager;
import com.ridecircle.model.BookingRequest;
import com.ridecircle.model.enums.BookingStatus;
import com.ridecircle.model.enums.VehicleType;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcBookingDao implements BookingDao {

    private static final String BASE_SELECT = """
            SELECT b.request_id, b.ride_id, b.finder_id, b.requested_seats, b.status,
                   b.expires_at, b.created_at,
                   u.name AS finder_name,
                   COALESCE((SELECT AVG(rt.stars) FROM ride_ratings rt WHERE rt.ratee_id = b.finder_id), 5.0) AS finder_rating,
                   pa.area_name AS pickup_name, da.area_name AS dest_name,
                   r.vehicle_type, r.fare, r.expires_at AS ride_expires_at
              FROM booking_requests b
              JOIN users u  ON b.finder_id = u.user_id
              JOIN rides r  ON b.ride_id = r.ride_id
              JOIN areas pa ON r.pickup_area_id = pa.area_id
              JOIN areas da ON r.destination_area_id = da.area_id
            """;

    private final DatabaseManager db;

    public JdbcBookingDao(DatabaseManager db) {
        this.db = db;
    }

    @Override
    public BookingRequest insert(BookingRequest req) {
        return db.withConnection(conn -> {
            String sql = "INSERT INTO booking_requests (ride_id, finder_id, requested_seats, status, expires_at) VALUES (?, ?, ?, ?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, req.getRideId());
                ps.setLong(2, req.getFinderId());
                ps.setInt(3, req.getRequestedSeats());
                ps.setString(4, req.getStatus().name());
                ps.setTimestamp(5, Timestamp.valueOf(req.getExpiresAt()));
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        req.setRequestId(keys.getLong(1));
                    }
                }
            }
            return req;
        });
    }

    @Override
    public Optional<BookingRequest> findById(Long requestId) {
        return db.withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(BASE_SELECT + " WHERE b.request_id = ?")) {
                ps.setLong(1, requestId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public List<BookingRequest> findByRide(Long rideId, BookingStatus status) {
        String sql = BASE_SELECT + " WHERE b.ride_id = ? AND b.status = ? ORDER BY b.created_at DESC";
        return queryList(sql, ps -> {
            ps.setLong(1, rideId);
            ps.setString(2, status.name());
        });
    }

    @Override
    public List<BookingRequest> findByRideAll(Long rideId) {
        String sql = BASE_SELECT + " WHERE b.ride_id = ? AND ((b.status = 'PENDING' AND b.expires_at > NOW()) OR b.status = 'ACCEPTED') ORDER BY b.created_at DESC";
        return queryList(sql, ps -> ps.setLong(1, rideId));
    }

    @Override
    public List<BookingRequest> findByFinder(Long finderId) {
        String sql = BASE_SELECT + " WHERE b.finder_id = ? ORDER BY b.created_at DESC";
        return queryList(sql, ps -> ps.setLong(1, finderId));
    }

    @Override
    public List<BookingRequest> findAcceptedByRide(Long rideId) {
        return findByRide(rideId, BookingStatus.ACCEPTED);
    }

    @Override
    public int updateStatus(Long requestId, BookingStatus from, BookingStatus to) {
        return update("UPDATE booking_requests SET status = ? WHERE request_id = ? AND status = ?", ps -> {
            ps.setString(1, to.name());
            ps.setLong(2, requestId);
            ps.setString(3, from.name());
        });
    }

    @Override
    public int rejectPendingByRide(Long rideId) {
        return update("UPDATE booking_requests SET status = 'REJECTED' WHERE ride_id = ? AND status = 'PENDING'", ps -> ps.setLong(1, rideId));
    }

    @Override
    public int expireOverdueRequests(LocalDateTime now) {
        return update("UPDATE booking_requests SET status = 'EXPIRED' WHERE status = 'PENDING' AND expires_at <= ?",
                ps -> ps.setTimestamp(1, Timestamp.valueOf(now)));
    }

    @Override
    public boolean hasPendingBooking(Long rideId, Long finderId) {
        return db.withConnection(conn -> {
            String sql = "SELECT 1 FROM booking_requests WHERE ride_id = ? AND finder_id = ? AND status = 'PENDING' AND expires_at > NOW()";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setLong(1, rideId);
                ps.setLong(2, finderId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            }
        });
    }

    private List<BookingRequest> queryList(String sql, Binder binder) {
        return db.withConnection(conn -> {
            List<BookingRequest> list = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                binder.bind(ps);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(map(rs));
                    }
                }
            }
            return list;
        });
    }

    private int update(String sql, Binder binder) {
        return db.withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                binder.bind(ps);
                return ps.executeUpdate();
            }
        });
    }

    private BookingRequest map(ResultSet rs) throws SQLException {
        BookingRequest b = new BookingRequest();
        b.setRequestId(rs.getLong("request_id"));
        b.setRideId(rs.getLong("ride_id"));
        b.setFinderId(rs.getLong("finder_id"));
        b.setFinderName(rs.getString("finder_name"));
        b.setFinderRating(rs.getDouble("finder_rating"));
        b.setRequestedSeats(rs.getInt("requested_seats"));
        b.setStatus(BookingStatus.valueOf(rs.getString("status")));
        Timestamp exp = rs.getTimestamp("expires_at");
        if (exp != null) b.setExpiresAt(exp.toLocalDateTime());
        Timestamp cr = rs.getTimestamp("created_at");
        if (cr != null) b.setCreatedAt(cr.toLocalDateTime());
        b.setPickupAreaName(rs.getString("pickup_name"));
        b.setDestinationAreaName(rs.getString("dest_name"));
        b.setVehicleType(VehicleType.valueOf(rs.getString("vehicle_type")));
        b.setFare(rs.getBigDecimal("fare"));
        Timestamp rexp = rs.getTimestamp("ride_expires_at");
        if (rexp != null) b.setRideExpiresAt(rexp.toLocalDateTime());
        return b;
    }

    @FunctionalInterface
    private interface Binder {
        void bind(PreparedStatement ps) throws SQLException;
    }
}
