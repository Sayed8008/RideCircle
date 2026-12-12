package edu.ridecircle.service;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.SecureRandom;
import java.util.Base64;

public final class Passwords {
	private Passwords() {
	}

	public static String hash(String secret) {
		byte[] salt = new byte[16];
		new SecureRandom().nextBytes(salt);
		return "pbkdf2:210000:" + Base64.getEncoder().encodeToString(salt) + ":"
				+ Base64.getEncoder().encodeToString(derive(secret, salt));
	}

	public static boolean verify(String secret, String encoded) {
		String[] p = encoded.split(":");
		if (p.length != 4 || !p[0].equals("pbkdf2"))
			return false;
		byte[] expected = Base64.getDecoder().decode(p[3]);
		return java.security.MessageDigest.isEqual(expected, derive(secret, Base64.getDecoder().decode(p[2])));
	}

	private static byte[] derive(String secret, byte[] salt) {
		try {
			PBEKeySpec spec = new PBEKeySpec(secret.toCharArray(), salt, 210000, 256);
			try {
				return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
			} finally {
				spec.clearPassword();
			}
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}
}
