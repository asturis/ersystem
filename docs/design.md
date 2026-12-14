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
  BookingService -- publishes --> BookingNotice
  BookingNotice --> BookingListener
  ReservationApp -. subscribes audit log .-> BookingListener
  Workspace -. subscribes banner .-> BookingListener
  AccountService --> AccountRepository
  SqliteAccountRepository -. implements .-> AccountRepository
  ScheduleService --> ScheduleRepository
  SqliteScheduleRepository -. implements .-> ScheduleRepository
  BookingService --> BookingRepository
  SqliteBookingRepository -. implements .-> BookingRepository
  SqliteAccountRepository --> SqliteDatabase
  SqliteScheduleRepository --> SqliteDatabase
  SqliteBookingRepository --> SqliteDatabase
  SqliteDatabase --> DemoData
  SqliteAccountRepository --> Passwords
  SqliteDatabase --> JDBC --> DB[(SQLite)]
```

ReservationApp opens SqliteDatabase in init on the launcher thread and injects its three repositories into the services. SqliteDatabase owns the connection, migrations and translation of SQLite errors; each Sqlite*Repository holds the SQL for one interface. DemoData seeds a new demo through the same interfaces. Forms collect input. The service enforces permissions and timing. The repository translates rows into domain objects and parameterizes SQL. Initial schema creation and demo data share a transaction.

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
  AccountRepository <|.. SqliteAccountRepository
  AccountService --> AccountRepository
  class ScheduleRepository {
    <<interface>>
    events()
    speakers()
    save()
  }
  ScheduleRepository <|.. SqliteScheduleRepository
  ScheduleService --> ScheduleRepository
  class BookingRepository {
    <<interface>>
    bookings()
    reserve()
    seatsLeft()
    cancel()
  }
  BookingRepository <|.. SqliteBookingRepository
  SqliteAccountRepository --> SqliteDatabase
  SqliteScheduleRepository --> SqliteDatabase
  SqliteBookingRepository --> SqliteDatabase
  BookingService --> BookingRepository
  ReservationService *-- AccountService
  ReservationService *-- ScheduleService
  ReservationService *-- BookingService
  ScheduleService --> AccountService
  BookingService --> AccountService
  class BookingNotice {
    <<sealed interface>>
    describe() String
  }
  class BookingListener {
    <<interface>>
    onNotice(BookingNotice)
  }
  BookingNotice <|.. BookingConfirmed
  BookingNotice <|.. BookingCancelled
  BookingNotice <|.. EventSoldOut
  BookingService --> BookingListener : notifies
  BookingListener ..> BookingNotice
  ScheduleService --> AttendanceReport
  class AttendanceReport {
    seats() long
    cents() long
    toCsv() String
  }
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

In code, User is a sealed interface implemented by the Administrator, Manager and Participant records. The organizer flag marks the administrator. Manager accounts have a scope equal to one of the three event kinds. Participants have neither administrator access nor an assignment. The service and booking query enforce these distinctions. The administrator manages users through AccountService.manageAccount. The login column stores a normalized first name with an optional numeric suffix or stays null for legacy email logins.

## Pricing decisions

| Event | Maximum seats | Student discount |
|---|---:|---:|
| Workshop | 30 | 20% |
| Lecture | 300 | 50% |
| Concert | 2,000 | 10% |

These are application defaults chosen for the demonstration. Administrators and assigned managers set the actual capacity within the limit and a standard price of €0 to €10,000. Integer cents avoid floating-point rounding. Student rates round to the nearest cent, with half cents rounded up. A booking stores the agreed amount, so editing the standard price leaves earlier tickets unchanged.

Booking deadlines differ by type: workshops close two hours before the start so materials can be prepared, lectures accept latecomers for 15 minutes after the start and concerts close at the start. Cancellation always closes at the start.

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
| Event.bookingDeadline, bookable, requireBookable | Close workshop bookings two hours early, keep lectures open 15 minutes after the start and close concerts at the start. |
| User.of, pages, canBook, manages, label | Build the Administrator, Manager or Participant record and let each role answer its own permissions and menu. |
| SqliteDatabase.migrate, createSchema, update, query | Upgrade the database by version, run parameterized statements and translate SQLite errors into Conflict or StorageException. |
| SqliteScheduleRepository.events, speakers, SqliteBookingRepository.bookings, seatsLeft | Aggregate attendance and ticket value, scope booking visibility and retrieve the speaker directory. |
| Sqlite*Repository.save, delete, reserve, cancel | Persist edits, refuse deleting events with bookings and store or release reservations. |
| BookingService.subscribe, BookingListener.onNotice, BookingNotice.describe | Observer for booking status changes: confirmations, cancellations and sold-out events feed the audit log and the sidebar notice. |
| AttendanceReport.toCsv, ReportView.export | Write the visible report and totals as CSV with RFC 4180 quoting. |
| AppLog.writeTo, Dialogs.explain | Send stack traces and JDBC causes to a rotating log file while users see a short message. |
| Passwords.encode, matches | Generate a random salt and compare PBKDF2-HMAC-SHA256 hashes. |
| DemoData.populate | Insert the staff accounts, extra attendees and sessions once through the repository interfaces, then use the same pricing logic as ordinary reservations. |
| Dialogs.create, message, style | Apply window modality, consistent buttons and styling with a fallback if CSS is missing. |

## Test coverage

The full run contains 22 ReservationTest cases, 10 ServiceTest cases and 4 ScreenTest cases (36 tests). ScreenTest covers the walkthrough, first-run setup validation, sign-in and menus for every role, and event-editor validation. ServiceTest uses in-memory test doubles for all three repositories: it checks the published notices, a simulated StorageException that produces no booking or notice, a failing listener that cannot undo a booking, and CSV quoting. ReservationTest exercises pricing and limits, invalid credentials, role checks, speaker and event changes, duplicate and stale reservations, restricted deletion, reopening the database, cancellation and report totals. Additional tests cover version 3 upgrades, overlap boundaries, changed manager access, password changes, duplicate logins and first-run isolation. ScreenTest signs in with all three roles, confirms a student ticket through a modal dialog, visits the roster and report, and saves an event. Additional checks cover rollback after a forced SQLite error, one-time seeding, stale ticket offers, past dates, filter updates and price changes. The [illustrated manual](ERSystem.pdf#page=11) shows the same workflow.

## Notifications and logging

BookingService is the subject of an observer pattern. `subscribe(BookingListener)` returns a `Runnable` that removes the listener, so a workspace detaches itself on sign-out. After a successful write the service publishes one of three records of the sealed `BookingNotice` interface: `BookingConfirmed`, `BookingCancelled` or `EventSoldOut` (the status change when the last seat is taken, checked with `BookingRepository.seatsLeft`). ReservationApp records every notice in the log as an audit trail, and Workspace shows the latest one in the sidebar. Listener failures are logged and never roll back a stored booking.

`AppLog` writes to `ersystem-0.log` and `ersystem-1.log` in `%USERPROFILE%\.ersystem` (1 MB each, rotating). Unexpected exceptions and wrapped JDBC causes go there with stack traces; dialogs show only the message from `Dialogs.explain`.
