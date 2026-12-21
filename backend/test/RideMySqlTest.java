package backend;

import org.junit.jupiter.api.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static backend.Database.*;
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
			update(c, "INSERT INTO student_roster(student_id,email,full_name,activation_hash,activated_at) VALUES(?,?,?,?,UTC_TIMESTAMP())",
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

	private String newStudentId() {
		return Long.toString(ThreadLocalRandom.current().nextLong(10_000_000_000L,100_000_000_000L));
	}

	@Test
	void registrationRequiresMatchingBubtEmailAndElevenDigitId() {
		String id=newStudentId();
		AuthService auth=new AuthService();
		assertThrows(IllegalArgumentException.class,()->auth.registerStudent("2025510316","Student","2025510316@cse.bubt.edu.bd","password123"));
		assertThrows(IllegalArgumentException.class,()->auth.registerStudent(id,"Student","12345678901@cse.bubt.edu.bd","password123"));
		assertThrows(IllegalArgumentException.class,()->auth.registerStudent(id,"Student",id+"@gmail.com","password123"));
		for(String department:List.of("cse","eee","bba"))
			assertDoesNotThrow(()->AuthService.validateStudentIdentity(id,id+"@"+department+".bubt.edu.bd"));
	}

	@Test
	void registrationWaitsForApprovalBeforePublishing() {
		String id=newStudentId();
		AuthService auth=new AuthService();
		var account=auth.registerStudent(id,"New Student",id+"@cse.bubt.edu.bd","student-pass-123");
		assertEquals("Pending",auth.verificationStatus(account.id()));
		long from=location("approvalFrom"),to=location("approvalTo");
		Instant departure=LocalDate.now(ZoneId.of("Asia/Dhaka")).plusDays(2).atTime(10,0)
				.atZone(ZoneId.of("Asia/Dhaka")).toInstant();
		long host=user("verifiedHost");
		long hosted=rides.publish(host,draft(from,to,departure,3));
		assertThrows(IllegalArgumentException.class,()->rides.request(hosted,account.id()));
		assertThrows(IllegalArgumentException.class,()->rides.publish(account.id(),draft(from,to,departure,3)));
		transaction(c->{update(c,"UPDATE student_roster SET activated_at=UTC_TIMESTAMP() WHERE student_id=?",id);return null;});
		assertEquals("Verified",auth.verificationStatus(account.id()));
		rides.request(hosted,account.id());
		assertTrue(rides.publish(account.id(),draft(from,to,departure,3))>0);
	}

	@Test
	void administratorCanReviewApproveAndRevoke() {
		String id=newStudentId();
		AuthService auth=new AuthService();
		var account=auth.registerStudent(id,"Review Student",id+"@eee.bubt.edu.bd","student-pass-123","51","A");
		AdminService admin=new AdminService("admin",Passwords.hash("admin-test-pass"));
		assertFalse(admin.login("admin","wrong-password"));
		assertThrows(IllegalArgumentException.class,admin::students);
		assertTrue(admin.login("admin","admin-test-pass"));
		assertThrows(IllegalArgumentException.class,()->admin.addVerified("bad-id","Student","bad-id@cse.bubt.edu.bd"));
		var student=admin.students().stream().filter(s->s.studentId().equals(id)).findFirst().orElseThrow();
		assertEquals("Pending",student.state());
		assertEquals("EEE",student.department());
		assertEquals("51",student.intake());
		assertEquals("A",student.section());
		admin.decide(id,false);
		assertEquals("Rejected",auth.verificationStatus(account.id()));
		admin.decide(id,true);
		assertTrue(auth.isVerified(account.id()));
		assertEquals("51",admin.students().stream().filter(s->s.studentId().equals(id)).findFirst().orElseThrow().intake());
		auth.updateAcademicDetails(account.id(),"EEE","52","B");
		assertEquals("52",admin.students().stream().filter(s->s.studentId().equals(id)).findFirst().orElseThrow().intake());
		assertEquals("B",auth.academicDetails(account.id()).section());
		admin.removeVerified(id);
		assertFalse(auth.isVerified(account.id()));
		assertEquals("52",admin.students().stream().filter(s->s.studentId().equals(id)).findFirst().orElseThrow().intake());
		String added=newStudentId();
		admin.addVerified(added,"Preverified Student",added+"@bba.bubt.edu.bd","49","C");
		var preverified=auth.registerStudent(added,"Preverified Student",added+"@bba.bubt.edu.bd","student-pass-123","49","C");
		assertTrue(auth.isVerified(preverified.id()));
		assertEquals("49",auth.academicDetails(preverified.id()).intake());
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
		var guestProfile=rides.participants(ride,host).stream().filter(p->p.userId()==guest).findFirst().orElseThrow();
		assertEquals("01700000000",guestProfile.phone());
		assertNotNull(guestProfile.studentId());
		assertNotNull(guestProfile.email());
		assertNull(rides.participants(ride,guest).stream().filter(p->p.userId()==host).findFirst().orElseThrow().phone());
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
	void registrationNeedsNoCodeAndPasswordChangesPersist() throws Exception {
		String id = newStudentId();
		String email = id + "@cse.bubt.edu.bd";
		AuthService auth = new AuthService();
		var account = auth.registerStudent(id, "Verified Student", email, "first-password");
		assertEquals("Pending", auth.verificationStatus(account.id()));
		auth.updateProfile(account.id(), "Verified Student", "+880 1700 000000");
		assertEquals("+880 1700 000000", auth.login(id, "first-password").contact());
		byte[] photo;
		try(var image=Objects.requireNonNull(getClass().getResourceAsStream("/demo/sample-trip-cover.png"))) {
			photo=CoverImages.portrait(image.readAllBytes(),"image/png");
		}
		auth.savePhoto(account.id(), photo);
		assertArrayEquals(photo, auth.login(id, "first-password").photo());
		auth.savePhoto(account.id(), null);
		assertNull(auth.getUser(account.id()).photo());
		assertEquals(account.id(), auth.login(email, "first-password").id());
		assertThrows(IllegalArgumentException.class,
				() -> auth.registerStudent(id, "Another Student", email, "another-password"));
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
		assertTrue(notifications.inbox(b,0).stream().anyMatch(n->n.kind().equals("CONNECTION_REQUEST")
				&& n.message().contains("circleA") && n.connectionId()!=null));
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
		NotificationService notifications=new NotificationService();
		assertTrue(notifications.inbox(host,0).stream().anyMatch(n->n.kind().equals("JOIN_REQUEST")
				&& n.message().contains("requestGuest") && Objects.equals(n.rideId(),ride)));
		assertEquals(0,notifications.unreadCount(guest));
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
