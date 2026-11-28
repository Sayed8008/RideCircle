package com.ridecircle.dao.jdbc;

import com.ridecircle.dao.RideDao;
import com.ridecircle.db.DatabaseManager;
import com.ridecircle.model.Ride;
import com.ridecircle.model.enums.RideStatus;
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

public class JdbcRideDao implements RideDao {

    private static final String BASE_SELECT = """
            SELECT r.ride_id, r.host_id, r.pickup_area_id, r.destination_area_id,
                   r.vehicle_type, r.duration_minutes, r.ride_datetime, r.expires_at,
                   r.total_seats, r.available_seats, r.fare, r.status, r.created_at,
                   pa.area_name AS pickup_name, da.area_name AS dest_name, u.name AS host_name,
                   COALESCE((SELECT AVG(rt.stars) FROM ride_ratings rt WHERE rt.ratee_id = r.host_id), 5.0) AS host_rating
              FROM rides r
              JOIN areas pa ON r.pickup_area_id = pa.area_id
              JOIN areas da ON r.destination_area_id = da.area_id
              JOIN users u  ON r.host_id = u.user_id
            """;

    private final DatabaseManager db;

    public JdbcRideDao(DatabaseManager db) {
        this.db = db;
    }

    @Override
    public Ride insert(Ride ride) {
        return db.withConnection(conn -> {
            String sql = """
                    INSERT INTO rides (host_id, pickup_area_id, destination_area_id, vehicle_type,
                                       duration_minutes, ride_datetime, expires_at, total_seats,
                                       available_seats, fare, status)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """;
            try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, ride.getHostId());
                ps.setInt(2, ride.getPickupAreaId());
                ps.setInt(3, ride.getDestinationAreaId());
                ps.setString(4, ride.getVehicleType().name());
                ps.setInt(5, ride.getDurationMinutes());
                ps.setTimestamp(6, Timestamp.valueOf(ride.getRideDatetime()));
                ps.setTimestamp(7, Timestamp.valueOf(ride.getExpiresAt()));
                ps.setInt(8, ride.getTotalSeats());
                ps.setInt(9, ride.getAvailableSeats());
                ps.setBigDecimal(10, ride.getFare());
                ps.setString(11, ride.getStatus().name());
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        ride.setRideId(keys.getLong(1));
                    }
                }
            }
            return ride;
        });
    }

    @Override
    public Optional<Ride> findById(Long rideId) {
        return db.withConnection(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(BASE_SELECT + " WHERE r.ride_id = ?")) {
                ps.setLong(1, rideId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public List<Ride> findByHost(Long hostId) {
        String sql = BASE_SELECT + " WHERE r.host_id = ? AND r.status IN ('AVAILABLE', 'FULL') AND r.expires_at > NOW() ORDER BY r.expires_at ASC";
        return queryList(sql, ps -> ps.setLong(1, hostId));
    }

    @Override
    public List<Ride> findHistoryByHost(Long hostId) {
        String sql = BASE_SELECT + " WHERE r.host_id = ? AND r.status IN ('COMPLETED', 'CANCELLED', 'EXPIRED') ORDER BY r.created_at DESC";
        return queryList(sql, ps -> ps.setLong(1, hostId));
    }

    @Override
    public List<Ride> search(Integer areaId, LocalDateTime now) {
        if (areaId == null) {
            String sql = BASE_SELECT + " WHERE r.status = 'AVAILABLE' AND r.available_seats > 0 AND r.expires_at > ? ORDER BY r.expires_at ASC";
            return queryList(sql, ps -> ps.setTimestamp(1, Timestamp.valueOf(now)));
        }
        String sql = BASE_SELECT + """
                 WHERE r.status = 'AVAILABLE' AND r.available_seats > 0 AND r.expires_at > ?
                   AND (r.pickup_area_id = ? OR r.destination_area_id = ?)
                 ORDER BY r.expires_at ASC
                """;
        return queryList(sql, ps -> {
            ps.setTimestamp(1, Timestamp.valueOf(now));
            ps.setInt(2, areaId);
            ps.setInt(3, areaId);
        });
    }

    @Override
    public List<Ride> findByHostAndStatus(Long hostId, RideStatus status) {
        String sql = BASE_SELECT + " WHERE r.host_id = ? AND r.status = ? ORDER BY r.created_at DESC";
        return queryList(sql, ps -> {
            ps.setLong(1, hostId);
            ps.setString(2, status.name());
        });
    }

    @Override
    public int deductSeats(Long rideId, int seats) {
        return update("UPDATE rides SET available_seats = available_seats - ? WHERE ride_id = ? AND available_seats >= ? AND status = 'AVAILABLE'",
                ps -> {
                    ps.setInt(1, seats);
                    ps.setLong(2, rideId);
                    ps.setInt(3, seats);
                });
    }

    @Override
    public int restoreSeats(Long rideId, int seats) {
        return update("UPDATE rides SET available_seats = LEAST(total_seats, available_seats + ?) WHERE ride_id = ?",
                ps -> {
                    ps.setInt(1, seats);
                    ps.setLong(2, rideId);
                });
    }

    @Override
    public int updateStatus(Long rideId, RideStatus from, RideStatus to) {
        return update("UPDATE rides SET status = ? WHERE ride_id = ? AND status = ?",
                ps -> {
                    ps.setString(1, to.name());
                    ps.setLong(2, rideId);
                    ps.setString(3, from.name());
                });
    }

    @Override
    public int markFullIfEmpty(Long rideId) {
        return update("UPDATE rides SET status = 'FULL' WHERE ride_id = ? AND available_seats = 0 AND status = 'AVAILABLE'",
                ps -> ps.setLong(1, rideId));
    }

    @Override
    public int markAvailableIfSeatsLeft(Long rideId) {
        return update("UPDATE rides SET status = 'AVAILABLE' WHERE ride_id = ? AND available_seats > 0 AND status = 'FULL'",
                ps -> ps.setLong(1, rideId));
    }

    @Override
    public int completeRide(Long rideId, Long hostId) {
        return update("UPDATE rides SET status = 'COMPLETED' WHERE ride_id = ? AND host_id = ? AND status IN ('AVAILABLE', 'FULL')",
                ps -> {
                    ps.setLong(1, rideId);
                    ps.setLong(2, hostId);
                });
    }

    @Override
    public int cancelRide(Long rideId, Long hostId) {
        return update("UPDATE rides SET status = 'CANCELLED' WHERE ride_id = ? AND host_id = ? AND status IN ('AVAILABLE', 'FULL')",
                ps -> {
                    ps.setLong(1, rideId);
                    ps.setLong(2, hostId);
                });
    }

    @Override
    public int expireOverdueRides(LocalDateTime now) {
        return update("UPDATE rides SET status = 'EXPIRED' WHERE status IN ('AVAILABLE', 'FULL') AND expires_at <= ?",
                ps -> ps.setTimestamp(1, Timestamp.valueOf(now)));
    }

    private List<Ride> queryList(String sql, Binder binder) {
        return db.withConnection(conn -> {
            List<Ride> list = new ArrayList<>();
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

    private Ride map(ResultSet rs) throws SQLException {
        Ride r = new Ride();
        r.setRideId(rs.getLong("ride_id"));
        r.setHostId(rs.getLong("host_id"));
        r.setPickupAreaId(rs.getInt("pickup_area_id"));
        r.setDestinationAreaId(rs.getInt("destination_area_id"));
        r.setPickupAreaName(rs.getString("pickup_name"));
        r.setDestinationAreaName(rs.getString("dest_name"));
        r.setHostName(rs.getString("host_name"));
        r.setHostRating(rs.getDouble("host_rating"));
        r.setVehicleType(VehicleType.valueOf(rs.getString("vehicle_type")));
        r.setDurationMinutes(rs.getInt("duration_minutes"));
        Timestamp dt = rs.getTimestamp("ride_datetime");
        if (dt != null) r.setRideDatetime(dt.toLocalDateTime());
        Timestamp exp = rs.getTimestamp("expires_at");
        if (exp != null) r.setExpiresAt(exp.toLocalDateTime());
        r.setTotalSeats(rs.getInt("total_seats"));
        r.setAvailableSeats(rs.getInt("available_seats"));
        r.setFare(rs.getBigDecimal("fare"));
        r.setStatus(RideStatus.valueOf(rs.getString("status")));
        Timestamp created = rs.getTimestamp("created_at");
        if (created != null) r.setCreatedAt(created.toLocalDateTime());
        return r;
    }

    @FunctionalInterface
    private interface Binder {
        void bind(PreparedStatement ps) throws SQLException;
    }
}
