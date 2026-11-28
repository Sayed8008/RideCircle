package com.ridecircle.service;

import com.ridecircle.dao.AreaDao;
import com.ridecircle.dao.BookingDao;
import com.ridecircle.dao.RideDao;
import com.ridecircle.db.DatabaseManager;
import com.ridecircle.model.Area;
import com.ridecircle.model.Ride;
import com.ridecircle.model.enums.RideStatus;
import com.ridecircle.model.enums.VehicleType;
import com.ridecircle.util.AppException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public class RideService {

    public static final int MAX_DURATION_MINUTES = 60;
    public static final int MIN_DURATION_MINUTES = 5;

    private final DatabaseManager db;
    private final RideDao rideDao;
    private final AreaDao areaDao;
    private final BookingDao bookingDao;

    public RideService(DatabaseManager db, RideDao rideDao, AreaDao areaDao, BookingDao bookingDao) {
        this.db = db;
        this.rideDao = rideDao;
        this.areaDao = areaDao;
        this.bookingDao = bookingDao;
    }

    public List<Area> listAreas() {
        return areaDao.findAll();
    }

    public Ride publishRide(Long hostId, Integer pickupAreaId, Integer destinationAreaId,
                            VehicleType vehicleType, int durationMinutes, int seats, BigDecimal fare) {
        if (pickupAreaId == null || destinationAreaId == null) {
            throw new AppException("Select pickup and destination");
        }
        if (pickupAreaId.equals(destinationAreaId)) {
            throw new AppException("Pickup and destination must differ");
        }
        if (durationMinutes < MIN_DURATION_MINUTES || durationMinutes > MAX_DURATION_MINUTES) {
            throw new AppException("Duration must be between 5 and 60 minutes");
        }
        if (seats < 1 || seats > 12) {
            throw new AppException("Seats must be between 1 and 12");
        }
        if (fare == null || fare.compareTo(BigDecimal.ZERO) < 0) {
            throw new AppException("Fare cannot be negative");
        }

        LocalDateTime now = LocalDateTime.now();
        Ride ride = new Ride();
        ride.setHostId(hostId);
        ride.setPickupAreaId(pickupAreaId);
        ride.setDestinationAreaId(destinationAreaId);
        ride.setVehicleType(vehicleType != null ? vehicleType : VehicleType.SEDAN);
        ride.setDurationMinutes(durationMinutes);
        ride.setRideDatetime(now);
        ride.setExpiresAt(now.plusMinutes(durationMinutes));
        ride.setTotalSeats(seats);
        ride.setAvailableSeats(seats);
        ride.setFare(fare);
        ride.setStatus(RideStatus.AVAILABLE);
        return rideDao.insert(ride);
    }

    public List<Ride> searchLiveRides(Integer areaId, VehicleType vehicleFilter) {
        expireOverdue();
        List<Ride> rides = rideDao.search(areaId, LocalDateTime.now());
        if (vehicleFilter == null) {
            return rides;
        }
        return rides.stream()
                .filter(r -> r.getVehicleType() == vehicleFilter)
                .toList();
    }

    public List<Ride> getLiveHostRides(Long hostId) {
        expireOverdue();
        return rideDao.findByHost(hostId);
    }

    public List<Ride> getHostHistory(Long hostId) {
        expireOverdue();
        return rideDao.findHistoryByHost(hostId);
    }

    public void completeRide(Long rideId, Long hostId) {
        db.inTransaction(conn -> {
            int updated = rideDao.completeRide(rideId, hostId);
            if (updated == 0) {
                throw new AppException("Ride cannot be completed");
            }
            bookingDao.rejectPendingByRide(rideId);
            return null;
        });
    }

    public void revokeRide(Long rideId, Long hostId) {
        db.inTransaction(conn -> {
            int updated = rideDao.cancelRide(rideId, hostId);
            if (updated == 0) {
                throw new AppException("Ride cannot be revoked");
            }
            bookingDao.rejectPendingByRide(rideId);
            return null;
        });
    }

    public void expireOverdue() {
        LocalDateTime now = LocalDateTime.now();
        rideDao.expireOverdueRides(now);
        bookingDao.expireOverdueRequests(now);
    }
}
