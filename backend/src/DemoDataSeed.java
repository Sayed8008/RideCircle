package backend;

import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.*;
import java.util.*;

/** Rerunnable synthetic data for the fresh demo database. Uses normal services for mutations. */
public final class DemoDataSeed {
    private static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");
    private final AuthService auth = new AuthService();
    private final CircleService circle = new CircleService();
    private final RideService rides = new RideService();
    private final String password;
    private final Map<Integer,Long> users = new HashMap<>();
    private final Map<String,Long> places = new HashMap<>();

    private DemoDataSeed(String password) { this.password = password; }

    public static void main(String[] args) throws Exception {
        String password = System.getenv("RIDECIRCLE_DEMO_SEED_PASSWORD");
        if (password == null || password.isBlank())
            throw new IllegalArgumentException("Run scripts/seed-demo-data.sh to enter the password.");
        new DemoDataSeed(password).seed();
    }

    private void seed() throws Exception {
        String[] names = {"Student A", "Tanvir Ahmed", "Fahim Hasan", "Nusrat Jahan",
                "Rakib Islam", "Sadia Rahman", "Abir Hossain", "Shakib Khan"};
        for (int n = 1; n <= 8; n++) users.put(n, account(n, names[n - 1]));
        for (String area : List.of("Campus", "Mirpur 10", "Dhanmondi", "Uttara", "Gulshan",
                "Sylhet", "Gazipur", "Chattogram")) places.put(area, location(area));

        connect(1,2); connect(1,3); connect(1,4); connect(1,5); connect(1,6);
        connect(2,4); connect(5,2); connect(5,3); connect(5,4);
        connect(6,7); connect(8,7); connect(8,4);
        tagConnection(2,"Batchmates","Close friends");
        tagConnection(3,"Neighbours");
        tagConnection(4,"Batchmates");
        tagConnection(5,"Travel buddies");
        tagConnection(6,"Travel buddies","Batchmates");
        if (!connected(8,1) && !requestPending(8,1))
            circle.request(users.get(8),users.get(1),List.of(tag(8,"Friends")));

        LocalDate today = LocalDate.now(DHAKA);
        LocalTime now = LocalTime.now(DHAKA);
        instant("tanvir",2,"Mirpur 10",now.plusMinutes(12),3,30_000,"CNG",List.of(4),"Heading home after class.");
        instant("abir",7,"Dhanmondi",now.plusMinutes(20),4,48_000,"CAR",List.of(),"");
        instant("fahim",3,"Mirpur 10",now.plusMinutes(16),3,33_000,"CNG",List.of(),"");

        long own = trip("own-uttara",1,"Uttara",today.plusDays(2),LocalTime.of(14,0),
                4,60_000,"CAR",null,null,List.of(),null,"");
        trip("sadia-gazipur",6,"Gazipur",today.plusDays(4),LocalTime.of(9,0),
                4,120_000,"CAR",null,null,List.of(7),null,"");
        byte[] cover;
        try(var image=Objects.requireNonNull(DemoDataSeed.class.getResourceAsStream("/demo/sample-trip-cover.png"))) {
            cover=image.readAllBytes();
        }
        trip("rakib-weekend",5,"Sylhet",today.plusDays(7),LocalTime.of(7,0),
                8,1_200_000,"MICROBUS",today.plusDays(8),LocalTime.of(18,0),
                List.of(2,3,4),cover,"Travel partners welcome, whether or not you join our outing.");
        trip("shakib-chattogram",8,"Chattogram",today.plusDays(11),LocalTime.of(8,0),
                6,600_000,"MICROBUS",null,null,List.of(7,4),null,"");
        if (!participantExists(own,users.get(4))) rides.request(own,users.get(4));
        System.out.println("Demo data ready. New accounts use the entered password; existing accounts keep their passwords.");
        System.out.println("Reload the app to see rides, connections, requests and notifications.");
    }

    private long account(int number,String name) {
        String id = "RC-DEMO-%02d".formatted(number);
        String email = "student%d@example.test".formatted(number);
        Database.transaction(c -> {
            Database.update(c,"INSERT IGNORE INTO student_roster(student_id,email,full_name,activation_hash,activated_at) VALUES(?,?,?,'DEMO',UTC_TIMESTAMP())",
                    id,email,name);
            return null;
        });
        AuthService.User user = userExists(id) ? existingAccount(id) : Database.transaction(c -> {
            long uid=Database.insert(c,"INSERT INTO users(student_id,email,full_name,password_hash) VALUES(?,?,?,?)",
                    id,email,name,Passwords.hash(password));
            Database.insert(c,"INSERT INTO connection_tags(owner_id,name) VALUES(?,?)",uid,"Friends");
            return new AuthService.User(uid,id,email,name,null,null);
        });
        if (!user.name().equals(name)) auth.updateProfile(user.id(),name,user.contact());
        Database.transaction(c -> {Database.update(c,"UPDATE student_roster SET activated_at=UTC_TIMESTAMP() WHERE student_id=?",id);return null;});
        return user.id();
    }

