package edu.ridecircle.service;

import edu.ridecircle.dao.Database;
import static edu.ridecircle.dao.Database.*;

/** Explicit synthetic seed utility. Codes are printed once; they are never stored in plaintext. */
public final class RosterSeed {
	public static void main(String[] args) {
		for (int i = 1; i <= 8; i++) {
			String id = "RC-DEMO-%02d".formatted(i), email = "student%d@example.test".formatted(i),
					code = "ACT-%04d-ride".formatted(i);
			int n = i;
			transaction(c -> {
				update(c, "INSERT INTO student_roster(student_id,email,full_name,activation_hash) VALUES(?,?,?,?)",
						id, email, "Demo Student " + n, Passwords.hash(code));
				return null;
			});
			System.out.println(id + " | " + email + " | " + code);
		}
	}
}
