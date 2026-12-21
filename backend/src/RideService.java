package backend;

import java.sql.*;
import java.time.*;
import java.util.*;
import static backend.Database.*;

/** All ride state changes are checked and committed on one JDBC connection. */
public final class RideService {
	private static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");
	private static final String FIELDS = "r.id,r.host_id,r.origin_id,r.destination_id,r.title,r.departure_utc,r.duration_min,r.return_departure_utc,r.return_duration_min,r.meeting_point,r.return_meeting_point,r.transport,r.capacity,r.estimated_paisa,r.actual_paisa,r.notes,r.transport_arranged,r.status,(SELECT COUNT(*) FROM ride_participants p WHERE p.ride_id=r.id AND p.status='CONFIRMED') AS confirmed,r.planned_trip,r.outbound_finished_utc,r.return_finished_utc";

	private static Instant utc(ResultSet r, int i) throws SQLException {
		Timestamp t = r.getTimestamp(i);
		return t == null ? null : t.toInstant();
	}

	private static Ride map(ResultSet r) throws SQLException {
		return new Ride(r.getLong(1), r.getLong(2), r.getLong(3), r.getLong(4), r.getString(5), utc(r, 6),
				r.getInt(7), utc(r, 8), r.getObject(9) == null ? null : r.getInt(9), r.getString(10),
				r.getString(11), r.getString(12), r.getInt(13), r.getLong(14),
				r.getObject(15) == null ? null : r.getLong(15), r.getString(16), r.getBoolean(17),
				RideStatus.valueOf(r.getString(18)), r.getInt(19), r.getBoolean(20), utc(r, 21), utc(r, 22));
	}

	private Ride ride(Connection c, long id, boolean lock) throws SQLException {
		try (PreparedStatement p = prepare(c,
				"SELECT " + FIELDS + " FROM rides r WHERE r.id=?" + (lock ? " FOR UPDATE" : ""), id);
				ResultSet r = p.executeQuery()) {
			require(r.next(), "Ride not found");
			return map(r);
		}
	}

	private static void notifyUser(Connection c, long user, String kind, String message, Long ride)
			throws SQLException {
		insert(c, "INSERT INTO notifications(user_id,kind,message,ride_id) VALUES(?,?,?,?)", user, kind, message,
				ride);
	}

	private static String userName(Connection c,long user) throws SQLException {
		try(PreparedStatement p=prepare(c,"SELECT full_name FROM users WHERE id=?",user);
			ResultSet row=p.executeQuery()) {
			require(row.next(),"Student not found");
			return row.getString(1);
		}
	}

	private static void open(Ride r) {
		require(r.status() == RideStatus.OPEN && r.departure().isAfter(Instant.now()), "Recruitment is closed");
	}

	private static void host(Ride r, long user) {
		require(r.hostId() == user, "Only the host can do this");
	}

	private static void space(Ride r) {
		require(r.confirmedCount() < r.capacity(), "Ride is full");
	}

	private static void checkOverlap(Connection c, long user, Ride candidate) throws SQLException {
		// Caller holds candidate ride, then this user's row. Other confirmations for this user serialize here.
		try (PreparedStatement p = prepare(c,
				"SELECT r.id,r.departure_utc,r.duration_min,r.return_departure_utc,r.return_duration_min FROM rides r JOIN ride_participants p ON p.ride_id=r.id WHERE p.user_id=? AND p.status='CONFIRMED' AND r.status IN ('OPEN','IN_PROGRESS') AND r.id<>?",
				user, candidate.id()); ResultSet q = p.executeQuery()) {
			while (q.next()) {
				Instant start = utc(q, 2), ret = utc(q, 4);
				Instant end = (ret == null ? start : ret)
						.plusSeconds(60L * (ret == null ? q.getInt(3) : q.getInt(5)));
				require(!start.isBefore(candidate.finalArrival()) || !candidate.departure().isBefore(end),
						"Confirmed journeys overlap");
			}
		}
	}

	private static boolean connected(Connection c, long a, long b) throws SQLException {
		try (PreparedStatement p = prepare(c,
				"SELECT 1 FROM connections WHERE user_low=? AND user_high=? AND status='ACCEPTED'", Math.min(a, b),
				Math.max(a, b)); ResultSet r = p.executeQuery()) {
			return r.next();
		}
	}

