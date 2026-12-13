package edu.ridecircle.service;

import edu.ridecircle.dao.Database;
import java.sql.*;
import static edu.ridecircle.dao.Database.*;

public final class AuthService {
	public record User(long id, String studentId, String email, String name, String contact, byte[] photo) {
	}

	public User register(String studentId, String email, String code, String password) {
		return register(studentId, email, code, password, null);
	}

	public static boolean validPhone(String phone) {
		return phone != null && phone.length() <= 60
				&& phone.replace(" ", "").replace("-", "").matches("[+]?[0-9]{7,15}");
	}

	public User register(String studentId, String email, String code, String password, String phone) {
		require(phone == null || validPhone(phone), "Enter a valid phone number");
		require(password != null && password.length() >= 8, "Password must have at least 8 characters");
		return transaction(c -> {
			try (PreparedStatement p = prepare(c,
					"SELECT email,full_name,activation_hash,activated_at FROM student_roster WHERE student_id=? FOR UPDATE",
					studentId); ResultSet r = p.executeQuery()) {
				require(r.next(), "Unknown roster ID");
				require(r.getTimestamp(4) == null, "Code already used");
				require(r.getString(1).equalsIgnoreCase(email) && Passwords.verify(code, r.getString(3)),
						"Invalid email or activation code");
				String name = r.getString(2);
				long id = insert(c, "INSERT INTO users(student_id,email,full_name,password_hash,contact) VALUES(?,?,?,?,?)",
						studentId, email, name, Passwords.hash(password), phone);
				update(c, "UPDATE student_roster SET activated_at=UTC_TIMESTAMP() WHERE student_id=?", studentId);
				insert(c, "INSERT INTO connection_tags(owner_id,name) VALUES(?,?)", id, "Friends");
				return new User(id, studentId, email, name, phone, null);
			}
		});
	}

	public User login(String identity, String password) {
		try (Connection c = Database.open();
				PreparedStatement p = prepare(c,
						"SELECT id,student_id,email,full_name,contact,password_hash,profile_photo FROM users WHERE student_id=? OR email=?",
						identity, identity);
				ResultSet r = p.executeQuery()) {
			require(r.next() && Passwords.verify(password, r.getString(6)), "Invalid login");
			return new User(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5), r.getBytes("profile_photo"));
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	public User getUser(long userId) {
		try (Connection c = Database.open();
				PreparedStatement p = prepare(c,
						"SELECT id,student_id,email,full_name,contact,profile_photo FROM users WHERE id=?", userId);
				ResultSet r = p.executeQuery()) {
			require(r.next(), "User not found");
			return new User(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5), r.getBytes("profile_photo"));
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	public void savePhoto(long userId, byte[] photo) {
		transaction(c -> {
			update(c, "UPDATE users SET profile_photo=? WHERE id=?", photo, userId);
			return null;
		});
	}

	public void updateProfile(long userId, String name, String contact) {
		require(name != null && !name.isBlank() && name.length() <= 100, "Invalid name");
		require(contact == null || contact.length() <= 60, "Contact is too long");
		transaction(c -> {
			update(c, "UPDATE users SET full_name=?,contact=? WHERE id=?", name.trim(), contact, userId);
			return null;
		});
	}

	public void changePassword(long userId, String oldPassword, String newPassword) {
		require(newPassword != null && newPassword.length() >= 8, "Password must have at least 8 characters");
		transaction(c -> {
			try (PreparedStatement p = prepare(c, "SELECT password_hash FROM users WHERE id=? FOR UPDATE", userId);
					ResultSet r = p.executeQuery()) {
				require(r.next() && Passwords.verify(oldPassword, r.getString(1)), "Invalid password");
				update(c, "UPDATE users SET password_hash=? WHERE id=?", Passwords.hash(newPassword), userId);
				return null;
			}
		});
	}
}
