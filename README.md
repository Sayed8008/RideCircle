# RideCircle

RideCircle is a native JavaFX 21 campus ride-sharing application backed by Java 21, JDBC and MySQL. It uses the same ride engine for Instant rides and future Trips.

## Setup and run

1. Use JDK 21, a graphical desktop, Maven 3.9 and MySQL 8.4. `scripts/setup-databases.sh` creates the separate `ridecircle_fresh` and `ridecircle_fresh_test` databases and writes ignored local credentials to `.env`. Run it only against empty new databases.
2. Run `./scripts/seed-demo-roster.sh` once against the demo database. It prints eight synthetic roster IDs and one-time activation codes. Register at least two of those students in the app. The roster emails are `student1@example.test` through `student8@example.test`.
3. Start the graphical app with `./scripts/run-app.sh`. It loads `.env` and compiles the source before launching JavaFX. Set `RIDECIRCLE_REDUCED_MOTION=1` to disable page fades.
4. Run `./scripts/verify-backend.sh` for the MySQL integration suite. It points the tests to `ridecircle_fresh_test`.

For the approved demo layout, run `./scripts/seed-demo-data.sh` once after registering `RC-DEMO-01`. Enter that account's password at the prompt. The command creates synthetic companion accounts, Circle tags, rides, invitations and requests through the normal services. It can be rerun without duplicating the named rides. Reload the app afterward.

The first sign-in uses the registration form: enter a student ID, matching student email and phone, then provide the single-use activation code and a password of at least eight characters. The same student ID or email and password then work on the sign-in form. Use separate accounts to demonstrate invitations, Circle requests and host approval.

## Project layout

- `frontend/`: JavaFX screens, visual styles and bundled UI assets.
- `backend/`: models, services, JDBC access and backend tests.
- `database/`: database creation, schema and seed SQL.
- `scripts/`: setup, run, seed and verification commands.
- `reference/assets/`: SVG icons and the sample trip cover.
- `docs/`: project notes and verification records.

The root `pom.xml` builds both Java source folders as one application. Run all scripts from the project root.

## Code guide

- `frontend/src/main/java/edu/ridecircle/ui/RideCircleApp.java`: native screens, events and background database executor.
- `frontend/src/main/java/edu/ridecircle/ui/Art.java` and `frontend/src/main/resources/ui/ridecircle.css`: supplied icon paths and shared visual styles.
- `backend/src/main/java/edu/ridecircle/model`: records and the ride status enum.
- `backend/src/main/java/edu/ridecircle/service/RideService.java`: validation, SQL transactions, locking, ride lifecycle, membership and contact privacy.
- `backend/src/main/java/edu/ridecircle/service/CircleService.java`: mutual connections and private tags.
- `backend/src/main/java/edu/ridecircle/service/Fares.java`: exact paisa calculations and final split.
- `backend/src/main/java/edu/ridecircle/dao/Database.java`: JDBC connections, prepared statements, transactions and rollback.
- `database`: schema and synthetic seed data.

The application uses the HTML and screenshots only as visual references. It does not embed a browser or store ride data in the UI.

## Profile photos

Profile accepts JPG and PNG images up to 5 MiB and 16 megapixels. The app saves a square JPEG up to 384 pixels wide and displays it in Profile and the signed-in account header.

Fresh installations include the photo column. For an older database or restored backup missing that column, run `ALTER TABLE users ADD COLUMN profile_photo MEDIUMBLOB NULL;` once in each affected schema before signing in.
