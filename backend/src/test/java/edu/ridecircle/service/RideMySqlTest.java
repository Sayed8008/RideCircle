package edu.ridecircle.service;

import edu.ridecircle.dao.Database;
import edu.ridecircle.model.RideDraft;
import org.junit.jupiter.api.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static edu.ridecircle.dao.Database.*;
import static org.junit.jupiter.api.Assertions.*;

/** Run with RIDECIRCLE_DB_URL pointing only to ridecircle_fresh_test after schema.sql. */
class RideMySqlTest {
	private final RideService rides = new RideService();

	@BeforeEach
	void dedicatedDatabase() {
		String url = System.getenv("RIDECIRCLE_DB_URL");
		Assumptions.assumeTrue(url != null && url.contains("ridecircle_fresh_test"),
				"Dedicated MySQL test DB required");
	}

	private long user(String label) {
		return transaction(c -> {
			String key = UUID.randomUUID().toString().substring(0, 20);
			update(c, "INSERT INTO student_roster(student_id,email,full_name,activation_hash) VALUES(?,?,?,?)",
					key, key + "@example.test", label, Passwords.hash("code"));
			return insert(c, "INSERT INTO users(student_id,email,full_name,password_hash) VALUES(?,?,?,?)", key,
					key + "@example.test", label, Passwords.hash("password"));
		});
	}

	private long location(String label) {
		return transaction(c -> {
			long area = insert(c, "INSERT INTO areas(name) VALUES(?)", label + UUID.randomUUID());
			return insert(c, "INSERT INTO locations(area_id,name) VALUES(?,'Stop')", area);
		});
	}

	private void connect(long a, long b) {
		transaction(c -> {
			insert(c, "INSERT INTO connections(user_low,user_high,requested_by,status) VALUES(?,?,?,'ACCEPTED')",
					Math.min(a, b), Math.max(a, b), a);
			return null;
		});
	}

	private RideDraft draft(long from, long to, Instant departure, int capacity) {
		return new RideDraft(UUID.randomUUID().toString(), from, to, "Test trip", departure, 45, null, null,
				"Gate", null, "CNG", capacity, 30000, "", true, true, null, null, List.of());
	}

