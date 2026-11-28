package com.ridecircle.dao;

import com.ridecircle.model.BookingRequest;
import com.ridecircle.model.enums.BookingStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface BookingDao {

    BookingRequest insert(BookingRequest request);

    Optional<BookingRequest> findById(Long requestId);

    List<BookingRequest> findByRide(Long rideId, BookingStatus status);

    List<BookingRequest> findByRideAll(Long rideId);

    List<BookingRequest> findByFinder(Long finderId);

    List<BookingRequest> findAcceptedByRide(Long rideId);

    int updateStatus(Long requestId, BookingStatus from, BookingStatus to);

    int rejectPendingByRide(Long rideId);

    int expireOverdueRequests(LocalDateTime now);

    boolean hasPendingBooking(Long rideId, Long finderId);
}
