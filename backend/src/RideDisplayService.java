package backend;

import java.sql.*;
import java.util.*;

/** Read-only details needed by discovery cards. */
public final class RideDisplayService {
    public record Display(String hostName,String myStatus,byte[] cover,byte[] hostPhoto) {}
    public Map<Long,Display> forRides(List<Ride> rides,long viewer) {
        Map<Long,Display> result=new HashMap<>();
        try(Connection c=Database.open(); PreparedStatement p=c.prepareStatement("SELECT u.full_name,m.status,r.cover,u.profile_photo FROM rides r JOIN users u ON u.id=r.host_id LEFT JOIN ride_participants m ON m.ride_id=r.id AND m.user_id=? WHERE r.id=?")) {
            for(Ride ride:rides) {
                p.setLong(1,viewer);p.setLong(2,ride.id());
                try(ResultSet q=p.executeQuery()) { if(q.next()) result.put(ride.id(),new Display(q.getString(1),q.getString(2),q.getBytes(3),q.getBytes(4))); }
            }
            return result;
        } catch(SQLException e) { throw new IllegalStateException(e); }
    }
}
