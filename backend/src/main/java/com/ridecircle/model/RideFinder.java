package com.ridecircle.model;

import com.ridecircle.model.enums.Role;

public class RideFinder extends User {

    public RideFinder() {
        setRole(Role.FINDER);
    }

    public RideFinder(String name, String studentId, String email, String passwordHash) {
        super(name, studentId, email, passwordHash, Role.FINDER);
    }
}
