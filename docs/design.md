# Event Reservation System

## Objective and scope

Participants reserve one seat per event and receive a confirmation reference. Administrators manage accounts, schedule speakers and events, review registrations and track occupancy. The application is intended for a single local desktop. Dates use the computer's local clock. The report includes past events.

## Use cases

```mermaid
flowchart LR
  P[Participant] --> Register([Create account])
  P --> Login([Sign in and out])
  O[Administrator] --> Login
  O --> Accounts([Maintain accounts and assignments])
  M[Manager] --> Login
  M --> Scope([Manage assigned events and prices])
  M --> Limited([View assigned report and manage bookings])
  P --> Search([Search and filter events])
  O --> Search
  P --> Buy([Choose ticket and confirm])
  P --> Mine([View or cancel own bookings])
  O --> Manage([Manage speakers and events])
  O --> Roster([Search participants and cancel bookings])
  O --> Stats([View occupancy and ticket totals])
```

## Architecture

```mermaid
flowchart TD
  Launcher --> ReservationApp
  ReservationApp --> LoginView
  ReservationApp --> Workspace
  Workspace --> DirectoryViews --> Forms
  Workspace --> ReportView
  Forms --> FxJobs
  LoginView --> FxJobs
  DirectoryViews --> FxJobs
  FxJobs --> ReservationService
  ReservationService --> AccountService
  ReservationService --> ScheduleService
  ReservationService --> BookingService
  ScheduleService --> AttendanceReport
  BookingService --> Event
  BookingService --> BookingConfirmed
  AccountService --> AccountRepository
  SqliteRepository -. implements .-> AccountRepository
  ScheduleService --> ScheduleRepository
  SqliteRepository -. implements .-> ScheduleRepository
  BookingService --> BookingRepository
  SqliteRepository -. implements .-> BookingRepository
  SqliteRepository --> DemoData
  SqliteRepository --> Passwords
  SqliteRepository --> JDBC --> DB[(SQLite)]
```

ReservationApp opens the connection in init on the launcher thread and injects the repository into the service. Forms collect input. The service enforces permissions and timing. The repository translates rows into domain objects and parameterizes SQL. Initial schema creation and demo data share a transaction.

## Class diagram

```mermaid
classDiagram
  class Event {
    <<abstract>>
    +Details data
    +Kind kind
    price(Ticket) int
    available() int
    studentPercent() int
    recommendedArrival() LocalDateTime
    occupancyPercent() int
  }
  Event <|-- Workshop
  Event <|-- Lecture
  Event <|-- Concert
  Event *-- Details
  Details --> Speaker
  Booking --> User
  Booking --> Event
  Booking --> Ticket
  class AccountRepository {
    <<interface>>
    authenticate()
    accounts()
    changePassword()
  }
  AccountRepository <|.. SqliteRepository
  AccountService --> AccountRepository
  class ScheduleRepository {
    <<interface>>
    events()
    speakers()
    save()
  }
  ScheduleRepository <|.. SqliteRepository
  ScheduleService --> ScheduleRepository
  class BookingRepository {
    <<interface>>
    bookings()
    reserve()
    cancel()
  }
  BookingRepository <|.. SqliteRepository
  BookingService --> BookingRepository
  ReservationService *-- AccountService
  ReservationService *-- ScheduleService
  ReservationService *-- BookingService
  ScheduleService --> AccountService
  BookingService --> AccountService
  BookingService --> BookingConfirmed
  ScheduleService --> AttendanceReport
  AccountService --> User
  ReservationApp --> ReservationService
  Forms --> ReservationService
```

## Entity relationships

```mermaid
erDiagram
  users ||--o{ bookings : makes
  speakers ||--o{ events : presents
  events ||--o{ bookings : receives
  ticket_types ||--o{ bookings : categorizes
  users {
    int id PK
    text name
    text email UK
    text password_hash
    int organizer
    text login UK
    text scope
  }
  speakers {
    int id PK
    text name UK
  }
  events {
    int id PK
    text title
    text venue
    text kind
    text start
    int minutes
    int speaker_id FK
    int capacity
    int cents
  }
  bookings {
    int id PK
    int participant FK
    int event_id FK
    text ticket FK
    int price
  }
  ticket_types {
    text name PK
  }
```