	private static String participantStatus(Connection c, long ride, long user) throws SQLException {
		try (PreparedStatement p = prepare(c, "SELECT status FROM ride_participants WHERE ride_id=? AND user_id=?",
				ride, user); ResultSet r = p.executeQuery()) {
			return r.next() ? r.getString(1) : null;
		}
	}

	private static void status(Connection c, long ride, long user, String state) throws SQLException {
		update(c,
				"INSERT INTO ride_participants(ride_id,user_id,status,updated_utc) VALUES(?,?,?,UTC_TIMESTAMP()) ON DUPLICATE KEY UPDATE status=VALUES(status),updated_utc=UTC_TIMESTAMP()",
				ride, user, state);
	}

	private static void fulfill(Connection c, long ride, long user) throws SQLException {
		update(c,
				"UPDATE ride_invitations SET status='FULFILLED' WHERE ride_id=? AND recipient_id=? AND status='PENDING'",
				ride, user);
	}

	private static void validate(RideDraft d) {
		require(d.publicationKey() != null && d.publicationKey().matches("[0-9a-fA-F-]{36}"),
				"Publication key required");
		require(d.originId() != d.destinationId(), "Route must have distinct locations");
		require(d.departure() != null && d.departure().isAfter(Instant.now()), "Departure must be future");
		LocalDate today = LocalDate.now(DHAKA), date = d.departure().atZone(DHAKA).toLocalDate();
		require(!date.isAfter(today.plusDays(30)), "Too far ahead");
		require(d.durationMinutes() >= 5 && d.durationMinutes() <= 1440, "Invalid duration");
		require(d.capacity() >= 2 && d.capacity() <= 12 && d.estimatedPaisa() > 0, "Invalid capacity or cost");
		require(d.meetingPoint() != null && !d.meetingPoint().isBlank() && d.meetingPoint().length() <= 160,
				"Invalid meeting point");
		require(d.transport() != null && Set.of("CNG", "CAR", "MICROBUS").contains(d.transport()),
				"Invalid transport");
		require(d.notes() == null || d.notes().length() <= 2000, "Notes are too long");
		require(d.title() == null || d.title().length() <= 100, "Title too long");
		require(!d.plannedTrip() || d.title() != null && !d.title().isBlank(), "Trip title required");
		require(d.plannedTrip() ? date.isAfter(today) : date.equals(today), "Wrong departure day for ride type");
		require(d.plannedTrip() || d.returnDeparture() == null, "Instant rides are one way");
		require(d.plannedTrip() || d.cover() == null, "Instant rides have no cover");
		if (d.returnDeparture() != null) {
			require(d.returnDurationMinutes() != null && d.returnDurationMinutes() >= 5
					&& d.returnDurationMinutes() <= 1440, "Invalid return duration");
			require(d.returnMeetingPoint() != null && !d.returnMeetingPoint().isBlank()
					&& d.returnMeetingPoint().length() <= 160, "Return meeting point required");
			require(d.returnDeparture().isAfter(d.departure().plusSeconds(d.durationMinutes() * 60L)),
					"Return before outbound arrival");
			require(!d.returnDeparture().atZone(DHAKA).toLocalDate().isAfter(today.plusDays(30)),
					"Return too far ahead");
		} else
			require(d.returnDurationMinutes() == null && d.returnMeetingPoint() == null,
					"Return details require return departure");
	}

	private static boolean location(Connection c, long id) throws SQLException {
		try (PreparedStatement p = prepare(c, "SELECT 1 FROM locations WHERE id=?", id);
				ResultSet r = p.executeQuery()) {
			return r.next();
		}
	}

