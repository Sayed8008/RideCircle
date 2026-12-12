package edu.ridecircle.service;

import edu.ridecircle.dao.Database;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import static edu.ridecircle.dao.Database.*;

public final class NotificationService {
	public record Notice(long id, String kind, String message, Long rideId, Long connectionId, Instant created,
			boolean read) {
	}

	public List<Notice> inbox(long user, long afterId) {
		List<Notice> out = new ArrayList<>();
		try (Connection c = Database.open();
				PreparedStatement p = prepare(c,
						"SELECT id,kind,message,ride_id,connection_id,created_utc,read_utc FROM notifications WHERE user_id=? AND id>? ORDER BY id DESC LIMIT 100",
						user, afterId);
				ResultSet r = p.executeQuery()) {
			while (r.next())
				out.add(new Notice(r.getLong(1), r.getString(2), r.getString(3),
						r.getObject(4) == null ? null : r.getLong(4), r.getObject(5) == null ? null : r.getLong(5),
						r.getTimestamp(6).toInstant(), r.getTimestamp(7) != null));
			return out;
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	public void markRead(long user, long notice) {
		transaction(c -> {
			update(c,
					"UPDATE notifications SET read_utc=COALESCE(read_utc,UTC_TIMESTAMP()) WHERE id=? AND user_id=?",
					notice, user);
			return null;
		});
	}

	public int unreadCount(long user) {
		try (Connection c = Database.open();
				PreparedStatement p = prepare(c,
						"SELECT COUNT(*) FROM notifications WHERE user_id=? AND read_utc IS NULL", user);
				ResultSet q = p.executeQuery()) {
			q.next();
			return q.getInt(1);
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	public void markAllRead(long user) {
		transaction(c -> {
			update(c, "UPDATE notifications SET read_utc=UTC_TIMESTAMP() WHERE user_id=? AND read_utc IS NULL",
					user);
			return null;
		});
	}

}
