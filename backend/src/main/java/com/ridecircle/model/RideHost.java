package com.ridecircle.model;

import com.ridecircle.model.enums.Role;

public class RideHost extends User {

    public RideHost() {
        setRole(Role.HOST);
    }

    public RideHost(String name, String studentId, String email, String passwordHash) {
        super(name, studentId, email, passwordHash, Role.HOST);
    }
}