	public long publish(long hostId, RideDraft d) {
		validate(d);
		byte[] cover = CoverImages.prepare(d.cover(), d.coverMime());
		return transaction(c -> {
			List<Long> invitees = d.invitees() == null ? List.of() : d.invitees().stream().distinct().toList();
			long[] locks = new long[invitees.size() + 1];
			locks[0] = hostId;
			for (int i = 0; i < invitees.size(); i++)
				locks[i + 1] = invitees.get(i);
			lockUsers(c, locks);
			require(AuthService.isVerified(c, hostId), "Admin verification is required to publish a ride");
			require(location(c, d.originId()) && location(c, d.destinationId()), "Unknown location");
			for (long invitee : invitees)
				require(invitee != hostId && connected(c, hostId, invitee), "Invitee is not in your Circle");
			// The host is a confirmed participant, so publishing cannot overlap another confirmed journey.
			Ride probe = new Ride(0, hostId, d.originId(), d.destinationId(), d.title(), d.departure(),
					d.durationMinutes(), d.returnDeparture(), d.returnDurationMinutes(), d.meetingPoint(),
					d.returnMeetingPoint(), d.transport(), d.capacity(), d.estimatedPaisa(), null, d.notes(),
					d.transportArranged(), RideStatus.OPEN, 1, d.plannedTrip(), null, null);
			checkOverlap(c, hostId, probe);
			long id = insert(c,
					"INSERT INTO rides(publication_key,host_id,origin_id,destination_id,title,departure_utc,duration_min,return_departure_utc,return_duration_min,meeting_point,return_meeting_point,transport,capacity,estimated_paisa,notes,transport_arranged,planned_trip,cover,cover_mime) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
					d.publicationKey(), hostId, d.originId(), d.destinationId(), d.title(),
					Timestamp.from(d.departure()), d.durationMinutes(),
					d.returnDeparture() == null ? null : Timestamp.from(d.returnDeparture()),
					d.returnDurationMinutes(), d.meetingPoint(), d.returnMeetingPoint(), d.transport(),
					d.capacity(), d.estimatedPaisa(), d.notes(), d.transportArranged(), d.plannedTrip(), cover,
					cover == null ? null : "image/jpeg");
			status(c, id, hostId, "CONFIRMED");
			for (long user : invitees)
				issue(c, id, hostId, user, d.departure());
			return id;
		});
	}

	private static void issue(Connection c, long ride, long host, long recipient, Instant departure)
			throws SQLException {
		boolean today = departure.atZone(DHAKA).toLocalDate().equals(LocalDate.now(DHAKA));
		Instant expiry = today ? Instant.now().plusSeconds(60) : null;
		insert(c, "INSERT INTO ride_invitations(ride_id,sender_id,recipient_id,expires_utc) VALUES(?,?,?,?)", ride,
				host, recipient, expiry == null ? null : Timestamp.from(expiry));
		notifyUser(c, recipient, "RIDE_INVITE", "You have a ride invitation", ride);
	}

	public void invite(long rideId, long hostId, long recipient) {
		transaction(c -> {
			Ride r = ride(c, rideId, true);
			open(r);
			host(r, hostId);
			space(r);
			lockUsers(c, recipient);
			require(recipient != hostId && connected(c, hostId, recipient), "Not a Circle connection");
			require(!"CONFIRMED".equals(participantStatus(c, rideId, recipient)), "Already confirmed");
			try (PreparedStatement p = prepare(c,
					"SELECT 1 FROM ride_invitations WHERE ride_id=? AND recipient_id=? AND status='PENDING' AND (expires_utc IS NULL OR expires_utc>UTC_TIMESTAMP())",
					rideId, recipient); ResultSet q = p.executeQuery()) {
				require(!q.next(), "Invitation already pending");
			}
			issue(c, rideId, hostId, recipient, r.departure());
			return null;
		});
	}

	public void request(long rideId, long user) {
		transaction(c -> {
			Ride r = ride(c, rideId, true);
			open(r);
			require(r.hostId() != user, "Host cannot request own ride");
			space(r);
			lockUsers(c, user);
			require(AuthService.isVerified(c, user), "Admin verification is required to join a ride");
			String old = participantStatus(c, rideId, user);
			require(old == null || old.equals("WITHDRAWN"), "Request is not allowed; ask the host to invite you");
			status(c, rideId, user, "PENDING");
			String rideName=r.plannedTrip()?"trip \""+r.title()+"\"":"instant ride";
			notifyUser(c, r.hostId(), "JOIN_REQUEST", userName(c,user)+" requested to join your "+rideName, rideId);
			return null;
		});
	}

	public void withdraw(long rideId, long user) {
		transaction(c -> {
			Ride r = ride(c, rideId, true);
			open(r);
			lockUsers(c, user);
			require("PENDING".equals(participantStatus(c, rideId, user)), "No pending request");
			status(c, rideId, user, "WITHDRAWN");
			return null;
		});
	}

