package edu.ridecircle.service;

import edu.ridecircle.dao.Database;
import java.sql.*;
import java.util.*;

/** Campus pickup and destination choices from the seeded location table. */
public final class Places {
    public record Place(long id, String area, String name) {
        @Override public String toString() { return area; }
    }
    public List<Place> all() {
        List<Place> result = new ArrayList<>();
        try (Connection c = Database.open(); PreparedStatement p = c.prepareStatement("SELECT l.id,a.name,l.name FROM locations l JOIN areas a ON a.id=l.area_id ORDER BY l.id"); ResultSet r=p.executeQuery()) {
            while (r.next()) result.add(new Place(r.getLong(1),r.getString(2),r.getString(3)));
            return result;
        } catch(SQLException e) { throw new IllegalStateException(e); }
    }
}
