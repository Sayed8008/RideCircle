package backend;

import java.sql.*;
import java.util.Locale;
import static backend.Database.*;

public final class AuthService {
	public record User(long id, String studentId, String email, String name, String contact, byte[] photo) {
	}

	public static boolean validPhone(String phone) {
		return phone != null && phone.length() <= 60
				&& phone.replace(" ", "").replace("-", "").matches("[+]?[0-9]{7,15}");
	}

	public static void validateStudentIdentity(String studentId, String email) {
		String id=studentId==null?"":studentId.trim();
		String mail=email==null?"":email.trim().toLowerCase(Locale.ROOT);
		require(id.matches("[0-9]{11}"),"Student ID must be exactly 11 digits, for example 20255103162.");
		require(mail.matches(id+"@(cse|eee|bba)\\.bubt\\.edu\\.bd"),
				"Email must use your student ID followed by @cse.bubt.edu.bd, @eee.bubt.edu.bd, or @bba.bubt.edu.bd.");
	}

	public User registerStudent(String studentId, String name, String email, String password) {
		return registerStudent(studentId,name,email,password,"","");
	}

	public User registerStudent(String studentId, String name, String email, String password, String intake, String section) {
		String id = studentId == null ? "" : studentId.trim();
		String display = name == null ? "" : name.trim();
		String mail = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
		String intakeValue=intake==null?"":intake.trim(),sectionValue=section==null?"":section.trim();
		validateStudentIdentity(id,mail);
		require(!display.isBlank() && display.length() <= 100, "Enter your name (up to 100 characters)");
		require(intakeValue.length()<=30 && sectionValue.length()<=30,"Intake and section must each be at most 30 characters");
		require(password != null && password.length() >= 8, "Use a password of at least 8 characters");
		return transaction(c -> {
			try (PreparedStatement p=prepare(c,"SELECT 1 FROM users WHERE student_id=? OR email=?",id,mail);
					ResultSet r=p.executeQuery()) { require(!r.next(),"An account with this ID or email already exists"); }
			try (PreparedStatement p=prepare(c,"SELECT student_id FROM student_roster WHERE email=?",mail);
					ResultSet r=p.executeQuery()) {
				if(r.next())require(id.equals(r.getString(1)),"This email is assigned to another student ID");
			}
			try (PreparedStatement p = prepare(c,
					"SELECT email,activated_at,activation_hash FROM student_roster WHERE student_id=? FOR UPDATE", id);
					ResultSet r = p.executeQuery()) {
				if (r.next()) {
					require(mail.equalsIgnoreCase(r.getString(1)), "This student ID is assigned to another email");
					var details=StudentMetadata.read(r.getString(3),mail);
					String marker=details.withDetails(StudentMetadata.departmentFor(mail),
							intakeValue.isBlank()?details.intake:intakeValue,sectionValue.isBlank()?details.section:sectionValue).encode();
					update(c,"UPDATE student_roster SET full_name=?,activation_hash=? WHERE student_id=?",display,marker,id);
				} else {
					String marker=new StudentMetadata("P",StudentMetadata.departmentFor(mail),intakeValue,sectionValue).encode();
					update(c, "INSERT INTO student_roster(student_id,email,full_name,activation_hash) VALUES(?,?,?,?)",
							id, mail, display,marker);
				}
			}
			long userId = insert(c,
					"INSERT INTO users(student_id,email,full_name,password_hash) VALUES(?,?,?,?)",
					id, mail, display, Passwords.hash(password));
			insert(c, "INSERT INTO connection_tags(owner_id,name) VALUES(?,?)", userId, "Friends");
			return new User(userId, id, mail, display, null, null);
		});
	}

	public boolean isVerified(long userId) {
		try (Connection c = Database.open()) {
			return isVerified(c, userId);
		} catch (SQLException e) { throw new IllegalStateException(e); }
	}

	public String verificationStatus(long userId) {
		try (Connection c=Database.open(); PreparedStatement p=prepare(c,
				"SELECT s.activated_at,s.activation_hash FROM users u JOIN student_roster s ON s.student_id=u.student_id WHERE u.id=?",userId);
				ResultSet r=p.executeQuery()) {
			require(r.next(),"Account not found");
			return r.getTimestamp(1)!=null?"Verified":StudentMetadata.read(r.getString(2),null).rejected()?"Rejected":"Pending";
		} catch(SQLException e) {throw new IllegalStateException(e);}
	}

	public static boolean isVerified(Connection c, long userId) throws SQLException {
		try (PreparedStatement p = prepare(c,
					"SELECT 1 FROM users u JOIN student_roster s ON s.student_id=u.student_id AND s.email=u.email WHERE u.id=? AND s.activated_at IS NOT NULL", userId);
					ResultSet r = p.executeQuery()) { return r.next(); }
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

	public record AcademicDetails(String department,String intake,String section) {}

	public AcademicDetails academicDetails(long userId) {
		try(Connection c=Database.open(); PreparedStatement p=prepare(c,
				"SELECT s.activation_hash,s.email FROM users u JOIN student_roster s ON s.student_id=u.student_id WHERE u.id=?",userId);
			 ResultSet r=p.executeQuery()) {
			require(r.next(),"Student not found");
			var d=StudentMetadata.read(r.getString(1),r.getString(2));
			return new AcademicDetails(d.department,d.intake,d.section);
		}catch(SQLException e){throw new IllegalStateException(e);}
	}

	public void updateAcademicDetails(long userId,String department,String intake,String section) {
		String dept=department==null?"":department.trim(),year=intake==null?"":intake.trim(),group=section==null?"":section.trim();
		require(dept.length()<=100 && year.length()<=30 && group.length()<=30,"Academic details are too long");
		transaction(c->{
			try(PreparedStatement p=prepare(c,"SELECT s.student_id,s.activation_hash,s.email FROM users u JOIN student_roster s ON s.student_id=u.student_id WHERE u.id=? FOR UPDATE",userId);
				ResultSet r=p.executeQuery()) {
				require(r.next(),"Student not found");
				String id=r.getString(1);
				String marker=StudentMetadata.read(r.getString(2),r.getString(3)).withDetails(dept,year,group).encode();
				update(c,"UPDATE student_roster SET activation_hash=? WHERE student_id=?",marker,id);
			}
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
