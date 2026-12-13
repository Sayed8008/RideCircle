# RideCircle

**Share the ride. Split the fare.** RideCircle is a desktop ride-sharing app for BUBT students. It brings short-notice **Instant** rides and scheduled **Trips** into one JavaFX interface, with a MySQL-backed ride and membership system.

![RideCircle Instant ride discovery](docs/screenshots/instant-rides.png)

## Screenshots

| Planned trips | Student sign-in |
| --- | --- |
| ![Trips with route, seats and fare split](docs/screenshots/planned-trips.png) | ![Student sign-in screen](docs/screenshots/sign-in.png) |

| Student registration | Administrator sign-in |
| --- | --- |
| ![Student registration form](docs/screenshots/registration.png) | ![Administrator sign-in screen](docs/screenshots/admin-sign-in.png) |

Screenshots use synthetic demo accounts and rides. The ride lists change with the current date and time.

## What it does

- **Find and host rides:** browse Instant rides or future Trips, filter by route, departure, vehicle, available seats and Circle connections, then publish a ride with a fare and seat count.
- **Manage a journey:** request a seat, review pending requests, invite connections, and manage ride status. The app prevents conflicting journeys and handles competing requests for the last seat in a database transaction.
- **Split fares:** calculate each rider's share in integer paisa and show the resulting cost reduction as people join.
- **Build a Circle:** send and accept connections, organize them with private tags, and use those tags to narrow ride results.
- **Keep riders informed:** receive in-app notifications for requests and invitations. Contact details are shown according to ride membership rules.
- **Verify students:** new BUBT accounts enter an administrator review queue. The admin dashboard can approve or reject requests, search and filter students, preapprove a student, and remove verification.
- **Edit a profile:** update contact details, password, academic details and an optional profile photo.

## Tech stack

| Layer | Technology |
| --- | --- |
| Desktop UI | Java 21, JavaFX 21, CSS |
| Business logic | Core Java services and records |
| Data | MySQL, JDBC prepared statements and transactions |
| Build and tests | Maven, JUnit 5 |

The UI is native JavaFX; it does not embed a browser. Database work runs off the JavaFX application thread.

## Run locally

The supplied scripts target **Linux with a graphical desktop**. Install JDK 21, Maven 3.9, MySQL 8.4, and Python 3. Make sure the MySQL server is running and your MySQL administrator account can create databases and users.

From the project root:

```bash
./scripts/setup-databases.sh
./scripts/run-app.sh
```

The setup script asks for the MySQL administrator password, creates `ridecircle_fresh` and `ridecircle_fresh_test`, loads the schema and starter locations, and writes local database credentials to `.env`. It refuses to run if `.env` or a matching database already exists, so use it only for a fresh installation. `.env` is ignored by Git.

If your MySQL server uses a non-default socket or port, set `RIDECIRCLE_MYSQL_SOCKET` or `RIDECIRCLE_MYSQL_PORT` before running setup. `run-app.sh` loads `.env`, compiles the app, and starts JavaFX. Set `RIDECIRCLE_REDUCED_MOTION=1` before launch if you prefer to disable page fades.

### Try the demo

For a populated workspace, run:

```bash
./scripts/seed-demo-data.sh
./scripts/run-app.sh
```

The seed command asks for a password and creates eight synthetic, verified users (`RC-DEMO-01` to `RC-DEMO-08`) with rides, connections, tags, invitations and requests. Sign in with any of those IDs and the password you entered. The command can be rerun without duplicating its named rides. If the app is already open, reload it to see the new data.

`./scripts/seed-demo-roster.sh` is a smaller alternative that preapproves the eight synthetic roster identities without creating rides or accounts.

To register a new student, use an **11-digit student ID** and a matching address such as `20255103162@cse.bubt.edu.bd` (`eee` and `bba` are also accepted). Enter a name, intake, section and a password of at least eight characters. Registration creates a pending account; an administrator must approve it before the student can join or publish rides.

Choose **Admin sign in** on the student sign-in screen. A fresh local setup creates the demo administrator `admin` with password `admin1234`; its password hash is stored in the ignored `.env` file. Change that local demo password before using the app with real student data.

## Test

```bash
./scripts/verify-backend.sh
```

This runs the JUnit backend suite against the separate `ridecircle_fresh_test` database. It includes fare and image checks plus MySQL integration tests for ride rules and concurrent seat requests. The test script rejects a database URL that does not point to the test database.

## Project map

```text
backend/src/       Models, authentication, ride, Circle, admin and JDBC services
backend/test/      JUnit tests
frontend/src/     JavaFX screens and UI behavior
frontend/assets/  CSS, icons and bundled demo artwork
database/         Database creation, schema and starter data
scripts/          Setup, launch, demo seed and verification commands
docs/screenshots/ Screenshots used in this README
```

Good starting points are [`RideCircleApp.java`](frontend/src/RideCircleApp.java) for the UI, [`RideService.java`](backend/src/RideService.java) for ride rules and transactions, [`Database.java`](backend/src/Database.java) for JDBC access, [`Fares.java`](backend/src/Fares.java) for exact money calculations, and [`schema.sql`](database/schema.sql) for the relational design. The root [`pom.xml`](pom.xml) builds the frontend and backend together.
