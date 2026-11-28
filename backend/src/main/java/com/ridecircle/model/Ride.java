package com.ridecircle.model;

import com.ridecircle.model.enums.RideStatus;
import com.ridecircle.model.enums.VehicleType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class Ride {

    private Long rideId;
    private Long hostId;
    private Integer pickupAreaId;
    private Integer destinationAreaId;
    private String pickupAreaName;
    private String destinationAreaName;
    private String hostName;
    private double hostRating;
    private VehicleType vehicleType = VehicleType.SEDAN;
    private Integer durationMinutes = 30;
    private LocalDateTime rideDatetime;
    private LocalDateTime expiresAt;
    private Integer totalSeats;
    private Integer availableSeats;
    private BigDecimal fare;
    private RideStatus status;
    private LocalDateTime createdAt;

    public Ride() {
    }

    public Long getRideId() {
        return rideId;
    }

    public void setRideId(Long rideId) {
        this.rideId = rideId;
    }

    public Long getHostId() {
        return hostId;
    }

    public void setHostId(Long hostId) {
        this.hostId = hostId;
    }

    public Integer getPickupAreaId() {
        return pickupAreaId;
    }

    public void setPickupAreaId(Integer pickupAreaId) {
        this.pickupAreaId = pickupAreaId;
    }

    public Integer getDestinationAreaId() {
        return destinationAreaId;
    }

    public void setDestinationAreaId(Integer destinationAreaId) {
        this.destinationAreaId = destinationAreaId;
    }

    public String getPickupAreaName() {
        return pickupAreaName;
    }

    public void setPickupAreaName(String pickupAreaName) {
        this.pickupAreaName = pickupAreaName;
    }

    public String getDestinationAreaName() {
        return destinationAreaName;
    }

    public void setDestinationAreaName(String destinationAreaName) {
        this.destinationAreaName = destinationAreaName;
    }

    public String getHostName() {
        return hostName;
    }

    public void setHostName(String hostName) {
        this.hostName = hostName;
    }

    public LocalDateTime getRideDatetime() {
        return rideDatetime;
    }

    public void setRideDatetime(LocalDateTime rideDatetime) {
        this.rideDatetime = rideDatetime;
    }

    public Integer getTotalSeats() {
        return totalSeats;
    }

    public void setTotalSeats(Integer totalSeats) {
        this.totalSeats = totalSeats;
    }

    public Integer getAvailableSeats() {
        return availableSeats;
    }

    public void setAvailableSeats(Integer availableSeats) {
        this.availableSeats = availableSeats;
    }

    public BigDecimal getFare() {
        return fare;
    }

    public void setFare(BigDecimal fare) {
        this.fare = fare;
    }

    public RideStatus getStatus() {
        return status;
    }

    public void setStatus(RideStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public boolean isBookable() {
        return status == RideStatus.AVAILABLE && availableSeats != null && availableSeats > 0;
    }

    public double getHostRating() { return hostRating; }
    public void setHostRating(double hostRating) { this.hostRating = hostRating; }

    public VehicleType getVehicleType() { return vehicleType; }
    public void setVehicleType(VehicleType vehicleType) { this.vehicleType = vehicleType; }

    public Integer getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(Integer durationMinutes) { this.durationMinutes = durationMinutes; }

    public LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(LocalDateTime expiresAt) { this.expiresAt = expiresAt; }
}
