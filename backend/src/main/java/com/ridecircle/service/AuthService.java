package com.ridecircle.service;

import com.ridecircle.dao.UserDao;
import com.ridecircle.model.RideFinder;
import com.ridecircle.model.RideHost;
import com.ridecircle.model.User;
import com.ridecircle.model.enums.Role;
import com.ridecircle.util.AppException;
import com.ridecircle.util.PasswordUtil;

public class AuthService {

    private final UserDao userDao;

    public AuthService(UserDao userDao) {
        this.userDao = userDao;
    }

    public User login(String email, String password) {
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            throw new AppException("Email and password are required");
        }
        User user = userDao.findByEmail(email.trim().toLowerCase())
                .orElseThrow(() -> new AppException("Invalid email or password"));
        if (!PasswordUtil.verify(password, user.getPasswordHash())) {
            throw new AppException("Invalid email or password");
        }
        return user;
    }

    public User register(String name, String studentId, String email, String password, Role role) {
        if (name == null || name.isBlank()) throw new AppException("Name is required");
        if (studentId == null || studentId.isBlank()) throw new AppException("Student ID is required");
        if (email == null || email.isBlank() || !email.contains("@")) throw new AppException("Valid email is required");
        if (password == null || password.length() < 4) throw new AppException("Password must be at least 4 characters");
        if (role == null) throw new AppException("Role is required");

        String cleanEmail = email.trim().toLowerCase();
        String cleanSid = studentId.trim();
        if (userDao.existsByEmail(cleanEmail)) {
            throw new AppException("Email already registered");
        }
        if (userDao.existsByStudentId(cleanSid)) {
            throw new AppException("Student ID already registered");
        }

        User user = (role == Role.HOST) ? new RideHost() : new RideFinder();
        user.setName(name.trim());
        user.setStudentId(cleanSid);
        user.setEmail(cleanEmail);
        user.setPasswordHash(PasswordUtil.hash(password));
        user.setRole(role);
        return userDao.insert(user);
    }
}
