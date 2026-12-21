-- Run against a new, empty database. Never run against an existing project database.
CREATE TABLE student_roster (
 student_id VARCHAR(30) PRIMARY KEY, email VARCHAR(160) NOT NULL UNIQUE, full_name VARCHAR(100) NOT NULL,
 activation_hash VARCHAR(255) NOT NULL, activated_at TIMESTAMP NULL
);
CREATE TABLE users (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, student_id VARCHAR(30) NOT NULL UNIQUE, email VARCHAR(160) NOT NULL UNIQUE,
 full_name VARCHAR(100) NOT NULL, password_hash VARCHAR(255) NOT NULL, contact VARCHAR(60), profile_photo MEDIUMBLOB NULL, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY(student_id) REFERENCES student_roster(student_id)
);
CREATE TABLE areas (id BIGINT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(100) NOT NULL UNIQUE);
CREATE TABLE locations (id BIGINT AUTO_INCREMENT PRIMARY KEY, area_id BIGINT NOT NULL, name VARCHAR(120) NOT NULL, UNIQUE(area_id,name), FOREIGN KEY(area_id) REFERENCES areas(id));
CREATE TABLE rides (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, publication_key CHAR(36) NOT NULL UNIQUE, host_id BIGINT NOT NULL, origin_id BIGINT NOT NULL, destination_id BIGINT NOT NULL,
 title VARCHAR(100), planned_trip BOOLEAN NOT NULL DEFAULT FALSE, cover LONGBLOB, cover_mime VARCHAR(20), departure_utc DATETIME NOT NULL, duration_min SMALLINT NOT NULL,
 return_departure_utc DATETIME, return_duration_min SMALLINT, meeting_point VARCHAR(160) NOT NULL, return_meeting_point VARCHAR(160),
 transport ENUM('CNG','CAR','MICROBUS') NOT NULL, capacity TINYINT NOT NULL, estimated_paisa BIGINT NOT NULL, actual_paisa BIGINT,
 notes TEXT, transport_arranged BOOLEAN NOT NULL DEFAULT FALSE, status ENUM('OPEN','IN_PROGRESS','COMPLETED','CANCELLED','INTERRUPTED','EXPIRED') NOT NULL DEFAULT 'OPEN',
 started_utc DATETIME, outbound_finished_utc DATETIME, return_finished_utc DATETIME,
 finished_utc DATETIME, created_utc DATETIME NOT NULL DEFAULT (UTC_TIMESTAMP()),
 CHECK(origin_id<>destination_id), CHECK(duration_min BETWEEN 5 AND 1440), CHECK(return_duration_min IS NULL OR return_duration_min BETWEEN 5 AND 1440),
 CHECK((return_departure_utc IS NULL AND return_duration_min IS NULL AND return_meeting_point IS NULL) OR
 (return_departure_utc IS NOT NULL AND return_duration_min IS NOT NULL AND return_meeting_point IS NOT NULL)),
 CHECK(capacity BETWEEN 2 AND 12), CHECK(estimated_paisa>0), CHECK(actual_paisa IS NULL OR actual_paisa>=0),
 CHECK(return_finished_utc IS NULL OR (return_departure_utc IS NOT NULL AND outbound_finished_utc IS NOT NULL)),
 FOREIGN KEY(host_id) REFERENCES users(id), FOREIGN KEY(origin_id) REFERENCES locations(id), FOREIGN KEY(destination_id) REFERENCES locations(id),
 INDEX(departure_utc,status), INDEX(host_id,status)
);
CREATE TABLE ride_participants (
 ride_id BIGINT NOT NULL, user_id BIGINT NOT NULL, status ENUM('PENDING','CONFIRMED','DECLINED','WITHDRAWN','LEFT','REMOVED','CLOSED') NOT NULL,
 contact_opt_in BOOLEAN NOT NULL DEFAULT FALSE, updated_utc DATETIME NOT NULL DEFAULT (UTC_TIMESTAMP()),
 PRIMARY KEY(ride_id,user_id), FOREIGN KEY(ride_id) REFERENCES rides(id), FOREIGN KEY(user_id) REFERENCES users(id), INDEX(user_id,status)
);
CREATE TABLE connections (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, user_low BIGINT NOT NULL, user_high BIGINT NOT NULL, requested_by BIGINT NOT NULL,
 status ENUM('PENDING','ACCEPTED','DECLINED','CANCELLED') NOT NULL, updated_utc DATETIME NOT NULL DEFAULT (UTC_TIMESTAMP()),
 UNIQUE(user_low,user_high), CHECK(user_low<user_high), FOREIGN KEY(user_low) REFERENCES users(id), FOREIGN KEY(user_high) REFERENCES users(id), FOREIGN KEY(requested_by) REFERENCES users(id)
);
CREATE TABLE connection_tags (id BIGINT AUTO_INCREMENT PRIMARY KEY, owner_id BIGINT NOT NULL, name VARCHAR(40) NOT NULL, UNIQUE(owner_id,name), UNIQUE(id,owner_id), FOREIGN KEY(owner_id) REFERENCES users(id));
CREATE TABLE connection_tag_assignments (
 connection_id BIGINT NOT NULL, owner_id BIGINT NOT NULL, tag_id BIGINT NOT NULL, PRIMARY KEY(connection_id,owner_id,tag_id),
 FOREIGN KEY(connection_id) REFERENCES connections(id) ON DELETE CASCADE, FOREIGN KEY(tag_id,owner_id) REFERENCES connection_tags(id,owner_id)
);
CREATE TABLE ride_invitations (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, ride_id BIGINT NOT NULL, sender_id BIGINT NOT NULL, recipient_id BIGINT NOT NULL,
 status ENUM('PENDING','ACCEPTED','DECLINED','REVOKED','EXPIRED','CLOSED','FULFILLED') NOT NULL DEFAULT 'PENDING',
 issued_utc DATETIME NOT NULL DEFAULT (UTC_TIMESTAMP()), expires_utc DATETIME,
 FOREIGN KEY(ride_id) REFERENCES rides(id), FOREIGN KEY(sender_id) REFERENCES users(id), FOREIGN KEY(recipient_id) REFERENCES users(id), INDEX(recipient_id,status), INDEX(ride_id,recipient_id,status)
);
CREATE TABLE notifications (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT NOT NULL, kind VARCHAR(40) NOT NULL, message VARCHAR(500) NOT NULL,
 ride_id BIGINT, connection_id BIGINT, read_utc DATETIME, created_utc DATETIME NOT NULL DEFAULT (UTC_TIMESTAMP()),
 FOREIGN KEY(user_id) REFERENCES users(id), FOREIGN KEY(ride_id) REFERENCES rides(id), FOREIGN KEY(connection_id) REFERENCES connections(id), INDEX(user_id,created_utc)
);
