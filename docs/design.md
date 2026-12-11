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
  ReservationApp --> Forms
  Forms --> ReservationService
  ReservationApp --> ReservationService
  ReservationService --> Event
  ReservationService --> Repository
  SqliteRepository -. implements .-> Repository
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
  }
  Event <|-- Workshop
  Event <|-- Lecture
  Event <|-- Concert
  Event *-- Details
  Details --> Speaker
  Booking --> User
  Booking --> Event
  Booking --> Ticket
  class Repository {
    <<interface>>
    authenticate()
    events()
    speakers()
    bookings()
    reserve()
    cancel()
    save()
    delete()
  }
  Repository <|.. SqliteRepository
  ReservationService --> Repository
  ReservationService --> User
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

Each event has one speaker or performing group. A venue and a speaker can each appear only once at a given start time. The schema does not model durations. A unique event and participant pair prevents duplicate reservations. SQLite triggers reject full events and capacity reductions below confirmed attendance. Cancellation deletes the booking. Its reference cannot be reused because the booking ID increments monotonically.

The organizer flag marks the administrator. Manager accounts have a scope equal to one of the three event kinds. Participants have neither administrator access nor an assignment. The service and booking query enforce these distinctions. The administrator manages users through ReservationService.manageAccount. The login column stores a normalized first name or stays null for legacy email logins.

## Pricing decisions

| Event | Maximum seats | Student discount |
|---|---:|---:|
| Workshop | 30 | 20% |
| Lecture | 300 | 50% |
| Concert | 2,000 | 10% |

These are application defaults chosen for the demonstration. Administrators and assigned managers set the actual capacity within the limit and a standard price of €0 to €10,000. Integer cents avoid floating-point rounding. Student rates round to the nearest cent, with half cents rounded up. A booking stores the agreed amount, so editing the standard price leaves earlier tickets unchanged.

## Method guide

| Class and methods | Purpose |
|---|---|
| Launcher.main, ReservationApp.init, start, stop | Launch JavaFX, open the user database and close the connection on exit. |
| ReservationApp.navigate, list, report | Select role-specific screens, filter records and summarize ticket value and occupancy. |
| Forms.form, account, speaker, event, reserve | Build modal editors, keep invalid input visible for correction and display confirmation after a successful insert. |
| ReservationService.login, logout, register | Manage the active account and create participant accounts. |
| ReservationService.signedIn, requireAdmin, requireManaged, checkUpcoming | Guard access and reject bookings or cancellations after the start. |
| Event.Kind.create, Event.price, studentPercent, available | Construct the appropriate subtype, dispatch student pricing and derive remaining seats. |
| SqliteRepository.migrate, createSchema, seed | Upgrade the database by version and create the initial schema, accounts and sample events. |
| SqliteRepository.events, bookings, speakers | Aggregate attendance and ticket value, scope booking visibility and retrieve the speaker directory. |
| SqliteRepository.save, delete, reserve, cancel | Persist edits, enforce foreign keys and store or release reservations. |
| Passwords.encode, matches | Generate a random salt and compare PBKDF2-HMAC-SHA256 hashes. |
| DemoData.populate | Insert extra attendees and sessions once, then use the same pricing logic as ordinary reservations. |
| Dialogs.create, message, style | Apply window modality, consistent buttons and styling with a fallback if CSS is missing. |

## Test coverage

ReservationTest exercises pricing and limits, invalid credentials, role checks, speaker and event changes, duplicate and stale reservations, restricted deletion, reopening the database, cancellation and report totals. ScreenTest signs in with all three roles, confirms a student ticket through a modal dialog, visits the roster and report, and saves an event. Additional checks cover rollback after a forced SQLite error, one-time seeding, stale ticket offers, past dates, filter updates and price changes. The [illustrated manual](ERSystem.pdf#page=10) shows the same workflow.