	public void respondRequest(long rideId, long hostId, long user, boolean approve) {
		transaction(c -> {
			Ride r = ride(c, rideId, true);
			open(r);
			host(r, hostId);
			lockUsers(c, user);
			require("PENDING".equals(participantStatus(c, rideId, user)), "No pending request");
			if (approve) {
				require(AuthService.isVerified(c, user), "Student is not verified");
				space(r);
				checkOverlap(c, user, r);
				status(c, rideId, user, "CONFIRMED");
				fulfill(c, rideId, user);
			} else
				status(c, rideId, user, "DECLINED");
			notifyUser(c, user, "JOIN_" + (approve ? "APPROVED" : "DECLINED"),
					approve ? "Your seat is confirmed" : "Your request was declined", rideId);
			return null;
		});
	}

	public void respondInvitation(long invitationId, long user, boolean accept) {
		transaction(c -> {
			long rideId;
			try (PreparedStatement p = prepare(c, "SELECT ride_id FROM ride_invitations WHERE id=?", invitationId);
					ResultSet q = p.executeQuery()) {
				require(q.next(), "Invitation not found");
				rideId = q.getLong(1);
			}
			Ride r = ride(c, rideId, true);
			lockUsers(c, user);
			try (PreparedStatement p = prepare(c,
					"SELECT recipient_id,status,expires_utc FROM ride_invitations WHERE id=? FOR UPDATE",
					invitationId); ResultSet q = p.executeQuery()) {
				require(q.next() && q.getLong(1) == user && q.getString(2).equals("PENDING"),
						"Invitation unavailable");
				Timestamp expires = q.getTimestamp(3);
				if (expires != null && !expires.toInstant().isAfter(Instant.now())) {
					update(c, "UPDATE ride_invitations SET status='EXPIRED' WHERE id=?", invitationId);
					return null;
				}
			}
			if (accept) {
				require(AuthService.isVerified(c, user), "Admin verification is required to join a ride");
				open(r);
				require(connected(c, r.hostId(), user), "Circle connection ended");
				space(r);
				checkOverlap(c, user, r);
				String prior = participantStatus(c, rideId, user);
				require(!"CONFIRMED".equals(prior), "Already confirmed");
				status(c, rideId, user, "CONFIRMED");
				update(c, "UPDATE ride_invitations SET status='ACCEPTED' WHERE id=?", invitationId);
				fulfill(c, rideId, user);
			} else
				update(c, "UPDATE ride_invitations SET status='DECLINED' WHERE id=?", invitationId);
			notifyUser(c, r.hostId(), "INVITE_RESPONSE", accept ? "Invitation accepted" : "Invitation declined",
					rideId);
			return null;
		});
	}

	public void revokeInvitation(long invitationId, long hostId) {
		transaction(c -> {
			long rideId;
			try (PreparedStatement p = prepare(c, "SELECT ride_id FROM ride_invitations WHERE id=?", invitationId);
					ResultSet q = p.executeQuery()) {
				require(q.next(), "Invitation not found");
				rideId = q.getLong(1);
			}
			Ride r = ride(c, rideId, true);
			host(r, hostId);
			open(r);
			update(c, "UPDATE ride_invitations SET status='REVOKED' WHERE id=? AND status='PENDING'",
					invitationId);
			return null;
		});
	}

	public void leaveOrRemove(long rideId, long actor, long member, String reason) {
		transaction(c -> {
			Ride r = ride(c, rideId, true);
			open(r);
			require(member != r.hostId(), "Host cannot leave; cancel the ride");
			require(actor == member || actor == r.hostId(), "Not authorized");
			lockUsers(c, member);
			require("CONFIRMED".equals(participantStatus(c, rideId, member)), "Not confirmed");
			if (actor != member)
				require(reason != null && !reason.isBlank() && reason.length() <= 300, "Invalid removal reason");
			status(c, rideId, member, actor == member ? "LEFT" : "REMOVED");
			update(c, "UPDATE ride_participants SET contact_opt_in=FALSE WHERE ride_id=? AND user_id=?", rideId,
					member);
			notifyUser(c, actor == member ? r.hostId() : member, "PARTICIPANT_CHANGE",
					actor == member ? "A participant left" : "You were removed: " + reason, rideId);
			notifyMembers(c, rideId, "ROSTER_CHANGED", "Confirmed participants changed", actor);
			return null;
		});
	}

