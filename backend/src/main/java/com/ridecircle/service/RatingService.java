package com.ridecircle.service;

import com.ridecircle.dao.RatingDao;
import com.ridecircle.dao.RideDao;
import com.ridecircle.model.Ride;
import com.ridecircle.model.RideRating;
import com.ridecircle.util.AppException;

import java.util.List;
import java.util.Map;

public class RatingService {

    private final RatingDao ratingDao;
    private final RideDao rideDao;

    public RatingService(RatingDao ratingDao, RideDao rideDao) {
        this.ratingDao = ratingDao;
        this.rideDao = rideDao;
    }

    public RideRating submitRating(Long rideId, Long raterId, int stars, String tag) {
        if (stars < 1 || stars > 5) {
            throw new AppException("Stars must be 1 to 5");
        }
        if (ratingDao.existsByRideAndRater(rideId, raterId)) {
            throw new AppException("You already rated this ride");
        }
        Ride ride = rideDao.findById(rideId)
                .orElseThrow(() -> new AppException("Ride not found"));
        RideRating rating = new RideRating();
        rating.setRideId(rideId);
        rating.setRaterId(raterId);
        rating.setRateeId(ride.getHostId());
        rating.setStars(stars);
        rating.setTag(tag);
        return ratingDao.insert(rating);
    }

    public double averageForUser(Long userId) {
        return ratingDao.averageForUser(userId);
    }

    public int countForUser(Long userId) {
        return ratingDao.countForUser(userId);
    }

    public Map<Integer, Integer> breakdownForUser(Long userId) {
        return ratingDao.breakdownForUser(userId);
    }

    public List<RideRating> recentForUser(Long userId) {
        return ratingDao.findRecentForUser(userId, 5);
    }

    public boolean hasRated(Long rideId, Long raterId) {
        return ratingDao.existsByRideAndRater(rideId, raterId);
    }
}
