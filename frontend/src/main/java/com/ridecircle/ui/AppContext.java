package com.ridecircle.ui;

import com.ridecircle.dao.AreaDao;
import com.ridecircle.dao.BookingDao;
import com.ridecircle.dao.RatingDao;
import com.ridecircle.dao.RideDao;
import com.ridecircle.dao.UserDao;
import com.ridecircle.dao.jdbc.JdbcAreaDao;
import com.ridecircle.dao.jdbc.JdbcBookingDao;
import com.ridecircle.dao.jdbc.JdbcRatingDao;
import com.ridecircle.dao.jdbc.JdbcRideDao;
import com.ridecircle.dao.jdbc.JdbcUserDao;
import com.ridecircle.db.DatabaseManager;
import com.ridecircle.model.User;
import com.ridecircle.service.AuthService;
import com.ridecircle.service.BookingService;
import com.ridecircle.service.RatingService;
import com.ridecircle.service.RideService;

/**
 * Dependency container and session state for the desktop UI.
 */
public class AppContext {

    public final DatabaseManager db;
    public final AreaDao areaDao;
    public final UserDao userDao;
    public final RideDao rideDao;
    public final BookingDao bookingDao;
    public final RatingDao ratingDao;

    public final AuthService authService;
    public final RideService rideService;
    public final BookingService bookingService;
    public final RatingService ratingService;

    private User currentUser;

    public AppContext(DatabaseManager db) {
        this.db = db;
        this.areaDao = new JdbcAreaDao(db);
        this.userDao = new JdbcUserDao(db);
        this.rideDao = new JdbcRideDao(db);
        this.bookingDao = new JdbcBookingDao(db);
        this.ratingDao = new JdbcRatingDao(db);

        this.authService = new AuthService(userDao);
        this.rideService = new RideService(db, rideDao, areaDao, bookingDao);
        this.bookingService = new BookingService(db, bookingDao, rideDao);
        this.ratingService = new RatingService(ratingDao, rideDao);
    }

    public User getCurrentUser() {
        return currentUser;
    }

    public void setCurrentUser(User currentUser) {
        this.currentUser = currentUser;
    }
}
