-- Seed areas (campus & detailed Mirpur / Dhaka locations)
INSERT IGNORE INTO areas (area_name) VALUES
    ('BUBT Campus'),
    ('Mirpur-1'), ('Mirpur-2'), ('Mirpur-10'), ('Mirpur-11'), ('Mirpur-12'),
    ('Kazipara'), ('Shewrapara'), ('Pallabi'),
    ('Ashulia'), ('Savar'), ('Mirpur'), ('Farmgate'),
    ('Dhanmondi'), ('Uttara'), ('Mohammadpur'), ('Gulshan'), ('Banani');

-- Demo & student profiles (password: demo123)
INSERT IGNORE INTO users (name, student_id, email, password_hash, role) VALUES
    ('Sayed',    '20255103101', 'sayed@demo.bd',    '$2a$10$s6rzi.hfAVL87N6J5oj92uYySg4DkkSrvT4n4MuhEtaJy7XsCLjm2', 'HOST'),
    ('Shaharia', '20255103102', 'shaharia@demo.bd', '$2a$10$s6rzi.hfAVL87N6J5oj92uYySg4DkkSrvT4n4MuhEtaJy7XsCLjm2', 'FINDER'),
    ('Biplob',   '20255103103', 'biplob@demo.bd',   '$2a$10$s6rzi.hfAVL87N6J5oj92uYySg4DkkSrvT4n4MuhEtaJy7XsCLjm2', 'HOST'),
    ('Abir',     '20255103104', 'abir@demo.bd',     '$2a$10$s6rzi.hfAVL87N6J5oj92uYySg4DkkSrvT4n4MuhEtaJy7XsCLjm2', 'FINDER'),
    ('Inteshar', '20255103105', 'inteshar@demo.bd', '$2a$10$s6rzi.hfAVL87N6J5oj92uYySg4DkkSrvT4n4MuhEtaJy7XsCLjm2', 'HOST'),
    ('Mehedi',   '20255103106', 'mehedi@demo.bd',   '$2a$10$s6rzi.hfAVL87N6J5oj92uYySg4DkkSrvT4n4MuhEtaJy7XsCLjm2', 'FINDER'),
    ('Fahad',    '20255103107', 'fahad@demo.bd',    '$2a$10$s6rzi.hfAVL87N6J5oj92uYySg4DkkSrvT4n4MuhEtaJy7XsCLjm2', 'HOST'),
    ('Demo Host 1',   '20255103177', 'host1@demo.bd',   '$2a$10$s6rzi.hfAVL87N6J5oj92uYySg4DkkSrvT4n4MuhEtaJy7XsCLjm2', 'HOST'),
    ('Demo Finder 1', '20255103164', 'finder1@demo.bd', '$2a$10$s6rzi.hfAVL87N6J5oj92uYySg4DkkSrvT4n4MuhEtaJy7XsCLjm2', 'FINDER');

-- Sample live instant rides (inserted only when rides table is empty)
INSERT INTO rides (host_id, pickup_area_id, destination_area_id, vehicle_type, duration_minutes, ride_datetime, expires_at, total_seats, available_seats, fare, status)
SELECT h.user_id, p.area_id, d.area_id, 'SEDAN', 25, NOW(), DATE_ADD(NOW(), INTERVAL 25 MINUTE), 3, 3, 120.00, 'AVAILABLE'
  FROM users h, areas p, areas d
 WHERE h.email = 'sayed@demo.bd' AND p.area_name = 'BUBT Campus' AND d.area_name = 'Mirpur-10'
   AND NOT EXISTS (SELECT 1 FROM rides);

INSERT INTO rides (host_id, pickup_area_id, destination_area_id, vehicle_type, duration_minutes, ride_datetime, expires_at, total_seats, available_seats, fare, status)
SELECT h.user_id, p.area_id, d.area_id, 'CNG', 18, NOW(), DATE_ADD(NOW(), INTERVAL 18 MINUTE), 3, 2, 70.00, 'AVAILABLE'
  FROM users h, areas p, areas d
 WHERE h.email = 'biplob@demo.bd' AND p.area_name = 'Mirpur-2' AND d.area_name = 'Farmgate'
   AND (SELECT COUNT(*) FROM rides) = 1;

INSERT INTO rides (host_id, pickup_area_id, destination_area_id, vehicle_type, duration_minutes, ride_datetime, expires_at, total_seats, available_seats, fare, status)
SELECT h.user_id, p.area_id, d.area_id, 'SCOOTER', 12, NOW(), DATE_ADD(NOW(), INTERVAL 12 MINUTE), 1, 1, 60.00, 'AVAILABLE'
  FROM users h, areas p, areas d
 WHERE h.email = 'inteshar@demo.bd' AND p.area_name = 'Mirpur-12' AND d.area_name = 'Uttara'
   AND (SELECT COUNT(*) FROM rides) = 2;

INSERT INTO rides (host_id, pickup_area_id, destination_area_id, vehicle_type, duration_minutes, ride_datetime, expires_at, total_seats, available_seats, fare, status)
SELECT h.user_id, p.area_id, d.area_id, 'RICKSHAW', 20, NOW(), DATE_ADD(NOW(), INTERVAL 20 MINUTE), 2, 2, 35.00, 'AVAILABLE'
  FROM users h, areas p, areas d
 WHERE h.email = 'fahad@demo.bd' AND p.area_name = 'BUBT Campus' AND d.area_name = 'Mirpur-1'
   AND (SELECT COUNT(*) FROM rides) = 3;

INSERT INTO rides (host_id, pickup_area_id, destination_area_id, vehicle_type, duration_minutes, ride_datetime, expires_at, total_seats, available_seats, fare, status)
SELECT h.user_id, p.area_id, d.area_id, 'MICROBUS', 45, NOW(), DATE_ADD(NOW(), INTERVAL 45 MINUTE), 6, 4, 150.00, 'AVAILABLE'
  FROM users h, areas p, areas d
 WHERE h.email = 'host1@demo.bd' AND p.area_name = 'Kazipara' AND d.area_name = 'Dhanmondi'
   AND (SELECT COUNT(*) FROM rides) = 4;

-- Sample completed ride & ratings for Profile History
INSERT INTO rides (host_id, pickup_area_id, destination_area_id, vehicle_type, duration_minutes, ride_datetime, expires_at, total_seats, available_seats, fare, status)
SELECT h.user_id, p.area_id, d.area_id, 'SEDAN', 30, DATE_SUB(NOW(), INTERVAL 2 DAY), DATE_SUB(NOW(), INTERVAL 2 DAY), 3, 2, 100.00, 'COMPLETED'
  FROM users h, areas p, areas d
 WHERE h.email = 'sayed@demo.bd' AND p.area_name = 'BUBT Campus' AND d.area_name = 'Shewrapara'
   AND (SELECT COUNT(*) FROM rides) = 5;

INSERT IGNORE INTO ride_ratings (ride_id, rater_id, ratee_id, stars, tag)
SELECT r.ride_id, f.user_id, h.user_id, 5, 'Punctual'
  FROM rides r, users f, users h
 WHERE r.status = 'COMPLETED' AND f.email = 'shaharia@demo.bd' AND h.email = 'sayed@demo.bd'
   AND NOT EXISTS (SELECT 1 FROM ride_ratings);
