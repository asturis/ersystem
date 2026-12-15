# ERSystem · Event Reservation System

ERSystem is a Java 21 and JavaFX desktop application for workshops, lectures and concerts (Topic 07). Participants search events, compare standard and student prices and reserve one seat per event. Managers run the events of one type; the administrator manages accounts, speakers, venues and the whole programme. SQLite stores everything locally through JDBC.

![Event schedule with prices, presenters and available seats](docs/images/events.png)

**Documentation:** [practice report and illustrated user manual (PDF)](docs/ERSystem.pdf) · [design notes and diagrams](docs/design.md)

## Run

1. Install JDK 21. In IntelliJ IDEA open [pom.xml](pom.xml) as a Maven project and select JDK 21.
2. Run [Launcher.main](src/main/java/io/github/asturis/ersystem/Launcher.java), or on Windows double-click [run.cmd](run.cmd) (it runs `mvnw javafx:run`).

On the first start, enter an administrator email and a password of at least eight characters twice. Local data is stored in `%USERPROFILE%\.ersystem\events.db`; errors and an audit trail of bookings go to `ersystem-0.log` in the same folder. Add a speaker and a venue before scheduling the first event.

The database schema is version 5. A database created by an earlier development build is refused with a message instead of being changed: rename or delete `events.db` to start again.

## Demo workspace

The opening screen has three demo buttons. They share a separate in-memory database that resets when the application closes: 34 events of all three types (6 already held, 4 sold out, free and empty ones too), 21 speakers, 16 venues, a manager for each type, 36 participants and 521 bookings.

| Role | Demo identity | Can do |
| --- | --- | --- |
| Participant | Sam Lee | Search events, reserve tickets, view and cancel own bookings |
| Manager | Morgan Vale (workshops; Laura Kent and Diego Ruiz manage lectures and concerts) | Add, edit and delete workshops, search the workshop roster, cancel tickets, report |
| Administrator | System Administrator | Everything a manager can do for all types, plus accounts, speakers and venues |

Try it: as **Participant**, filter **Seats available**, reserve a **Student** seat for Printmaking studio and note the reference. As **Manager**, find the reference in **Bookings**, open **Report**, export the CSV and cancel the booking.

## Project structure

```
io.github.asturis.ersystem
├── Launcher, ReservationApp, AppLog   composition root: opens the database, builds the services, shows the UI
├── model         Event (sealed) → Workshop, Lecture, Concert; User → Staff → Administrator, Manager; User → Participant;
│                 Booking, Speaker, Venue, Money, BookingNotice records
├── exception     ReservationException → Validation, AccessDenied, Conflict, StorageException
├── repository    AccountRepository, EventRepository, BookingRepository, SpeakerRepository, VenueRepository + query records
├── persistence   SqliteDatabase, Schema (7 tables, triggers), Sqlite*Repository, Passwords, DemoData
├── service       AccountService, EventService, BookingService, SpeakerService, VenueService, ReportService, AttendanceReport
└── ui            LoginView, Workspace, FxJobs, Dialogs
    ├── page      ListPage<T> → Events, Bookings, Speakers, Venues, Accounts, Report pages
    └── dialog    FormDialog<T> → Account, Password, Speaker, Venue, Event, Reservation dialogs
```

The services depend only on the repository interfaces; only `ReservationApp` knows the SQLite classes. `ServiceTest` runs the same services against in-memory repositories.

## Requirements mapping

| Requirement (slides 12, 13, 25) | Where |
| --- | --- |
| 4–5 tables | 7 tables: `users`, `speakers`, `venues`, `events`, `bookings`, `event_types`, `ticket_types` ([Schema](src/main/java/io/github/asturis/ersystem/persistence/Schema.java)) |
| Hierarchy of 3+ classes | `User` → `Staff` → `Administrator`, `Manager`; `User` → `Participant`; `Event` → `Workshop`, `Lecture`, `Concert`; `ReservationException` → 4 subclasses |
| Interfaces | 5 repository interfaces, `BookingListener`, `Page`, sealed `BookingNotice` |
| 4 dialog forms | 6 `FormDialog` subclasses in [ui/dialog](src/main/java/io/github/asturis/ersystem/ui/dialog) |
| Roles and login | `AccountService`, `LoginView`, generated logins, PBKDF2 password hashes |
| CRUD | events, speakers, venues, accounts, bookings |
| Search and filtering | every list; run in SQL with escaped `LIKE` patterns (`EventQuery`, `BookingQuery`, `AccountQuery`) |
| Report | Report page: 4 totals, type filter, CSV export (`AttendanceReport`) |
| Validation | record constructors, `Inputs`, services, CHECK constraints and triggers |
| Topic behaviour | per-type capacity, student rate, arrival advice and booking deadline; confirmation reference and booking notices |

## Tests

```powershell
.\mvnw.cmd test
```

runs all 57 tests (55 methods; `ConcurrencyTest` repeats 3 times):

- model and service tests, the services running on in-memory repositories;
- database tests on temporary SQLite files, including raw SQL that bypasses the Java checks;
- `RulesAgreeTest`, which feeds the values on both sides of every limit to the Java model and to the database and expects the same answer;
- `ConcurrencyTest`, where 24 threads with their own connections try to buy the last 5 seats at once;
- `ScreenTest`, 4 tests that drive the real JavaFX windows (sign-up, sign-in per role, editor validation, a full walkthrough).

The JavaFX tests are skipped automatically on a machine without a display, or with `-Dscreens=false`. To refresh the screenshots in `docs/images`:

```powershell
.\mvnw.cmd test "-Dscreenshots=true"
```

## Rebuilding the documentation

- Diagrams: `java docs/diagrams/Diagrams.java` writes the five SVG diagrams into `docs/paper`.
- Report: install [Typst](https://typst.app) 0.14 (or set `TYPST` to its path) and run [Update-report.cmd](Update-report.cmd), or `typst compile --root docs docs/paper/main.typ docs/ERSystem.pdf`.
