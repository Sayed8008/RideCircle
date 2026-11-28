-- RideCircle schema — idempotent (safe to re-run)

CREATE TABLE IF NOT EXISTS users (
    user_id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    name            VARCHAR(120) NOT NULL,
    student_id      VARCHAR(20)  NOT NULL UNIQUE,
    email           VARCHAR(120) NOT NULL UNIQUE,
    password_hash   CHAR(60)     NOT NULL,
    role            ENUM('HOST', 'FINDER') NOT NULL,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS areas (
    area_id     INT AUTO_INCREMENT PRIMARY KEY,
    area_name   VARCHAR(50) NOT NULL UNIQUE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS rides (
    ride_id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    host_id             BIGINT NOT NULL,
    pickup_area_id      INT NOT NULL,
    destination_area_id INT NOT NULL,
    vehicle_type        ENUM('SEDAN', 'SCOOTER', 'MICROBUS', 'CNG', 'RICKSHAW') NOT NULL DEFAULT 'SEDAN',
    duration_minutes    INT NOT NULL DEFAULT 30,
    ride_datetime       DATETIME NOT NULL,
    expires_at          DATETIME NOT NULL,
    total_seats         INT NOT NULL,
    available_seats     INT NOT NULL,
    fare                DECIMAL(10,2) NOT NULL,
    status              ENUM('AVAILABLE', 'FULL', 'COMPLETED', 'CANCELLED', 'EXPIRED') NOT NULL DEFAULT 'AVAILABLE',
    created_at          DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (host_id) REFERENCES users(user_id) ON DELETE CASCADE,
    FOREIGN KEY (pickup_area_id) REFERENCES areas(area_id) ON DELETE RESTRICT,
    FOREIGN KEY (destination_area_id) REFERENCES areas(area_id) ON DELETE RESTRICT,
    INDEX idx_rides_status_exp (status, expires_at),
    INDEX idx_rides_pickup (pickup_area_id),
    INDEX idx_rides_dest (destination_area_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS booking_requests (
    request_id      BIGINT AUTO_INCREMENT PRIMARY KEY,
    ride_id         BIGINT NOT NULL,
    finder_id       BIGINT NOT NULL,
    requested_seats INT NOT NULL,
    status          ENUM('PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED', 'EXPIRED') NOT NULL DEFAULT 'PENDING',
    expires_at      DATETIME NOT NULL,
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (ride_id) REFERENCES rides(ride_id) ON DELETE CASCADE,
    FOREIGN KEY (finder_id) REFERENCES users(user_id) ON DELETE CASCADE,
    INDEX idx_booking_ride_status (ride_id, status),
    INDEX idx_booking_finder (finder_id),
    INDEX idx_booking_exp (status, expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS ride_ratings (
    rating_id   BIGINT AUTO_INCREMENT PRIMARY KEY,
    ride_id     BIGINT NOT NULL,
    rater_id    BIGINT NOT NULL,
    ratee_id    BIGINT NOT NULL,
    stars       INT NOT NULL,
    tag         VARCHAR(40),
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_rating_ride_rater (ride_id, rater_id),
    FOREIGN KEY (ride_id) REFERENCES rides(ride_id) ON DELETE CASCADE,
    FOREIGN KEY (rater_id) REFERENCES users(user_id) ON DELETE CASCADE,
    FOREIGN KEY (ratee_id) REFERENCES users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
