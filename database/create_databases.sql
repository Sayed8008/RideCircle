-- Run as a local MySQL administrator. Names are intentionally separate from any older RideCircle database.
CREATE DATABASE IF NOT EXISTS ridecircle_fresh CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS ridecircle_fresh_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
-- Apply schema.sql to each new empty database; apply seed.sql only to ridecircle_fresh.
