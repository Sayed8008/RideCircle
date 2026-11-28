package com.ridecircle.service;

import com.ridecircle.dao.AreaDao;
import com.ridecircle.dao.BookingDao;
import com.ridecircle.dao.RideDao;
import com.ridecircle.db.DatabaseManager;
import com.ridecircle.model.Area;
import com.ridecircle.model.BookingRequest;
import com.ridecircle.model.Ride;
import com.ridecircle.model.enums.BookingStatus;
import com.ridecircle.model.enums.RideStatus;
import com.ridecircle.model.enums.VehicleType;
import com.ridecircle.util.AppException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RideAndBookingServiceTest {

    @Test
    void publishRideRejectsDurationOver60MinutesAndSameAreas() {
        InMemoryRideDao rideDao = new InMemoryRideDao();
        InMemoryBookingDao bookingDao = new InMemoryBookingDao();
        RideService rideService = new RideService(noopDb(), rideDao, areaDao(), bookingDao);

        assertThrows(AppException.class, () ->
                rideService.publishRide(1L, 1, 1, VehicleType.CNG, 30, 2, BigDecimal.valueOf(80)));
        assertThrows(AppException.class, () ->
                rideService.publishRide(1L, 1, 2, VehicleType.CNG, 61, 2, BigDecimal.valueOf(80)));

        Ride created = rideService.publishRide(1L, 1, 2, VehicleType.RICKSHAW, 20, 1, BigDecimal.valueOf(50));
        assertNotNull(created.getRideId());
        assertEquals(VehicleType.RICKSHAW, created.getVehicleType());
        assertEquals(RideStatus.AVAILABLE, created.getStatus());
        assertTrue(created.getExpiresAt().isAfter(LocalDateTime.now().plusMinutes(18)));
    }

    @Test
    void bookingAcceptMarksFullAndCancelRestoresSeats() {
        InMemoryRideDao rideDao = new InMemoryRideDao();
        InMemoryBookingDao bookingDao = new InMemoryBookingDao();
        RideService rideService = new RideService(noopDb(), rideDao, areaDao(), bookingDao);
        BookingService bookingService = new BookingService(noopDb(), bookingDao, rideDao);

        Ride ride = rideService.publishRide(10L, 1, 2, VehicleType.SEDAN, 30, 2, BigDecimal.valueOf(150));

        BookingRequest req = bookingService.requestSeats(ride.getRideId(), 20L, 2);
        assertEquals(BookingStatus.PENDING, req.getStatus());
        assertEquals(2, rideDao.findById(ride.getRideId()).orElseThrow().getAvailableSeats());

        // Duplicate pending request blocked
        assertThrows(AppException.class, () -> bookingService.requestSeats(ride.getRideId(), 20L, 1));

        bookingService.acceptRequest(req.getRequestId(), 10L);
        Ride afterAccept = rideDao.findById(ride.getRideId()).orElseThrow();
        assertEquals(0, afterAccept.getAvailableSeats());
        assertEquals(RideStatus.FULL, afterAccept.getStatus());

        bookingService.cancelBooking(req.getRequestId(), 20L);
        Ride afterCancel = rideDao.findById(ride.getRideId()).orElseThrow();
        assertEquals(2, afterCancel.getAvailableSeats());
        assertEquals(RideStatus.AVAILABLE, afterCancel.getStatus());
    }

    private static DatabaseManager noopDb() {
        return new DatabaseManager("jdbc:mysql://localhost/unused", "u", "p") {
            @Override
            public <T> T inTransaction(SqlFunction<Connection, T> work) {
                try {
                    return work.apply(null);
                } catch (RuntimeException e) {
                    throw e;
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
        };
    }

    private static AreaDao areaDao() {
        return new AreaDao() {
            @Override public List<Area> findAll() { return List.of(new Area(1, "Ashulia"), new Area(2, "Farmgate")); }
            @Override public Optional<Area> findById(Integer id) { return Optional.empty(); }
            @Override public Optional<Area> findByName(String n) { return Optional.empty(); }
        };
    }

    private static class InMemoryRideDao implements RideDao {
        private final Map<Long, Ride> rides = new HashMap<>();
        private final AtomicLong seq = new AtomicLong(1);

        @Override public Ride insert(Ride r) { r.setRideId(seq.getAndIncrement()); rides.put(r.getRideId(), r); return r; }
        @Override public Optional<Ride> findById(Long id) { return Optional.ofNullable(rides.get(id)); }
        @Override public List<Ride> findByHost(Long h) { return List.of(); }
        @Override public List<Ride> findHistoryByHost(Long h) { return List.of(); }
        @Override public List<Ride> search(Integer a, LocalDateTime n) { return List.copyOf(rides.values()); }
        @Override public List<Ride> findByHostAndStatus(Long h, RideStatus s) { return List.of(); }
        @Override public int deductSeats(Long id, int s) {
            Ride r = rides.get(id);
            if (r == null || r.getAvailableSeats() < s) return 0;
            r.setAvailableSeats(r.getAvailableSeats() - s);
            return 1;
        }
        @Override public int restoreSeats(Long id, int s) {
            Ride r = rides.get(id);
            if (r == null) return 0;
            r.setAvailableSeats(Math.min(r.getTotalSeats(), r.getAvailableSeats() + s));
            return 1;
        }
        @Override public int updateStatus(Long id, RideStatus f, RideStatus t) { return 1; }
        @Override public int markFullIfEmpty(Long id) {
            Ride r = rides.get(id);
            if (r != null && r.getAvailableSeats() == 0) { r.setStatus(RideStatus.FULL); return 1; }
            return 0;
        }
        @Override public int markAvailableIfSeatsLeft(Long id) {
            Ride r = rides.get(id);
            if (r != null && r.getAvailableSeats() > 0 && r.getStatus() == RideStatus.FULL) { r.setStatus(RideStatus.AVAILABLE); return 1; }
            return 0;
        }
        @Override public int completeRide(Long id, Long h) { return 1; }
        @Override public int cancelRide(Long id, Long h) { return 1; }
        @Override public int expireOverdueRides(LocalDateTime now) { return 0; }
    }

    private static class InMemoryBookingDao implements BookingDao {
        private final Map<Long, BookingRequest> bookings = new HashMap<>();
        private final AtomicLong seq = new AtomicLong(1);

        @Override public BookingRequest insert(BookingRequest b) { b.setRequestId(seq.getAndIncrement()); bookings.put(b.getRequestId(), b); return b; }
        @Override public Optional<BookingRequest> findById(Long id) { return Optional.ofNullable(bookings.get(id)); }
        @Override public List<BookingRequest> findByRide(Long r, BookingStatus s) { return List.of(); }
        @Override public List<BookingRequest> findByRideAll(Long r) { return List.of(); }
        @Override public List<BookingRequest> findByFinder(Long f) { return List.of(); }
        @Override public List<BookingRequest> findAcceptedByRide(Long r) { return List.of(); }
        @Override public int updateStatus(Long id, BookingStatus f, BookingStatus t) {
            BookingRequest b = bookings.get(id);
            if (b == null || b.getStatus() != f) return 0;
            b.setStatus(t);
            return 1;
        }
        @Override public int rejectPendingByRide(Long r) { return 0; }
        @Override public int expireOverdueRequests(LocalDateTime now) { return 0; }
        @Override public boolean hasPendingBooking(Long rideId, Long finderId) {
            return bookings.values().stream().anyMatch(b -> b.getRideId().equals(rideId) && b.getFinderId().equals(finderId) && b.getStatus() == BookingStatus.PENDING);
        }
    }
}
