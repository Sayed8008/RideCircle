# RideCircle — Project Context

## Purpose

RideCircle is a web-based Java OOP project with a relational SQL database for campus ride sharing. It helps students coordinate rides between predefined areas through a browser interface. A **Ride Host** publishes a ride; a **Ride Finder** searches for rides and requests seat(s).

## Roles

### Ride Host

- Creates ride offers via a web form.
- Selects pickup and destination areas from a predefined dropdown list (no free-text area entry).
- Sets date, time, total available seats, and fare.
- Views incoming booking requests on the host dashboard.
- Accepts or rejects booking requests.
- Views confirmed passengers.
- Marks rides as completed.

### Ride Finder

- Searches available rides by area.
- Selects a ride and requests one or more seats.
- Views booking-request status on the finder dashboard.
- Cancels a booking.
- Views completed booking history.

## Web Pages & Navigation

### Authentication & Role Selection

1. Login / Register (with role selection: Ride Host or Ride Finder)
2. Role-based Dashboard redirect

### Ride Host Dashboard

1. Create a ride offer
2. View my ride offers
3. View pending booking requests
4. Accept a booking request
5. Reject a booking request
6. View confirmed passengers
7. Complete a ride
8. Logout

### Ride Finder Dashboard

1. Search available rides
2. View ride details
3. Request seat(s)
4. View my booking requests
5. Cancel a booking
6. View completed ride history
7. Logout

## Area Selection and Search

Areas are chosen from a fixed list stored in the SQL `areas` table and rendered as dropdowns in the web UI. Hosts choose both pickup and destination from the list; finders search using an area from the same list. This prevents spelling variations and makes matching reliable.

Initial area list:

1. Ashulia
2. Savar
3. Mirpur
4. Farmgate
5. Dhanmondi
6. Uttara
7. Mohammadpur
8. Gulshan
9. Banani

## Seat and Booking Rules

- A ride begins with the number of seats specified by the host, e.g. `available_seats = 3`.
- When a finder requests seats, the booking remains `PENDING`; the available-seat count does not change.
- When the host accepts a request, subtract the requested seats from the ride's available seats inside a database transaction.
- Example: a ride has 3 available seats; a finder requests 1 seat; once accepted, the ride has 2 available seats.
- A request cannot be accepted if it asks for more seats than are available.
- If a finder cancels an already accepted booking, restore the cancelled number of seats.
- When available seats reach 0, the ride becomes `FULL` and should not accept additional requests.

## SQL Database Schema (Core Tables)

### `users`

- `user_id` (PK)
- `name`
- `student_id`
- `email`
- `password_hash`
- `role` (`HOST` / `FINDER`)

### `areas`

- `area_id` (PK)
- `area_name` (UNIQUE)

### `rides`

- `ride_id` (PK)
- `host_id` (FK -> `users.user_id`)
- `pickup_area_id` (FK -> `areas.area_id`)
- `destination_area_id` (FK -> `areas.area_id`)
- `ride_datetime`
- `total_seats`
- `available_seats`
- `fare`
- `status` (`AVAILABLE`, `FULL`, `COMPLETED`, `CANCELLED`)

### `booking_requests`

- `request_id` (PK)
- `ride_id` (FK -> `rides.ride_id`)
- `finder_id` (FK -> `users.user_id`)
- `requested_seats`
- `status` (`PENDING`, `ACCEPTED`, `REJECTED`, `CANCELLED`)
- `created_at`

## Planned OOP & Layered Architecture

Potential main classes/components:

- `User`
- `RideHost`
- `RideFinder`
- `Ride`
- `BookingRequest`
- `Area`
- `RideService`
- `UserService`
- `DatabaseManager` / DAO Repositories (JDBC / JPA)
- `WebController` (REST API / Servlets serving the HTML/CSS/JS frontend)

`RideHost` and `RideFinder` can extend `User`. `Area` is a fixed selectable list backed by the `areas` table. Data persistence is handled via a relational SQL database (e.g., MySQL or PostgreSQL).