	public void edit(long rideId, long hostId, String notes, String transport, int capacity, long estimatedPaisa,
			String meeting, String returnMeeting, boolean arranged) {
		transaction(c -> {
			Ride r = ride(c, rideId, true);
			open(r);
			host(r, hostId);
			require(capacity >= r.confirmedCount() && capacity <= 12 && capacity >= 2 && estimatedPaisa > 0,
					"Invalid capacity or cost");
			require(transport != null && Set.of("CNG", "CAR", "MICROBUS").contains(transport) && meeting != null
					&& !meeting.isBlank() && meeting.length() <= 160, "Invalid transport or meeting point");
			require(notes == null || notes.length() <= 2000, "Notes are too long");
			require(r.returnDeparture() == null ? returnMeeting == null
					: returnMeeting != null && !returnMeeting.isBlank() && returnMeeting.length() <= 160,
					"Invalid return meeting point");
			update(c,
					"UPDATE rides SET notes=?,transport=?,capacity=?,estimated_paisa=?,meeting_point=?,return_meeting_point=?,transport_arranged=? WHERE id=?",
					notes, transport, capacity, estimatedPaisa, meeting, returnMeeting, arranged, rideId);
			if (!Objects.equals(r.meetingPoint(), meeting)
					|| !Objects.equals(r.returnMeetingPoint(), returnMeeting)
					|| !Objects.equals(r.transport(), transport) || r.estimatedPaisa() != estimatedPaisa
					|| r.capacity() != capacity || r.transportArranged() != arranged
					|| !Objects.equals(r.notes(), notes))
				notifyMembers(c, rideId, "RIDE_CHANGED", "Ride details changed", hostId);
			return null;
		});
	}

	private static void notifyMembers(Connection c, long ride, String kind, String text, long except)
			throws SQLException {
		try (PreparedStatement p = prepare(c,
				"SELECT user_id FROM ride_participants WHERE ride_id=? AND status='CONFIRMED' AND user_id<>?",
				ride, except); ResultSet q = p.executeQuery()) {
			while (q.next())
				notifyUser(c, q.getLong(1), kind, text, ride);
		}
	}

	private static void notifyInterested(Connection c, long ride, String message) throws SQLException {
		try (PreparedStatement p = prepare(c,
				"SELECT user_id FROM ride_participants WHERE ride_id=? AND status='PENDING' UNION SELECT recipient_id FROM ride_invitations WHERE ride_id=? AND status='PENDING'",
				ride, ride); ResultSet q = p.executeQuery()) {
			while (q.next())
				notifyUser(c, q.getLong(1), "RIDE_CANCELLED", message, ride);
		}
	}

	private static void closePending(Connection c, long ride) throws SQLException {
		update(c, "UPDATE ride_participants SET status='CLOSED' WHERE ride_id=? AND status='PENDING'", ride);
		update(c, "UPDATE ride_invitations SET status='CLOSED' WHERE ride_id=? AND status='PENDING'", ride);
	}

	public void start(long rideId, long hostId) {
		transaction(c -> {
			Ride r = ride(c, rideId, true);
			host(r, hostId);
			require(r.status() == RideStatus.OPEN && r.transportArranged() && r.confirmedCount() >= 2,
					"Cannot start ride");
			Instant now = Instant.now();
			require(!now.isBefore(r.departure()) && now.isBefore(r.departure().plusSeconds(1800)),
					"Outside start window");
			update(c, "UPDATE rides SET status='IN_PROGRESS',started_utc=UTC_TIMESTAMP() WHERE id=?", rideId);
			closePending(c, rideId);
			notifyMembers(c, rideId, "RIDE_STARTED", "Journey started", hostId);
			return null;
		});
	}

	public void finish(long rideId, long hostId, Long actualPaisa) {
		transaction(c -> {
			Ride r = ride(c, rideId, true);
			host(r, hostId);
			require(r.status() == RideStatus.IN_PROGRESS, "Ride is not in progress");
			require(actualPaisa == null || actualPaisa >= 0, "Invalid actual cost");
			require(r.outboundFinished() != null, "Finish the outbound leg first");
			require(r.returnDeparture() == null || r.returnFinished() != null, "Finish the return leg first");
			update(c, "UPDATE rides SET status='COMPLETED',actual_paisa=?,finished_utc=UTC_TIMESTAMP() WHERE id=?",
					actualPaisa, rideId);
			notifyMembers(c, rideId, "RIDE_COMPLETED", "Journey completed", hostId);
			return null;
		});
	}

