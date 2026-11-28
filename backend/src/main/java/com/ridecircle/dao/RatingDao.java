package com.ridecircle.dao;

import com.ridecircle.model.RideRating;

import java.util.List;
import java.util.Map;

public interface RatingDao {

    RideRating insert(RideRating rating);

    double averageForUser(Long userId);

    int countForUser(Long userId);

    Map<Integer, Integer> breakdownForUser(Long userId);

    List<RideRating> findRecentForUser(Long userId, int limit);

    boolean existsByRideAndRater(Long rideId, Long raterId);
}