	private long inviteId(long ride, long recipient) {
		try (Connection c = Database.open();
				PreparedStatement p = prepare(c,
						"SELECT id FROM ride_invitations WHERE ride_id=? AND recipient_id=? ORDER BY id DESC LIMIT 1",
						ride, recipient);
				ResultSet r = p.executeQuery()) {
			assertTrue(r.next());
			return r.getLong(1);
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	private int count(long ride) {
		try (Connection c = Database.open();
				PreparedStatement p = prepare(c,
						"SELECT COUNT(*) FROM ride_participants WHERE ride_id=? AND status='CONFIRMED'", ride);
				ResultSet r = p.executeQuery()) {
			r.next();
			return r.getInt(1);
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	private String invitationStatus(long invitation) {
		try (Connection c = Database.open();
				PreparedStatement p = prepare(c, "SELECT status FROM ride_invitations WHERE id=?", invitation);
				ResultSet r = p.executeQuery()) {
			r.next();
			return r.getString(1);
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	@Test
	void twoUsersCompeteForFinalSeatAndLoserKeepsInvitation() throws Exception {
		long host = user("host"), a = user("a"), b = user("b"), from = location("from"), to = location("to");
		connect(host, a);
		connect(host, b);
		Instant departure = LocalDate.now(ZoneId.of("Asia/Dhaka")).plusDays(2).atTime(14, 0)
				.atZone(ZoneId.of("Asia/Dhaka")).toInstant();
		long ride = rides.publish(host, draft(from, to, departure, 2));
		rides.invite(ride, host, a);
		rides.invite(ride, host, b);
		long ia = inviteId(ride, a), ib = inviteId(ride, b);
		ExecutorService pool = Executors.newFixedThreadPool(2);
		CountDownLatch start = new CountDownLatch(1);
		try {
			Future<Boolean> fa = pool.submit(() -> {
				start.await();
				try {
					rides.respondInvitation(ia, a, true);
					return true;
				} catch (IllegalArgumentException e) {
					return false;
				}
			});
			Future<Boolean> fb = pool.submit(() -> {
				start.await();
				try {
					rides.respondInvitation(ib, b, true);
					return true;
				} catch (IllegalArgumentException e) {
					return false;
				}
			});
			start.countDown();
			assertNotEquals(fa.get(15, TimeUnit.SECONDS), fb.get(15, TimeUnit.SECONDS));
			assertEquals(2, count(ride));
			assertEquals(1, List.of(invitationStatus(ia), invitationStatus(ib)).stream().filter("PENDING"::equals)
					.count());
		} finally {
			pool.shutdownNow();
		}
	}

	@Test
	void sameUserCannotConfirmOverlappingRides() throws Exception {
		long hostA = user("hostA"), hostB = user("hostB"), guest = user("guest"), from = location("from"),
				to = location("to");
		connect(hostA, guest);
		connect(hostB, guest);
		Instant departure = LocalDate.now(ZoneId.of("Asia/Dhaka")).plusDays(3).atTime(14, 0)
				.atZone(ZoneId.of("Asia/Dhaka")).toInstant();
		long a = rides.publish(hostA, draft(from, to, departure, 3)),
				b = rides.publish(hostB, draft(from, to, departure.plusSeconds(900), 3));
		rides.invite(a, hostA, guest);
		rides.invite(b, hostB, guest);
		long ia = inviteId(a, guest), ib = inviteId(b, guest);
		ExecutorService pool = Executors.newFixedThreadPool(2);
		CountDownLatch start = new CountDownLatch(1);
		try {
			Future<Boolean> first = pool.submit(() -> {
				start.await();
				try {
					rides.respondInvitation(ia, guest, true);
					return true;
				} catch (IllegalArgumentException e) {
					return false;
				}
			});
			Future<Boolean> second = pool.submit(() -> {
				start.await();
				try {
					rides.respondInvitation(ib, guest, true);
					return true;
				} catch (IllegalArgumentException e) {
					return false;
				}
			});
			start.countDown();
			assertNotEquals(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
			assertEquals(3, count(a) + count(b));
			assertEquals(1, List.of(invitationStatus(ia), invitationStatus(ib)).stream().filter("PENDING"::equals)
					.count());
		} finally {
			pool.shutdownNow();
		}
	}

	@Test
	void expiredInstantInvitationCannotConfirm() throws Exception {
		long host = user("instantHost"), guest = user("instantGuest"), from = location("instantFrom"),
				to = location("instantTo");
		connect(host, guest);
		Instant departure = LocalDate.now(ZoneId.of("Asia/Dhaka")).atTime(23, 59).atZone(ZoneId.of("Asia/Dhaka"))
				.toInstant();
		Assumptions.assumeTrue(departure.isAfter(Instant.now().plusSeconds(120)), "Too close to midnight");
		RideDraft draft = new RideDraft(UUID.randomUUID().toString(), from, to, null, departure, 45, null, null,
				"Gate", null, "CNG", 2, 30000, "", true, false, null, null, List.of());
		long ride = rides.publish(host, draft);
		rides.invite(ride, host, guest);
		long invitation = inviteId(ride, guest);
		transaction(c -> {
			update(c, "UPDATE ride_invitations SET expires_utc=UTC_TIMESTAMP()-INTERVAL 1 SECOND WHERE id=?",
					invitation);
			return null;
		});
		rides.respondInvitation(invitation, guest, true);
		assertEquals(1, count(ride));
		assertEquals("EXPIRED", invitationStatus(invitation));
	}

	@Test
	void journeyLifecycleContactPrivacyAndFinalSplit() {
		long host = user("lifecycleHost"), guest = user("lifecycleGuest");
		long from = location("lifecycleFrom"), to = location("lifecycleTo");
		long ride = transaction(c -> {
			long id = insert(c,
					"INSERT INTO rides(publication_key,host_id,origin_id,destination_id,departure_utc,duration_min,meeting_point,transport,capacity,estimated_paisa,transport_arranged) VALUES(?,?,?,?,?,45,'Gate','CNG',2,30000,TRUE)",
					UUID.randomUUID().toString(), host, from, to, Timestamp.from(Instant.now().minusSeconds(60)));
			update(c, "INSERT INTO ride_participants(ride_id,user_id,status) VALUES(?,?,'CONFIRMED')", id, host);
			update(c, "INSERT INTO ride_participants(ride_id,user_id,status) VALUES(?,?,'CONFIRMED')", id, guest);
			update(c, "UPDATE users SET contact='01700000000' WHERE id=?", guest);
			return id;
		});
		assertTrue(rides.visibleContacts(ride, host).isEmpty());
		rides.start(ride, host);
		rides.contactOptIn(ride, guest, true);
		assertEquals("01700000000", rides.visibleContacts(ride, host).get(guest));
		assertThrows(IllegalArgumentException.class, () -> rides.finish(ride, host, 10001L));
		rides.finishOutbound(ride, host);
		rides.finish(ride, host, 10001L);
		assertEquals(10001L,
				rides.completedFareShares(ride, host).values().stream().mapToLong(Long::longValue).sum());
		assertTrue(rides.visibleContacts(ride, host).isEmpty());
	}

	@Test
	void rosterCodeIsSingleUseAndPasswordChangesPersist() throws Exception {
		String id = "RC-" + UUID.randomUUID().toString().substring(0, 20);
		String email = id + "@example.test";
		transaction(c -> {
			update(c, "INSERT INTO student_roster(student_id,email,full_name,activation_hash) VALUES(?,?,?,?)", id,
					email, "Verified Student", Passwords.hash("activation-code"));
			return null;
		});
		AuthService auth = new AuthService();
		assertThrows(IllegalArgumentException.class,
				() -> auth.register(id, email, "activation-code", "first-password", "bad-number"));
		var account = auth.register(id, email, "activation-code", "first-password", "+880 1700 000000");
		assertEquals("+880 1700 000000", auth.login(id, "first-password").contact());
		byte[] photo = CoverImages.portrait(java.nio.file.Files.readAllBytes(java.nio.file.Path.of("reference/assets/sample-trip-cover.png")), "image/png");
		auth.savePhoto(account.id(), photo);
		assertArrayEquals(photo, auth.login(id, "first-password").photo());
		auth.savePhoto(account.id(), null);
		assertNull(auth.getUser(account.id()).photo());
		assertEquals(account.id(), auth.login(email, "first-password").id());
		assertThrows(IllegalArgumentException.class,
				() -> auth.register(id, email, "activation-code", "another-password"));
		auth.changePassword(account.id(), "first-password", "second-password");
		assertThrows(IllegalArgumentException.class, () -> auth.login(email, "first-password"));
		assertEquals(account.id(), auth.login(email, "second-password").id());
	}

	@Test
	void circleTagsStayPrivateAndNotificationsPersist() {
		long a = user("circleA"), b = user("circleB");
		CircleService circle = new CircleService();
		NotificationService notifications = new NotificationService();
		long tagA = circle.createTag(a, "Classmates");
		long tagB = circle.createTag(b, "Travel buddies");
		circle.request(a, b, List.of(tagA));
		assertTrue(circle.connectionRequests(b).stream()
				.anyMatch(request -> request.otherId() == a && request.incoming()));
		assertThrows(IllegalArgumentException.class, () -> circle.request(b, a, List.of(tagB)));
		assertTrue(notifications.unreadCount(b) > 0);
		circle.respond(b, a, true, List.of(tagB));
		assertEquals(List.of(b), circle.connections(a, tagA).stream().map(CircleService.Student::id).toList());
		assertTrue(circle.connections(a, tagB).isEmpty());
		notifications.markAllRead(b);
		assertEquals(0, notifications.unreadCount(b));
		circle.cancelOrRemove(a, b);
		assertTrue(circle.connections(a, tagA).isEmpty());
	}

	@Test
	void requestNeedsHostApprovalAndLeavingNeedsNewInvitation() {
		long host = user("requestHost"), guest = user("requestGuest");
		long from = location("requestFrom"), to = location("requestTo");
		Instant departure = LocalDate.now(ZoneId.of("Asia/Dhaka")).plusDays(4).atTime(14, 0)
				.atZone(ZoneId.of("Asia/Dhaka")).toInstant();
		long ride = rides.publish(host, draft(from, to, departure, 2));
		rides.request(ride, guest);
		assertEquals(1, count(ride));
		rides.respondRequest(ride, host, guest, true);
		assertEquals(2, count(ride));
		rides.leaveOrRemove(ride, guest, guest, null);
		assertEquals(1, count(ride));
		assertThrows(IllegalArgumentException.class, () -> rides.request(ride, guest));
		connect(host, guest);
		rides.invite(ride, host, guest);
		rides.respondInvitation(inviteId(ride, guest), guest, true);
		assertEquals(2, count(ride));
	}

}