    private AuthService.User existingAccount(String id) {
        try (Connection c=Database.open();
                PreparedStatement p=Database.prepare(c,
                        "SELECT id,student_id,email,full_name,contact,profile_photo FROM users WHERE student_id=?",id);
                ResultSet r=p.executeQuery()) {
            if (!r.next()) throw new IllegalStateException("Demo account disappeared: " + id);
            return new AuthService.User(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),
                    r.getString(5),r.getBytes(6));
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    private boolean userExists(String id) {
        try (Connection c=Database.open();
                PreparedStatement p=Database.prepare(c,"SELECT 1 FROM users WHERE student_id=?",id);
                ResultSet r=p.executeQuery()) { return r.next(); }
        catch (SQLException e) { throw new IllegalStateException(e); }
    }

    private long location(String area) {
        return Database.transaction(c -> {
            Database.update(c,"INSERT IGNORE INTO areas(name) VALUES(?)",area);
            long areaId;
            try (PreparedStatement p=Database.prepare(c,"SELECT id FROM areas WHERE name=?",area);
                    ResultSet r=p.executeQuery()) { r.next(); areaId=r.getLong(1); }
            String name = area.equals("Campus") ? "Main Gate" : "Central Stop";
            Database.update(c,"INSERT IGNORE INTO locations(area_id,name) VALUES(?,?)",areaId,name);
            try (PreparedStatement p=Database.prepare(c,"SELECT id FROM locations WHERE area_id=? AND name=?",areaId,name);
                    ResultSet r=p.executeQuery()) { r.next(); return r.getLong(1); }
        });
    }

    private long tag(int owner,String name) {
        for (CircleService.Tag tag:circle.tags(users.get(owner)))
            if (tag.name().equals(name)) return tag.id();
        return circle.createTag(users.get(owner),name);
    }

    private boolean connected(int a,int b) {
        return circle.connections(users.get(a),null).stream().anyMatch(s -> s.id()==users.get(b));
    }
    private boolean requestPending(int a,int b) {
        return circle.connectionRequests(users.get(a)).stream().anyMatch(r -> r.otherId()==users.get(b));
    }
    private void connect(int a,int b) {
        if (connected(a,b)) return;
        CircleService.ConnectionView pending = circle.connectionRequests(users.get(a)).stream()
                .filter(r -> r.otherId()==users.get(b)).findFirst().orElse(null);
        if (pending != null && pending.incoming())
            circle.respond(users.get(a),users.get(b),true,List.of(tag(a,"Friends")));
        else if (pending != null)
            circle.respond(users.get(b),users.get(a),true,List.of(tag(b,"Friends")));
        else {
            circle.request(users.get(a),users.get(b),List.of(tag(a,"Friends")));
            circle.respond(users.get(b),users.get(a),true,List.of(tag(b,"Friends")));
        }
    }
    private void tagConnection(int other,String... names) {
        List<Long> tags = new ArrayList<>();
        for (String name:names) tags.add(tag(1,name));
        circle.setTags(users.get(1),users.get(other),tags);
    }

    private String key(String name) {
        return UUID.nameUUIDFromBytes(("ridecircle-demo-3.6-"+name).getBytes(StandardCharsets.UTF_8)).toString();
    }
    private Long existing(String name) {
        try (Connection c=Database.open();
                PreparedStatement p=Database.prepare(c,"SELECT id FROM rides WHERE publication_key=?",key(name));
                ResultSet r=p.executeQuery()) { return r.next()?r.getLong(1):null; }
        catch (SQLException e) { throw new IllegalStateException(e); }
    }

    private void instant(String name,int host,String destination,LocalTime time,int capacity,long cost,
            String vehicle,List<Integer> companions,String note) {
        LocalDate today = LocalDate.now(DHAKA);
        Instant departure = today.atTime(time).atZone(DHAKA).toInstant();
        if (!departure.isAfter(Instant.now())) return;
        String publication = "instant-"+today+"-"+name;
        if (existing(publication)!=null) return;
        List<Long> invitees = companions.stream().map(users::get).toList();
        RideDraft draft = new RideDraft(key(publication),places.get("Campus"),places.get(destination),
                null,departure,45,null,null,"Main gate",null,vehicle,capacity,cost,note,true,
                false,null,null,invitees);
        long ride = rides.publish(users.get(host),draft);
        accept(ride,host,companions);
    }

    private long trip(String name,int host,String destination,LocalDate date,LocalTime time,
            int capacity,long cost,String vehicle,LocalDate returnDate,LocalTime returnTime,
            List<Integer> companions,byte[] cover,String note) {
        Long old = existing(name);
        if (old!=null) return old;
        Instant departure = date.atTime(time).atZone(DHAKA).toInstant();
        Instant returnDeparture = returnDate==null?null:returnDate.atTime(returnTime).atZone(DHAKA).toInstant();
        List<Long> invitees = companions.stream().map(users::get).toList();
        RideDraft draft = new RideDraft(key(name),places.get("Campus"),places.get(destination),
                switch(name) {
                    case "own-uttara" -> "Uttara Afternoon Trip";
                    case "sadia-gazipur" -> "Gazipur Getaway";
                    case "rakib-weekend" -> "Weekend Escape";
                    case "shakib-chattogram" -> "Chattogram Trip";
                    default -> throw new IllegalArgumentException("Unknown demo trip: "+name);
                },departure,360,returnDeparture,
                returnDeparture==null?null:360,"Main gate",returnDeparture==null?null:"City centre",
                vehicle,capacity,cost,note,true,true,cover,cover==null?null:"image/png",invitees);
        long ride = rides.publish(users.get(host),draft);
        accept(ride,host,companions);
        return ride;
    }
    private void accept(long ride,int host,List<Integer> companions) {
        for (int number:companions)
            for (RideService.Invitation invitation:rides.invitations(users.get(host),true))
                if (invitation.rideId()==ride && invitation.recipientId()==users.get(number)
                        && invitation.status().equals("PENDING"))
                    rides.respondInvitation(invitation.id(),users.get(number),true);
    }
    private boolean participantExists(long ride,long user) {
        try (Connection c=Database.open();
                PreparedStatement p=Database.prepare(c,"SELECT 1 FROM ride_participants WHERE ride_id=? AND user_id=?",ride,user);
                ResultSet r=p.executeQuery()) { return r.next(); }
        catch (SQLException e) { throw new IllegalStateException(e); }
    }
}
