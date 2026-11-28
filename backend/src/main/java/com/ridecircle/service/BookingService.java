package com.ridecircle.service;

import com.ridecircle.dao.BookingDao;
import com.ridecircle.dao.RideDao;
import com.ridecircle.db.DatabaseManager;
import com.ridecircle.model.BookingRequest;
import com.ridecircle.model.Ride;
import com.ridecircle.model.enums.BookingStatus;
import com.ridecircle.model.enums.RideStatus;
import com.ridecircle.util.AppException;

import java.time.LocalDateTime;
import java.util.List;

public class BookingService {

    public static final int REQUEST_TTL_SECONDS = 60;

    private final DatabaseManager db;
    private final BookingDao bookingDao;
    private final RideDao rideDao;

    public BookingService(DatabaseManager db, BookingDao bookingDao, RideDao rideDao) {
        this.db = db;
        this.bookingDao = bookingDao;
        this.rideDao = rideDao;
    }

    public BookingRequest requestSeats(Long rideId, Long finderId, int seats) {
        if (seats < 1) {
            throw new AppException("Request at least 1 seat");
        }
        LocalDateTime now = LocalDateTime.now();
        rideDao.expireOverdueRides(now);
        bookingDao.expireOverdueRequests(now);

        Ride ride = rideDao.findById(rideId)
                .orElseThrow(() -> new AppException("Ride not found"));
        if (ride.getHostId().equals(finderId)) {
            throw new AppException("Cannot book your own ride");
        }
        if (!ride.isBookable() || (ride.getExpiresAt() != null && !ride.getExpiresAt().isAfter(now))) {
            throw new AppException("Ride is no longer available");
        }
        if (seats > ride.getAvailableSeats()) {
            throw new AppException("Only " + ride.getAvailableSeats() + " seat(s) left");
        }
        if (bookingDao.hasPendingBooking(rideId, finderId)) {
            throw new AppException("You already have a pending request on this ride");
        }

        BookingRequest req = new BookingRequest();
        req.setRideId(rideId);
        req.setFinderId(finderId);
        req.setRequestedSeats(seats);
        req.setStatus(BookingStatus.PENDING);
        req.setExpiresAt(now.plusSeconds(REQUEST_TTL_SECONDS));
        return bookingDao.insert(req);
    }

    public void acceptRequest(Long requestId, Long hostId) {
        LocalDateTime now = LocalDateTime.now();
        db.inTransaction(conn -> {
            bookingDao.expireOverdueRequests(now);
            BookingRequest req = bookingDao.findById(requestId)
                    .orElseThrow(() -> new AppException("Request not found"));
            if (req.getStatus() != BookingStatus.PENDING) {
                throw new AppException("Request already " + req.getStatus().name().toLowerCase());
            }
            if (req.getExpiresAt() != null && !req.getExpiresAt().isAfter(now)) {
                bookingDao.updateStatus(requestId, BookingStatus.PENDING, BookingStatus.EXPIRED);
                throw new AppException("Request expired after 60s");
            }
            Ride ride = rideDao.findById(req.getRideId())
                    .orElseThrow(() -> new AppException("Ride not found"));
            if (!ride.getHostId().equals(hostId)) {
                throw new AppException("Not authorized");
            }
            int deducted = rideDao.deductSeats(ride.getRideId(), req.getRequestedSeats());
            if (deducted == 0) {
                throw new AppException("Not enough available seats");
            }
            int updated = bookingDao.updateStatus(requestId, BookingStatus.PENDING, BookingStatus.ACCEPTED);
            if (updated == 0) {
                throw new AppException("Request could not be accepted");
            }
            rideDao.markFullIfEmpty(ride.getRideId());
            return null;
        });
    }

    public void rejectRequest(Long requestId, Long hostId) {
        db.inTransaction(conn -> {
            BookingRequest req = bookingDao.findById(requestId)
                    .orElseThrow(() -> new AppException("Request not found"));
            Ride ride = rideDao.findById(req.getRideId())
                    .orElseThrow(() -> new AppException("Ride not found"));
            if (!ride.getHostId().equals(hostId)) {
                throw new AppException("Not authorized");
            }
            int updated = bookingDao.updateStatus(requestId, BookingStatus.PENDING, BookingStatus.REJECTED);
            if (updated == 0) {
                throw new AppException("Request is no longer pending");
            }
            return null;
        });
    }

    public void cancelBooking(Long requestId, Long finderId) {
        db.inTransaction(conn -> {
            BookingRequest req = bookingDao.findById(requestId)
                    .orElseThrow(() -> new AppException("Booking not found"));
            if (!req.getFinderId().equals(finderId)) {
                throw new AppException("Not authorized");
            }
            if (req.getStatus() == BookingStatus.PENDING) {
                bookingDao.updateStatus(requestId, BookingStatus.PENDING, BookingStatus.CANCELLED);
                return null;
            }
            if (req.getStatus() == BookingStatus.ACCEPTED) {
                int updated = bookingDao.updateStatus(requestId, BookingStatus.ACCEPTED, BookingStatus.CANCELLED);
                if (updated == 0) {
                    throw new AppException("Booking already cancelled");
                }
                rideDao.restoreSeats(req.getRideId(), req.getRequestedSeats());
                rideDao.markAvailableIfSeatsLeft(req.getRideId());
                return null;
            }
            throw new AppException("Booking cannot be cancelled");
        });
    }

    public List<BookingRequest> getLiveRequestsForRide(Long rideId) {
        bookingDao.expireOverdueRequests(LocalDateTime.now());
        return bookingDao.findByRideAll(rideId);
    }

    public List<BookingRequest> getLiveFinderBookings(Long finderId) {
        LocalDateTime now = LocalDateTime.now();
        rideDao.expireOverdueRides(now);
        bookingDao.expireOverdueRequests(now);
        return bookingDao.findByFinder(finderId).stream()
                .filter(b -> (b.getStatus() == BookingStatus.PENDING && b.getExpiresAt() != null && b.getExpiresAt().isAfter(now))
                          || (b.getStatus() == BookingStatus.ACCEPTED && b.getRideExpiresAt() != null && b.getRideExpiresAt().isAfter(now)))
                .toList();
    }

    public List<BookingRequest> getFinderHistory(Long finderId) {
        LocalDateTime now = LocalDateTime.now();
        rideDao.expireOverdueRides(now);
        bookingDao.expireOverdueRequests(now);
        return bookingDao.findByFinder(finderId).stream()
                .filter(b -> b.getStatus() == BookingStatus.REJECTED
                          || b.getStatus() == BookingStatus.CANCELLED
                          || b.getStatus() == BookingStatus.EXPIRED
                          || (b.getStatus() == BookingStatus.ACCEPTED && (b.getRideExpiresAt() == null || !b.getRideExpiresAt().isAfter(now))))
                .toList();
    }
}
