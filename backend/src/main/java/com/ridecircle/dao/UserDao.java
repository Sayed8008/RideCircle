package com.ridecircle.dao;

import com.ridecircle.model.User;
import com.ridecircle.model.enums.Role;

import java.util.Optional;

public interface UserDao {

    User insert(User user);

    Optional<User> findById(Long userId);

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByStudentId(String studentId);

    Optional<User> findByEmailAndRole(String email, Role role);
}