	public void finishOutbound(long rideId, long hostId) {
		transaction(c -> {
			Ride r = ride(c, rideId, true);
			host(r, hostId);
			require(r.status() == RideStatus.IN_PROGRESS && r.outboundFinished() == null,
					"Outbound leg is not in progress");
			update(c, "UPDATE rides SET outbound_finished_utc=UTC_TIMESTAMP() WHERE id=?", rideId);
			notifyMembers(c, rideId, "OUTBOUND_FINISHED", "Outbound leg finished", hostId);
			return null;
		});
	}

	public void finishReturn(long rideId, long hostId) {
		transaction(c -> {
			Ride r = ride(c, rideId, true);
			host(r, hostId);
			require(r.status() == RideStatus.IN_PROGRESS && r.returnDeparture() != null
					&& r.outboundFinished() != null && r.returnFinished() == null,
					"Return leg is not in progress");
			require(!Instant.now().isBefore(r.returnDeparture()), "Return departure has not arrived");
			update(c, "UPDATE rides SET return_finished_utc=UTC_TIMESTAMP() WHERE id=?", rideId);
			notifyMembers(c, rideId, "RETURN_FINISHED", "Return leg finished", hostId);
			return null;
		});
	}

	public void cancel(long rideId, long hostId) {
		transaction(c -> {
			Ride r = ride(c, rideId, true);
			host(r, hostId);
			require(r.status() == RideStatus.OPEN || r.status() == RideStatus.IN_PROGRESS, "Cannot cancel");
			notifyInterested(c, rideId, "Journey cancelled");
			update(c, "UPDATE rides SET status=?,finished_utc=UTC_TIMESTAMP() WHERE id=?",
					r.status() == RideStatus.OPEN ? "CANCELLED" : "INTERRUPTED", rideId);
			closePending(c, rideId);
			notifyMembers(c, rideId, "RIDE_CANCELLED", "Journey cancelled", hostId);
			return null;
		});
	}

