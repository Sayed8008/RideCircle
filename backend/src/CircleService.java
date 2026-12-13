package backend;

import java.sql.*;
import java.util.*;
import static backend.Database.*;

/** A connection is one unordered pair. Private tag assignments belong to each endpoint. */
public final class CircleService {
	public record Student(long id, String studentId, String name) {
        @Override public String toString() { return name; }
	}

	public List<Student> findStudents(long viewer, String search) {
		require(search != null && !search.isBlank(), "Enter a name or student ID");
		List<Student> out = new ArrayList<>();
		try (Connection c = Database.open();
				PreparedStatement p = prepare(c,
						"SELECT id,student_id,full_name FROM users WHERE id<>? AND (student_id=? OR full_name LIKE ?) ORDER BY full_name LIMIT 30",
						viewer, search, "%" + search + "%");
				ResultSet r = p.executeQuery()) {
			while (r.next())
				out.add(new Student(r.getLong(1), r.getString(2), r.getString(3)));
			return out;
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	private long connection(Connection c, long a, long b, boolean lock) throws SQLException {
		try (PreparedStatement p = prepare(c,
				"SELECT id FROM connections WHERE user_low=? AND user_high=?" + (lock ? " FOR UPDATE" : ""),
				Math.min(a, b), Math.max(a, b)); ResultSet r = p.executeQuery()) {
			return r.next() ? r.getLong(1) : 0;
		}
	}

	private void assign(Connection c, long connection, long owner, Collection<Long> tags) throws SQLException {
		require(tags != null && !tags.isEmpty(), "At least one private tag required");
		update(c, "DELETE FROM connection_tag_assignments WHERE connection_id=? AND owner_id=?", connection,
				owner);
		for (long tag : new HashSet<>(tags)) {
			try (PreparedStatement p = prepare(c, "SELECT 1 FROM connection_tags WHERE id=? AND owner_id=?", tag,
					owner); ResultSet r = p.executeQuery()) {
				require(r.next(), "Tag is not yours");
			}
			update(c, "INSERT INTO connection_tag_assignments(connection_id,owner_id,tag_id) VALUES(?,?,?)",
					connection, owner, tag);
		}
	}

	public long createTag(long owner, String name) {
		require(name != null && !name.isBlank() && name.length() <= 40, "Invalid tag");
		return transaction(c -> {
			lockUsers(c, owner);
			return insert(c, "INSERT INTO connection_tags(owner_id,name) VALUES(?,?)", owner, name.trim());
		});
	}

	public void renameTag(long owner, long tag, String name) {
		require(name != null && !name.isBlank() && name.length() <= 40, "Invalid tag");
		transaction(c -> {
			lockUsers(c, owner);
			update(c, "UPDATE connection_tags SET name=? WHERE id=? AND owner_id=?", name.trim(), tag, owner);
			return null;
		});
	}

	public void deleteTag(long owner, long tag) {
		transaction(c -> {
			lockUsers(c, owner);
			update(c, "DELETE FROM connection_tag_assignments WHERE owner_id=? AND tag_id=?", owner, tag);
			update(c, "DELETE FROM connection_tags WHERE id=? AND owner_id=?", tag, owner);
			return null;
		});
	}

	public void setTags(long owner, long other, Collection<Long> tags) {
		transaction(c -> {
			lockUsers(c, owner);
			long id = connection(c, owner, other, true);
			require(id != 0, "Connection not found");
			try (PreparedStatement p = prepare(c, "SELECT status FROM connections WHERE id=?", id);
					ResultSet r = p.executeQuery()) {
				r.next();
				require(r.getString(1).equals("ACCEPTED"), "Connection is not accepted");
			}
			assign(c, id, owner, tags);
			return null;
		});
	}

	public void request(long sender, long recipient, Collection<Long> tags) {
		require(sender != recipient, "Cannot connect to yourself");
		transaction(c -> {
			lockUsers(c, sender, recipient);
			long id = connection(c, sender, recipient, true);
			if (id == 0)
				id = insert(c,
						"INSERT INTO connections(user_low,user_high,requested_by,status) VALUES(?,?,?,'PENDING')",
						Math.min(sender, recipient), Math.max(sender, recipient), sender);
			else {
				try (PreparedStatement p = prepare(c, "SELECT status,requested_by FROM connections WHERE id=?",
						id); ResultSet r = p.executeQuery()) {
					r.next();
					require(!r.getString(1).equals("ACCEPTED") && !r.getString(1).equals("PENDING"),
							"Connection request already exists");
				}
				update(c,
						"UPDATE connections SET requested_by=?,status='PENDING',updated_utc=UTC_TIMESTAMP() WHERE id=?",
						sender, id);
			}
			assign(c, id, sender, tags);
			update(c, "DELETE FROM connection_tag_assignments WHERE connection_id=? AND owner_id=?", id,
					recipient);
			String senderName;
			try(PreparedStatement p=prepare(c,"SELECT full_name FROM users WHERE id=?",sender);
				ResultSet r=p.executeQuery()) {
				require(r.next(),"Student not found");
				senderName=r.getString(1);
			}
			insert(c,
					"INSERT INTO notifications(user_id,kind,message,connection_id) VALUES(?,'CONNECTION_REQUEST',?,?)",
					recipient,senderName+" sent you a Circle request",id);
			return null;
		});
	}

	public void respond(long recipient, long sender, boolean accept, Collection<Long> tags) {
		transaction(c -> {
			lockUsers(c, recipient, sender);
			long id = connection(c, recipient, sender, true);
			require(id != 0, "Request not found");
			try (PreparedStatement p = prepare(c, "SELECT status,requested_by FROM connections WHERE id=?", id);
					ResultSet r = p.executeQuery()) {
				r.next();
				require(r.getString(1).equals("PENDING") && r.getLong(2) == sender, "No incoming request");
			}
			if (accept)
				assign(c, id, recipient, tags);
			else
				update(c, "DELETE FROM connection_tag_assignments WHERE connection_id=?", id);
			update(c, "UPDATE connections SET status=?,updated_utc=UTC_TIMESTAMP() WHERE id=?",
					accept ? "ACCEPTED" : "DECLINED", id);
			insert(c,
					"INSERT INTO notifications(user_id,kind,message,connection_id) VALUES(?,'CONNECTION_RESPONSE',?,?)",
					sender, accept ? "Circle request accepted" : "Circle request declined", id);
			return null;
		});
	}

	public void cancelOrRemove(long actor, long other) {
		transaction(c -> {
			lockUsers(c, actor, other);
			long id = connection(c, actor, other, true);
			require(id != 0, "Connection not found");
			try (PreparedStatement p = prepare(c, "SELECT status,requested_by FROM connections WHERE id=?", id);
					ResultSet r = p.executeQuery()) {
				r.next();
				require(r.getString(1).equals("ACCEPTED")
						|| r.getString(1).equals("PENDING") && r.getLong(2) == actor, "Not authorized");
			}
			update(c, "DELETE FROM connection_tag_assignments WHERE connection_id=?", id);
			update(c, "UPDATE connections SET status='CANCELLED',updated_utc=UTC_TIMESTAMP() WHERE id=?", id);
			return null;
		});
	}

	public List<Student> connections(long owner, Long tagFilter) {
		List<Student> out = new ArrayList<>();
		String sql = "SELECT u.id,u.student_id,u.full_name FROM connections c JOIN users u ON u.id=IF(c.user_low=?,c.user_high,c.user_low) WHERE c.status='ACCEPTED' AND (c.user_low=? OR c.user_high=?) AND (? IS NULL OR EXISTS(SELECT 1 FROM connection_tag_assignments a WHERE a.connection_id=c.id AND a.owner_id=? AND a.tag_id=?)) ORDER BY u.full_name";
		try (Connection c = Database.open();
				PreparedStatement p = prepare(c, sql, owner, owner, owner, tagFilter, owner, tagFilter);
				ResultSet r = p.executeQuery()) {
			while (r.next())
				out.add(new Student(r.getLong(1), r.getString(2), r.getString(3)));
			return out;
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	public record ConnectionView(long id, long otherId, String otherName, String status, boolean incoming) {
	}

	public List<ConnectionView> connectionRequests(long owner) {
		List<ConnectionView> out = new ArrayList<>();
		try (java.sql.Connection c = Database.open();
				PreparedStatement p = prepare(c,
						"SELECT c.id,u.id,u.full_name,c.status,c.requested_by FROM connections c JOIN users u ON u.id=IF(c.user_low=?,c.user_high,c.user_low) WHERE (c.user_low=? OR c.user_high=?) AND c.status='PENDING' ORDER BY c.updated_utc DESC",
						owner, owner, owner);
				ResultSet q = p.executeQuery()) {
			while (q.next())
				out.add(new ConnectionView(q.getLong(1), q.getLong(2), q.getString(3), q.getString(4),
						q.getLong(5) != owner));
			return out;
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	public Map<Long,List<Tag>> connectionTags(long owner) {
        Map<Long,List<Tag>> out=new HashMap<>();
        try (Connection c=Database.open(); PreparedStatement p=prepare(c,
                "SELECT IF(c.user_low=?,c.user_high,c.user_low),t.id,t.name FROM connections c JOIN connection_tag_assignments a ON a.connection_id=c.id AND a.owner_id=? JOIN connection_tags t ON t.id=a.tag_id WHERE c.status='ACCEPTED' AND (c.user_low=? OR c.user_high=?) ORDER BY t.name",owner,owner,owner,owner);
                ResultSet r=p.executeQuery()) {
            while(r.next()) out.computeIfAbsent(r.getLong(1),x->new ArrayList<>()).add(new Tag(r.getLong(2),r.getString(3)));
            return out;
        } catch(SQLException e) { throw new IllegalStateException(e); }
    }

	public record Tag(long id, String name) {
        @Override public String toString() { return name; }
	}

	public List<Tag> tags(long owner) {
		List<Tag> out = new ArrayList<>();
		try (java.sql.Connection c = Database.open();
				PreparedStatement p = prepare(c,
						"SELECT id,name FROM connection_tags WHERE owner_id=? ORDER BY name", owner);
				ResultSet q = p.executeQuery()) {
			while (q.next())
				out.add(new Tag(q.getLong(1), q.getString(2)));
			return out;
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

}
