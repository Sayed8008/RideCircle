# Project Proposal

## RideCircle: A Web-Based Campus Ride-Sharing System

**Course:** Advanced Programming Lab  
**Language & Stack:** Java (Web Backend), HTML/CSS/JavaScript (Frontend), SQL (Database)  
**Project Type:** Object-Oriented, Web-Based Application with Relational SQL Database

### Submitted By

| Name | Student ID |
|---|---:|
| Md. Muztahid Hossain Abir | 20255103177 |
| Md. Abu Sayed | 20255103162 |
| MD. Himel Reja | 20255103164 |

### Supervised By

**Shaila Shaznin**  
Lecturer, Department of Computer Science and Engineering

---

## 1. Introduction

Students frequently travel between campus and common residential or transit areas. Although many students may travel on similar routes at similar times, arranging a shared ride is often inconvenient because available rides, seat availability, and booking confirmation are communicated informally.

RideCircle is a web-based Java application backed by a relational SQL database designed to organize this process. Through a browser interface, a student acting as a **Ride Host** can publish a ride offer and another student acting as a **Ride Finder** can search for a suitable ride and request seats. The host decides whether to accept or reject each request. When a request is accepted, the system automatically updates the remaining seats in the SQL database.

## 2. Problem Statement

Without a structured system, students must depend on scattered messages or personal communication to find shared rides. This creates several problems:

- Students cannot easily find rides by their intended area.
- Hosts may receive more requests than their available seats.
- Seat counts can become inaccurate when requests are accepted or cancelled.
- There is no persistent, centralized record of pending, accepted, rejected, or cancelled bookings.

RideCircle addresses these issues by providing a web platform with organized ride offers, area-based search, booking requests, and transactional SQL-backed seat management.

## 3. Objectives

The objectives of this project are to:

- Develop a Java web-based application using object-oriented programming principles and a layered architecture.
- Store and manage users, areas, rides, and booking requests persistently in a relational SQL database.
- Allow Ride Hosts to create and manage ride offers through an intuitive web dashboard.
- Allow Ride Finders to search rides by predefined areas and request seats.
- Maintain accurate seat availability using database transactions for accepted and cancelled bookings.
- Provide separate role-based web dashboards for Ride Hosts and Ride Finders.

## 4. Proposed Features

### Ride Host Features

- Create a ride offer with pickup area, destination area, date, time, number of seats, and fare.
- Select pickup and destination from a fixed dropdown list of areas instead of entering arbitrary text.
- View personal ride offers and incoming booking requests in real time.
- Accept or reject pending booking requests.
- View confirmed passengers.
- Mark a ride as completed.

### Ride Finder Features

- Search available rides by area via the web interface.
- View details of matching rides.
- Request one or more seats in a selected ride.
- View the status of submitted booking requests.
- Cancel an accepted booking when needed.
- View completed ride history.

## 5. Seat-Management Workflow

The application will ensure that seats are updated only after the host makes a decision, using atomic SQL updates to prevent overbooking.

1. A host creates a ride with a specified number of available seats.
2. A finder requests one or more seats; the request status is stored as `PENDING`.
3. The available-seat count remains unchanged while the request is pending.
4. If the host accepts the request, the requested seats are deducted from available seats in the database.
5. If the host rejects the request, the available-seat count remains unchanged.
6. If a finder cancels an accepted booking, the cancelled seats are returned to the ride.
7. When no seats remain, the ride status becomes `FULL`.

For example, if a host offers 3 seats and accepts a request for 1 seat, the available-seat count changes from 3 to 2.

## 6. Predefined Area List

To make searching reliable and prevent spelling inconsistencies, all areas will be stored in the SQL `areas` table and selected from a fixed dropdown list. The initial list will include:

- Ashulia
- Savar
- Mirpur
- Farmgate
- Dhanmondi
- Uttara
- Mohammadpur
- Gulshan
- Banani

## 7. Proposed Object-Oriented & Database Design

### Object-Oriented Classes

The backend will use the following core classes:

| Class | Responsibility |
|---|---|
| `User` | Holds common user information and authentication details. |
| `RideHost` | Creates rides and manages incoming booking requests. |
| `RideFinder` | Searches rides and submits booking requests. |
| `Ride` | Stores ride route, schedule, fare, seats, and ride status. |
| `BookingRequest` | Stores a finder's seat request and its status. |
| `Area` | Represents the fixed selectable area list. |
| `RideService` | Handles ride search, creation, and transactional seat updates. |
| `UserService` | Manages user registration, login, and role-based operations. |
| `DatabaseManager` / DAO | Executes SQL queries and manages database connections (JDBC/JPA). |
| `WebController` | Handles HTTP requests/REST endpoints and serves the web UI. |

The system will demonstrate encapsulation through private fields and controlled access methods, inheritance through role-specific user classes, polymorphism through common user behavior, and composition through the relationship between rides and booking requests.

### Relational SQL Database Schema

| Table | Key Columns |
|---|---|
| `users` | `user_id` (PK), `name`, `student_id`, `email`, `password_hash`, `role` |
| `areas` | `area_id` (PK), `area_name` (UNIQUE) |
| `rides` | `ride_id` (PK), `host_id` (FK), `pickup_area_id` (FK), `destination_area_id` (FK), `ride_datetime`, `total_seats`, `available_seats`, `fare`, `status` |
| `booking_requests` | `request_id` (PK), `ride_id` (FK), `finder_id` (FK), `requested_seats`, `status`, `created_at` |

## 8. Expected Output

The final system will provide a responsive web interface where users can:

- Register, log in, and access role-specific dashboards (Ride Host / Ride Finder).
- Create and find campus ride offers.
- Request, accept, reject, and cancel seat bookings.
- Search rides by a predefined area dropdown.
- Track accurate, persistent seat availability and booking statuses stored in SQL.
- Review active and completed ride information.

## 9. Tools and Technologies

- **Backend:** Java, Object-Oriented Programming principles, Web Framework / Servlets & REST API (e.g., Spring Boot)
- **Frontend:** HTML5, CSS3, JavaScript
- **Database:** Relational SQL Database (MySQL / PostgreSQL) with JDBC / JPA
- **Architecture:** Layered OOP / MVC Design

## 10. Conclusion

RideCircle is a practical campus-focused ride-sharing web system that applies the core concepts of advanced Java programming and relational database management in a realistic setting. The project will provide a structured, persistent solution for ride coordination while demonstrating object-oriented design, role-based web interaction, data validation, status management, and SQL database integration.