	public Ride get(long id) {
		expireUnstarted();
		try (Connection c = Database.open()) {
			return ride(c, id, false);
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	public List<Ride> search(long viewer, boolean today, Long origin, Long destination, String transport,
			boolean circleOnly) {
		return search(viewer,
				new SearchFilter(today, null, null, origin, destination, transport, false, circleOnly, null));
	}

	public record SearchFilter(boolean instant, LocalDate date, LocalTime after, Long origin, Long destination,
			String transport, boolean availableOnly, boolean circleOnly, Long privateTagId) {
	}

	public List<Ride> search(long viewer, SearchFilter filter) {
		LocalDate today = LocalDate.now(DHAKA);
		LocalDate first = filter.instant() ? today : today.plusDays(1);
		LocalDate last = filter.instant() ? today : today.plusDays(30);
		LocalDate date = filter.date() == null && filter.instant() && filter.after() != null ? today
				: filter.date();
		require(date == null || !date.isBefore(first) && !date.isAfter(last),
				"Search date is outside the allowed range");
		Instant from = (date == null ? first : date).atStartOfDay(DHAKA).toInstant();
		Instant to = (date == null ? last.plusDays(1) : date.plusDays(1)).atStartOfDay(DHAKA).toInstant();
		if (filter.after() != null) {
			require(date != null, "Choose a date when filtering by time");
			Instant time = date.atTime(filter.after()).atZone(DHAKA).toInstant();
			if (time.isAfter(from))
				from = time;
		}
		String sql = "SELECT " + FIELDS
				+ " FROM rides r WHERE r.status='OPEN' AND r.departure_utc>=? AND r.departure_utc<? "
				+ "AND r.departure_utc>UTC_TIMESTAMP() AND (? IS NULL OR r.origin_id=?) AND (? IS NULL OR r.destination_id=?) "
				+ "AND (? IS NULL OR r.transport=?) AND (?=FALSE OR (SELECT COUNT(*) FROM ride_participants p WHERE p.ride_id=r.id AND p.status='CONFIRMED')<r.capacity) "
				+ "AND (?=FALSE OR EXISTS(SELECT 1 FROM connections c WHERE c.status='ACCEPTED' AND ((c.user_low=? AND c.user_high=r.host_id) OR (c.user_high=? AND c.user_low=r.host_id)))) "
				+ "AND (? IS NULL OR EXISTS(SELECT 1 FROM connections c JOIN connection_tag_assignments a ON a.connection_id=c.id AND a.owner_id=? AND a.tag_id=? "
				+ "WHERE c.status='ACCEPTED' AND ((c.user_low=? AND c.user_high=r.host_id) OR (c.user_high=? AND c.user_low=r.host_id)))) ORDER BY r.departure_utc";
		List<Ride> out = new ArrayList<>();
		try (Connection c = Database.open();
				PreparedStatement p = prepare(c, sql, Timestamp.from(from), Timestamp.from(to), filter.origin(),
						filter.origin(), filter.destination(), filter.destination(), filter.transport(),
						filter.transport(), filter.availableOnly(), filter.circleOnly(), viewer, viewer,
						filter.privateTagId(), viewer, filter.privateTagId(), viewer, viewer);
				ResultSet q = p.executeQuery()) {
			while (q.next())
				out.add(map(q));
			return out;
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	public List<Ride> journeys(long user) {
		expireUnstarted();
		List<Ride> out = new ArrayList<>();
		try (Connection c = Database.open();
				PreparedStatement p = prepare(c, "SELECT " + FIELDS
						+ " FROM rides r JOIN ride_participants mine ON mine.ride_id=r.id WHERE mine.user_id=? ORDER BY r.departure_utc DESC",
						user);
				ResultSet q = p.executeQuery()) {
			while (q.next())
				out.add(map(q));
			return out;
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	public void contactOptIn(long rideId, long user, boolean optIn) {
		transaction(c -> {
			Ride r = ride(c, rideId, true);
			require(r.status() == RideStatus.OPEN || r.status() == RideStatus.IN_PROGRESS, "Ride closed");
			lockUsers(c, user);
			require("CONFIRMED".equals(participantStatus(c, rideId, user)), "Not a participant");
			update(c, "UPDATE ride_participants SET contact_opt_in=? WHERE ride_id=? AND user_id=?", optIn, rideId,
					user);
			return null;
		});
	}

	public Map<Long, String> visibleContacts(long rideId, long viewer) {
		Map<Long, String> contacts = new LinkedHashMap<>();
		try (Connection c = Database.open();
				PreparedStatement p = prepare(c,
						"SELECT u.id,u.contact FROM rides r JOIN ride_participants me ON me.ride_id=r.id AND me.user_id=? AND me.status='CONFIRMED' JOIN ride_participants p ON p.ride_id=r.id AND p.status='CONFIRMED' AND p.contact_opt_in=TRUE JOIN users u ON u.id=p.user_id WHERE r.id=? AND r.status IN ('OPEN','IN_PROGRESS') AND u.id<>? AND u.contact IS NOT NULL",
						viewer, rideId, viewer);
				ResultSet q = p.executeQuery()) {
			while (q.next())
				contacts.put(q.getLong(1), q.getString(2));
			return contacts;
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Called when listing journeys or notifications; expiry remains a database fact. */
	public void expireUnstarted() {
		transaction(c -> {
			try (PreparedStatement p = prepare(c,
					"SELECT id FROM rides WHERE status='OPEN' AND departure_utc<=UTC_TIMESTAMP() ORDER BY id");
					ResultSet q = p.executeQuery()) {
				List<Long> ids = new ArrayList<>();
				while (q.next())
					ids.add(q.getLong(1));
				for (long id : ids) {
					Ride r = ride(c, id, true);
					if (r.status() == RideStatus.OPEN && !r.departure().isAfter(Instant.now())) {
						closePending(c, id);
						if (r.departure().plusSeconds(1800).isBefore(Instant.now())) {
							update(c, "UPDATE rides SET status='EXPIRED' WHERE id=?", id);
							notifyMembers(c, id, "RIDE_EXPIRED", "Journey expired", -1);
						}
					}
				}
			}
			update(c,
					"UPDATE ride_invitations SET status='EXPIRED' WHERE status='PENDING' AND expires_utc<=UTC_TIMESTAMP()");
			return null;
		});
	}

	public record Participant(long userId, String name, String status, boolean contactOptIn, byte[] photo,
			String studentId,String email,String phone,String department,String intake,String section) {
	}

	public List<Participant> participants(long rideId, long viewer) {
		List<Participant> out = new ArrayList<>();
		try (Connection c = Database.open();
				PreparedStatement p = prepare(c, "SELECT r.host_id FROM rides r WHERE r.id=?", rideId);
				ResultSet q = p.executeQuery()) {
			require(q.next(), "Ride not found");
			long host = q.getLong(1);
			if (viewer != host)
				try (PreparedStatement m = prepare(c,
						"SELECT 1 FROM ride_participants WHERE ride_id=? AND user_id=? AND status='CONFIRMED'",
						rideId, viewer); ResultSet x = m.executeQuery()) {
					require(x.next(), "Not a confirmed participant");
				}
			try (PreparedStatement m = prepare(c,
					"SELECT p.user_id,u.full_name,p.status,p.contact_opt_in,u.profile_photo,u.student_id,u.email,"+
					"CASE WHEN ?=? THEN u.contact ELSE NULL END,s.activation_hash " +
					"FROM ride_participants p JOIN users u ON u.id=p.user_id JOIN student_roster s ON s.student_id=u.student_id " +
					"WHERE p.ride_id=? AND (p.status='CONFIRMED' OR ?=?) ORDER BY p.user_id",
					viewer,host,rideId, viewer, host); ResultSet x = m.executeQuery()) {
				while (x.next()) {
					var details=StudentMetadata.read(x.getString(9),x.getString(7));
					out.add(new Participant(x.getLong(1), x.getString(2), x.getString(3), x.getBoolean(4), x.getBytes(5),
							x.getString(6),x.getString(7),x.getString(8),details.department,details.intake,details.section));
				}
			}
			return out;
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	public record Invitation(long id, long rideId, long recipientId, String status, Instant expires) {
	}

	public List<Invitation> invitations(long user, boolean sent) {
		expireUnstarted();
		List<Invitation> out = new ArrayList<>();
		String column = sent ? "sender_id" : "recipient_id";
		try (Connection c = Database.open();
				PreparedStatement p = prepare(c,
						"SELECT id,ride_id,recipient_id,status,expires_utc FROM ride_invitations WHERE " + column
								+ "=? ORDER BY id DESC",
						user);
				ResultSet q = p.executeQuery()) {
			while (q.next())
				out.add(new Invitation(q.getLong(1), q.getLong(2), q.getLong(3), q.getString(4), utc(q, 5)));
			return out;
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	public void setCover(long rideId, long hostId, byte[] image, String mime) {
		byte[] processed = CoverImages.prepare(image, mime);
		transaction(c -> {
			Ride r = ride(c, rideId, true);
			host(r, hostId);
			open(r);
			require(r.plannedTrip(), "Only Trips have covers");
			update(c, "UPDATE rides SET cover=?,cover_mime=? WHERE id=?", processed,
					processed == null ? null : "image/jpeg", rideId);
			notifyMembers(c, rideId, "RIDE_CHANGED", "Trip cover changed", hostId);
			return null;
		});
	}

	public byte[] cover(long rideId) {
		try (Connection c = Database.open();
				PreparedStatement p = prepare(c, "SELECT cover FROM rides WHERE id=?", rideId);
				ResultSet q = p.executeQuery()) {
			return q.next() ? q.getBytes(1) : null;
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	public Map<Long, Long> completedFareShares(long rideId, long viewer) {
		Ride r = get(rideId);
		require(r.status() == RideStatus.COMPLETED && r.actualPaisa() != null, "Final cost is unknown");
		require(participants(rideId, viewer).stream()
				.anyMatch(p -> p.userId() == viewer && p.status().equals("CONFIRMED")), "Not a participant");
		List<Long> ids = new ArrayList<>();
		try (Connection c = Database.open();
				PreparedStatement p = prepare(c,
						"SELECT user_id FROM ride_participants WHERE ride_id=? AND status='CONFIRMED' ORDER BY user_id",
						rideId);
				ResultSet q = p.executeQuery()) {
			while (q.next())
				ids.add(q.getLong(1));
			return Fares.finalShares(r.actualPaisa(), ids);
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

}
