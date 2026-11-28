package com.ridecircle.dao;

import com.ridecircle.model.Ride;
import com.ridecircle.model.enums.RideStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface RideDao {

    Ride insert(Ride ride);

    Optional<Ride> findById(Long rideId);

    List<Ride> findByHost(Long hostId);

    List<Ride> search(Integer areaId, LocalDateTime now);

    List<Ride> findByHostAndStatus(Long hostId, RideStatus status);

    int deductSeats(Long rideId, int seats);

    int restoreSeats(Long rideId, int seats);

    int updateStatus(Long rideId, RideStatus from, RideStatus to);

    int markFullIfEmpty(Long rideId);

    int markAvailableIfSeatsLeft(Long rideId);

    int completeRide(Long rideId, Long hostId);

    int cancelRide(Long rideId, Long hostId);

    int expireOverdueRides(LocalDateTime now);

    List<Ride> findHistoryByHost(Long hostId);
}
