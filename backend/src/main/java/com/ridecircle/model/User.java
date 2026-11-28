package com.ridecircle.model;

import com.ridecircle.model.enums.Role;

public abstract class User {

    private Long userId;
    private String name;
    private String studentId;
    private String email;
    private String passwordHash;
    private Role role;

    protected User() {
    }

    protected User(String name, String studentId, String email, String passwordHash, Role role) {
        this.name = name;
        this.studentId = studentId;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getStudentId() {
        return studentId;
    }

    public void setStudentId(String studentId) {
        this.studentId = studentId;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public boolean isHost() {
        return role == Role.HOST;
    }

    public boolean isFinder() {
        return role == Role.FINDER;
    }
}
