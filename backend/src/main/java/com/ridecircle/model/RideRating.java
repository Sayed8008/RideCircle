package com.ridecircle.model;

import java.time.LocalDateTime;

public class RideRating {

    private Long ratingId;
    private Long rideId;
    private Long raterId;
    private Long rateeId;
    private String raterName;
    private int stars;
    private String tag;
    private LocalDateTime createdAt;

    public Long getRatingId() { return ratingId; }
    public void setRatingId(Long ratingId) { this.ratingId = ratingId; }

    public Long getRideId() { return rideId; }
    public void setRideId(Long rideId) { this.rideId = rideId; }

    public Long getRaterId() { return raterId; }
    public void setRaterId(Long raterId) { this.raterId = raterId; }

    public Long getRateeId() { return rateeId; }
    public void setRateeId(Long rateeId) { this.rateeId = rateeId; }

    public String getRaterName() { return raterName; }
    public void setRaterName(String raterName) { this.raterName = raterName; }

    public int getStars() { return stars; }
    public void setStars(int stars) { this.stars = stars; }

    public String getTag() { return tag; }
    public void setTag(String tag) { this.tag = tag; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