Each event has one speaker or performing group. ScheduleService checks each proposed interval against the schedule. Version 4 adds minutes and insert/update triggers. An event may start exactly when another ends. A unique event and participant pair prevents duplicate reservations. SQLite triggers reject full events and capacity reductions below confirmed attendance. Cancellation deletes the booking. Its reference cannot be reused because the booking ID increments monotonically.

The organizer flag marks the administrator. Manager accounts have a scope equal to one of the three event kinds. Participants have neither administrator access nor an assignment. The service and booking query enforce these distinctions. The administrator manages users through AccountService.manageAccount. The login column stores a normalized first name with an optional numeric suffix or stays null for legacy email logins.

## Pricing decisions

| Event | Maximum seats | Student discount |
|---|---:|---:|
| Workshop | 30 | 20% |
| Lecture | 300 | 50% |
| Concert | 2,000 | 10% |

These are application defaults chosen for the demonstration. Administrators and assigned managers set the actual capacity within the limit and a standard price of €0 to €10,000. Integer cents avoid floating-point rounding. Student rates round to the nearest cent, with half cents rounded up. A booking stores the agreed amount, so editing the standard price leaves earlier tickets unchanged.

Arrival guidance is optional. Workshops recommend arriving ten minutes before the start. Lectures use the start time. Concerts allow fifteen minutes for admission up to 300 seats and thirty above that threshold. The booking cutoff remains the scheduled start.

## Method guide

| Class and methods | Purpose |
|---|---|
| Launcher.main, ReservationApp.init, start, stop | Launch JavaFX, open the user database and close the connection on exit. |
| Workspace.navigate, TableViews.list, ReportView.render | Select role-specific screens, filter records and display the authorized attendance report. |
| FxJobs.submit, stop | Run JDBC and password work serially, return results through JavaFX Task handlers and queue connection closure after pending work. |
| Event.Details.end, overlaps | Calculate local finishing time and compare intervals across midnight. |
| Forms.form, account, speaker, event, reserve | Build modal editors, keep invalid input visible for correction and display confirmation after a successful insert. |
| AccountService.setup, login, logout, register, changePassword | Create the first administrator, authenticate, end a session, register participants and replace a verified password. |
| AccountService.signedIn, requireAdmin, ScheduleService.requireManaged, Event.requireUpcoming | Guard access and reject bookings or cancellations after the start. |
| Event.Kind.create, Event.price, studentPercent, available | Construct the appropriate subtype, dispatch student pricing and derive remaining seats. |
| BookingService.reserve, cancel | Confirm only a successful insert. Recheck ownership and time before cancellation. |
| Forms.showConfirmation | Handle the immutable BookingConfirmed result in the initiating JavaFX window. |
| ScheduleService.report, Event.occupancyPercent | Restrict reports to staff, calculate percentages and supply AttendanceReport with the visible events. |
| Event.recommendedArrival | Dispatch workshop preparation, lecture start or concert entry advice. |
| SqliteRepository.migrate, createSchema, seed | Upgrade the database by version and create the initial schema, accounts and sample events. |
| SqliteRepository.events, bookings, speakers | Aggregate attendance and ticket value, scope booking visibility and retrieve the speaker directory. |
| SqliteRepository.save, delete, reserve, cancel | Persist edits, enforce foreign keys and store or release reservations. |
| Passwords.encode, matches | Generate a random salt and compare PBKDF2-HMAC-SHA256 hashes. |
| DemoData.populate | Insert extra attendees and sessions once, then use the same pricing logic as ordinary reservations. |
| Dialogs.create, message, style | Apply window modality, consistent buttons and styling with a fallback if CSS is missing. |

## Test coverage

The full run contains 21 ReservationTest cases and a ScreenTest walkthrough. ReservationTest exercises pricing and limits, invalid credentials, role checks, speaker and event changes, duplicate and stale reservations, restricted deletion, reopening the database, cancellation and report totals. Additional tests cover version 3 upgrades, overlap boundaries, changed manager access, password changes, duplicate logins and first-run isolation. ScreenTest signs in with all three roles, confirms a student ticket through a modal dialog, visits the roster and report, and saves an event. Additional checks cover rollback after a forced SQLite error, one-time seeding, stale ticket offers, past dates, filter updates and price changes. The [illustrated manual](ERSystem.pdf#page=11) shows the same workflow.
