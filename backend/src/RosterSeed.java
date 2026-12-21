package backend;

import static backend.Database.*;

/** Explicit synthetic seed utility for approved demo students. */
public final class RosterSeed {
	public static void main(String[] args) {
		for (int i = 1; i <= 8; i++) {
			String id = "RC-DEMO-%02d".formatted(i), email = "student%d@example.test".formatted(i);
			int n = i;
			transaction(c -> {
				update(c, "INSERT INTO student_roster(student_id,email,full_name,activation_hash,activated_at) VALUES(?,?,?,'DEMO',UTC_TIMESTAMP())",
						id, email, "Demo Student " + n);
				return null;
			});
			System.out.println(id + " | " + email);
		}
	}
}
