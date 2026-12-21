package backend;

import java.sql.*;
import java.util.*;
import static backend.Database.*;

/** Local administrator access and the in-app student verification queue. */
public final class AdminService {
    private boolean signedIn;
    private final String configuredEmail;
    private final String passwordHash;

    public AdminService() { this(System.getenv("RIDECIRCLE_ADMIN_EMAIL"),System.getenv("RIDECIRCLE_ADMIN_PASSWORD_HASH")); }
    AdminService(String email,String hash) { configuredEmail=email;passwordHash=hash; }

    public record Student(String studentId, String name, String email, String state,
                          boolean hasAccount, String contact, byte[] photo,
                          String department,String intake,String section) {}

    public boolean login(String email, String password) {
        signedIn = configuredEmail != null && passwordHash != null && email != null && password != null
                && configuredEmail.equalsIgnoreCase(email.trim()) && Passwords.verify(password, passwordHash);
        return signedIn;
    }

    public void signOut() { signedIn = false; }

    private void requireAdmin() { require(signedIn, "Admin sign-in required"); }

    public List<Student> students() {
        requireAdmin();
        try (Connection c = Database.open(); PreparedStatement p = prepare(c,
                "SELECT s.student_id,COALESCE(u.full_name,s.full_name),s.email,s.activation_hash,s.activated_at,u.id,u.contact,u.profile_photo " +
                "FROM student_roster s LEFT JOIN users u ON u.student_id=s.student_id ORDER BY s.student_id");
             ResultSet r = p.executeQuery()) {
            List<Student> result = new ArrayList<>();
            while (r.next()) {
                var details=StudentMetadata.read(r.getString(4),r.getString(3));
                result.add(new Student(r.getString(1),r.getString(2),r.getString(3),
                    r.getTimestamp(5)!=null?"Verified":r.getObject(6)==null?"Not registered":details.rejected()?"Rejected":"Pending",
                    r.getObject(6)!=null,r.getString(7),r.getBytes(8),details.department,details.intake,details.section));
            }
            return result;
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    public void decide(String studentId, boolean approve) {
        requireAdmin();
        transaction(c -> {
            String marker;
            try(PreparedStatement p=prepare(c,"SELECT activation_hash,email FROM student_roster WHERE student_id=? FOR UPDATE",studentId);
                ResultSet r=p.executeQuery()) {
                require(r.next(),"Student not found");
                marker=StudentMetadata.read(r.getString(1),r.getString(2)).withStatus(approve?"A":"R").encode();
            }
            update(c,approve
                    ? "UPDATE student_roster SET activated_at=UTC_TIMESTAMP(),activation_hash=? WHERE student_id=?"
                    : "UPDATE student_roster SET activated_at=NULL,activation_hash=? WHERE student_id=?",marker,studentId);
            return null;
        });
    }

    public void addVerified(String studentId, String name, String email) {
        addVerified(studentId,name,email,"","");
    }

    public void addVerified(String studentId, String name, String email,String intake,String section) {
        requireAdmin();
        String id=studentId==null?"":studentId.trim();
        String display=name==null?"":name.trim();
        String mail=email==null?"":email.trim().toLowerCase(Locale.ROOT);
        String year=intake==null?"":intake.trim(),group=section==null?"":section.trim();
        AuthService.validateStudentIdentity(id,mail);
        require(!display.isBlank() && display.length()<=100,"Enter a name up to 100 characters");
        require(year.length()<=30 && group.length()<=30,"Intake and section must each be at most 30 characters");
        transaction(c -> {
            StudentMetadata previous=null;
            try (PreparedStatement p = prepare(c,"SELECT email,activation_hash FROM student_roster WHERE student_id=? FOR UPDATE",id);
                 ResultSet r=p.executeQuery()) {
                if(r.next()) {
                    require(mail.equalsIgnoreCase(r.getString(1)),"Student ID belongs to another email");
                    previous=StudentMetadata.read(r.getString(2),mail);
                }
            }
            try (PreparedStatement p=prepare(c,"SELECT student_id FROM student_roster WHERE email=? FOR UPDATE",mail);
                 ResultSet r=p.executeQuery()) {
                if(r.next())require(id.equals(r.getString(1)),"Email belongs to another student ID");
            }
            String marker=new StudentMetadata("A",previous==null?StudentMetadata.departmentFor(mail):previous.department,
                    year.isBlank() && previous!=null?previous.intake:year,
                    group.isBlank() && previous!=null?previous.section:group).encode();
            update(c,"INSERT INTO student_roster(student_id,email,full_name,activation_hash,activated_at) " +
                    "VALUES(?,?,?,?,UTC_TIMESTAMP()) ON DUPLICATE KEY UPDATE full_name=VALUES(full_name),activation_hash=VALUES(activation_hash),activated_at=UTC_TIMESTAMP()",
                    id,mail,display,marker);
            return null;
        });
    }

    public void removeVerified(String studentId) {
        requireAdmin();
        transaction(c -> {
            try (PreparedStatement p=prepare(c,"SELECT 1 FROM users WHERE student_id=?",studentId);
                 ResultSet r=p.executeQuery()) {
                if(r.next()) {
                    String marker;
                    try(PreparedStatement detail=prepare(c,"SELECT activation_hash,email FROM student_roster WHERE student_id=? FOR UPDATE",studentId);
                        ResultSet row=detail.executeQuery()) {
                        require(row.next(),"Student not found");
                        marker=StudentMetadata.read(row.getString(1),row.getString(2)).withStatus("R").encode();
                    }
                    update(c,"UPDATE student_roster SET activated_at=NULL,activation_hash=? WHERE student_id=?",marker,studentId);
                }
                else update(c,"DELETE FROM student_roster WHERE student_id=?",studentId);
            }
            return null;
        });
    }

    public static void main(String[] args) {
        if(args.length==1 && args[0].equals("hash")) {
            java.io.Console console=System.console();
            if(console==null) throw new IllegalStateException("Run this command in a terminal");
            char[] secret=console.readPassword("Admin password: ");
            require(secret!=null && secret.length>=8,"Use at least 8 characters");
            System.out.println(Passwords.hash(new String(secret)));
            Arrays.fill(secret,'\0');
        }
    }
}
