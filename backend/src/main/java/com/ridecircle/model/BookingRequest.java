package com.ridecircle.model;

import com.ridecircle.model.enums.BookingStatus;
import com.ridecircle.model.enums.VehicleType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class BookingRequest {

    private Long requestId;
    private Long rideId;
    private Long finderId;
    private String finderName;
    private double finderRating;
    private Integer requestedSeats;
    private BookingStatus status;
    private LocalDateTime expiresAt;
    private LocalDateTime createdAt;
    private String pickupAreaName;
    private String destinationAreaName;
    private VehicleType vehicleType;
    private BigDecimal fare;
    private LocalDateTime rideExpiresAt;

    public BookingRequest() {
    }

    public Long getRequestId() {
        return requestId;
    }

    public void setRequestId(Long requestId) {
        this.requestId = requestId;
    }

    public Long getRideId() {
        return rideId;
    }

    public void setRideId(Long rideId) {
        this.rideId = rideId;
    }

    public Long getFinderId() {
        return finderId;
    }

    public void setFinderId(Long finderId) {
        this.finderId = finderId;
    }

    public String getFinderName() {
        return finderName;
    }

    public void setFinderName(String finderName) {
        this.finderName = finderName;
    }

    public Integer getRequestedSeats() {
        return requestedSeats;
    }

    public void setRequestedSeats(Integer requestedSeats) {
        this.requestedSeats = requestedSeats;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public void setStatus(BookingStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public double getFinderRating() { return finderRating; }
    public void setFinderRating(double finderRating) { this.finderRating = finderRating; }

    public LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(LocalDateTime expiresAt) { this.expiresAt = expiresAt; }

    public String getPickupAreaName() { return pickupAreaName; }
    public void setPickupAreaName(String pickupAreaName) { this.pickupAreaName = pickupAreaName; }

    public String getDestinationAreaName() { return destinationAreaName; }
    public void setDestinationAreaName(String destinationAreaName) { this.destinationAreaName = destinationAreaName; }

    public VehicleType getVehicleType() { return vehicleType; }
    public void setVehicleType(VehicleType vehicleType) { this.vehicleType = vehicleType; }

    public BigDecimal getFare() { return fare; }
    public void setFare(BigDecimal fare) { this.fare = fare; }

    public LocalDateTime getRideExpiresAt() { return rideExpiresAt; }
    public void setRideExpiresAt(LocalDateTime rideExpiresAt) { this.rideExpiresAt = rideExpiresAt; }
}
