# RideCircle

**RideCircle** is a campus instant ride-sharing desktop application built with Java 21 (Swing) and MySQL 8.4. It is organized as a multi-module Maven project with separate `backend/` (models, services, JDBC DAOs), `frontend/` (Java Swing UI), and `database/` (SQL schema, seed data, and DB config) directories.

## Features

- **Role-Based Experience**: Register and sign in as a **Ride Host** or **Ride Finder** with BCrypt password hashing (`jbcrypt`).
- **Predefined Area Matching**: Fixed campus/city area dropdowns backed by the `areas` table (Ashulia, Savar, Mirpur, Farmgate, Dhanmondi, Uttara, Mohammadpur, Gulshan, Banani) for reliable search and route matching.
- **Host Workflow**: Publish ride offers with date/time, vehicle type, available seats, and fare; review incoming booking requests; accept/reject requests; view confirmed passengers; and mark rides as completed.
- **Finder Workflow**: Search available rides by area, request seats, track booking status, cancel bookings (automatically restoring seats), and rate completed rides.
- **Transactional Seat Management**: Seat deductions and cancellations are handled inside database transactions to prevent overbooking.

## Project Structure

```text
RideCircle/
├── assets/                     # Raw logo and icon source files
├── backend/                    # Backend module (ridecircle-backend)
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/ridecircle/
│       │   ├── dao/            # DAO interfaces & JDBC implementations
│       │   ├── db/             # Database connection manager
│       │   ├── model/          # Domain models & enums
│       │   ├── service/        # Auth, Ride, Booking, and Rating services
│       │   └── util/           # Exceptions and password utilities
│       └── test/java/com/ridecircle/ # JUnit 5 backend tests
├── database/                   # SQL schema, seed data, and connection properties
│   ├── data.sql
│   ├── db.properties
│   └── schema.sql
├── frontend/                   # Frontend module (ridecircle-frontend)
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/ridecircle/
│       │   ├── ui/             # Swing frames, screens, components, and theme
│       │   └── RideCircleApplication.java
│       └── resources/images/   # App icon resources
├── docs/
│   └── proposal/               # Project proposal, context, and roadmap documents
├── scripts/
│   └── run-ridecircle.sh       # Helper script to start MySQL (Docker) and launch the app
├── docker-compose.yml          # MySQL 8.4 container configuration (port 3307)
├── mvnw / mvnw.cmd             # Maven Wrapper
└── pom.xml                     # Parent Maven POM
```

## Prerequisites

- **Java 21** (JDK 21+)
- **Docker & Docker Compose** (or a local MySQL 8.4 instance matching `database/db.properties`)

## Getting Started

1. **Start the MySQL database**:
   ```bash
   docker compose up -d
   ```

2. **Build the application**:
   ```bash
   ./mvnw package
   ```
   This compiles both `backend` and `frontend`, runs the JUnit 5 test suite, and packages a runnable shaded JAR at `frontend/target/ridecircle-0.1.0.jar`.

3. **Run RideCircle**:
   ```bash
   ./scripts/run-ridecircle.sh
   ```
   Or run directly via Java / Maven:
   ```bash
   java -jar frontend/target/ridecircle-0.1.0.jar
   # or
   ./mvnw -pl frontend exec:java
   ```

## Running Tests

```bash
./mvnw test
```
