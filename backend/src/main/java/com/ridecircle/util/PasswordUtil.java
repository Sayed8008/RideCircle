package com.ridecircle.util;

import org.mindrot.jbcrypt.BCrypt;

/**
 * BCrypt password hashing and verification helper.
 */
public final class PasswordUtil {

    private PasswordUtil() {
    }

    public static String hash(String plainPassword) {
        return BCrypt.hashpw(plainPassword, BCrypt.gensalt(10));
    }

    public static boolean verify(String plainPassword, String hash) {
        if (plainPassword == null || hash == null || hash.isBlank()) {
            return false;
        }
        return BCrypt.checkpw(plainPassword, hash);
    }
}
