# Event Reservation System

Object-Oriented Programming Practice · Topic 07 · Java 21 and JavaFX

## Contents

- [Introduction](#introduction)
- [1. Architecture and data model](design.md) including use cases, class diagram, ER diagram, layers and method descriptions
- [2. Implementation decisions](#2-implementation-decisions)
- [3. Verification](#3-verification)
- [4. Illustrated user manual](ERSystem.pdf#page=11)
- [Conclusions](#conclusions)
- [Source code](#source-code)

## Introduction

An administrator needs to know which seats are available when a participant confirms a registration. Storing a separate attendance count can make the displayed capacity disagree with the actual roster after a cancellation. This project investigates how a Java desktop application can keep these views consistent.

The aim is to implement a local event reservation system that protects registration integrity and applies type-specific capacity and pricing rules.

1. Model workshops, lectures and concerts using a common event abstraction.
2. Persist users, speakers, events, ticket categories and bookings with relational constraints.
3. Build role-specific workflows for registration, scheduling and reporting.
4. Verify the rules using automated tests, a database upgrade rehearsal and a JavaFX walkthrough.

The implementation combines object modelling, relational design, boundary testing and simulated database failures. The assignment and grading criteria come from *2026 OOP practice EN slides and notes*, slides 12–17, 25, 27–29 and 32–34.

## 2. Implementation decisions

### 2.1 Event types and pricing

The event editor passes immutable details to `Event.Kind.create`. This factory selects the subtype in one place. A workshop accepts at most 30 seats, a lecture 300 and a concert 2,000. The constructor rejects invalid details before the repository receives them. A collection of Event instances can therefore drive the same table and booking form.

The ticket selector calls `Event.price`. Standard tickets use the event price. Student tickets dispatch to the subtype's `studentPercent` method. For a workshop priced at 1,895 cents, the calculation is (1,895 × 80 + 50) divided by 100 using integer division, yielding 1,516 cents. Adding 50 implements half-up rounding. A lecture priced at 1,001 cents gives 501 cents at 50%. The maximum base price is 1,000,000 cents, so multiplication by 100 fits an int. Totals use long.

The form converts decimal text through BigDecimal and intValueExact. SQLite stores both the offer and the confirmed ticket as INTEGER cents. A price change affects future reservations only. The report sums the agreed booking prices, including zero-value tickets in the attendance count.

### 2.2 Responsibility and access control

ReservationApp opens SqliteDatabase and passes its three repositories to ReservationService, which assembles AccountService, ScheduleService and BookingService. Their storage dependencies are AccountRepository, ScheduleRepository and BookingRepository respectively. SqliteDatabase owns the connection, migrations and error translation, while SqliteAccountRepository, SqliteScheduleRepository and SqliteBookingRepository each hold the SQL for one interface. AttendanceReport totals only authorized events. Event.occupancyPercent handles rounding, and ReportView renders the results. Each contract groups operations on related records. ServiceTest uses in-memory test doubles for all three interfaces and simulates an unavailable repository without SQLite or JavaFX. The integration tests use real SQLite files to exercise foreign keys and transactions.

Login verifies a salted PBKDF2 hash. Self-registration always creates a participant. The administrator can also register managers. The first name supplies the login. If Sam already exists, saveAccount tries sam2, sam3 and so on. Editing only a surname preserves that suffix. A unique index guards the final write. The revised forms ask for a password of at least eight characters and confirmation. Editing a surname leaves the existing password hash intact. The sidebar exposes the relevant actions, and the service checks administrator privileges or the manager’s category before writes to the schedule. The booking query restricts participants to their own rows. Cancellation checks ownership again. The first local administrator chooses an email and password. A conditional insert prevents a second setup. Demo shortcuts open a separate in-memory database with random session credentials.

### 2.3 Preventing conflicting reservations

The event list derives remaining seats from capacity minus the number of booking rows. SQL uses a left join so empty events still appear. A booking has a unique event and participant pair. A trigger checks the current row count at insertion, which protects the last seat even if the form still shows an old value. A second trigger rejects a capacity reduction below the number of bookings.

A participant may also keep an old price on screen while a manager edits the schedule. The conditional INSERT checks event identity, price, type, start, duration, title, venue and presenter in one statement. A mismatch produces an error and no ticket. After insertion, BookingService publishes an immutable BookingConfirmed notice to its BookingListener observers and returns it. If the last seat was taken it also publishes EventSoldOut, and a cancellation publishes BookingCancelled. ReservationApp logs every notice and the workspace shows the latest one in the sidebar. The JavaFX task’s success callback delivers the reference, price and recommended arrival to Forms.showConfirmation. Each event subtype calculates its own arrival guidance, with additional lead time for concerts above 300 seats. Cancellation deletes the booking, releasing the seat without a separate counter update.

### 2.4 Database changes and recovery

Version zero covers both empty files and the original unversioned schema. The first migration creates missing tables, constraints and initial records. Version two adds lookup indexes. Version three adds indexed logins and a manager assignment. Version four gives existing events 60 minutes and installs insert and update triggers. The service tests whether each session starts before the other ends. This allows adjacent events and catches conflicts across midnight. The database repeats the check at write time. Old records are preserved, so an administrator should review inherited schedules. Future versions are rejected.

Initialization disables auto-commit and commits schema, sample rows and PRAGMA user_version together. On failure it explicitly rolls back and closes the connection. Prepared statements and result sets are scoped with try-with-resources. Ordinary edits use SQLite's single-statement transactions. The application uses one connection per workspace. Only a new demo receives sample records.

### 2.5 Window lifecycle and validation

Application.init performs database initialization on the JavaFX launcher thread. Application.start creates controls on the JavaFX application thread. Forms capture control values before submitting work. FxJobs serializes JDBC calls and password hashing on one worker. JavaFX Task success and failure handlers restore the controls on the application thread. The window uses implicit exit. Application.stop queues connection closure after any pending write and shuts down the worker.

AppLog writes stack traces and JDBC causes to a rotating file in the .ersystem folder, while dialogs show a short message. Startup errors are logged and displayed through a standard alert independent of the custom stylesheet. Missing CSS falls back to default controls. The registration, speaker, event and ticket dialogs block their owner until closed. Invalid input consumes the submit action so the same form retains its values and shows a correction. Deletion and cancellation require a separate confirmation.

## 3. Verification

The Java 21 run passed 22 domain and database checks, 10 service checks with in-memory repositories and 4 JavaFX checks (36 tests).

| Risk | Experiment | Expected and observed result |
|---|---|---|
| Arrival guidance | Compare concert capacities 300 and 301, then a workshop at midnight | Concert lead times of 15 and 30 minutes, workshop arrival at 23:50 the previous day |
| Report permissions | Request a report as a participant, then as administrator after a booking | Participant denied, administrator saw 79 tickets and €1,409.69 |
| Incorrect polymorphic pricing | Price a 1,001-cent student ticket in each subtype | Workshop 801, lecture 501, concert 901 cents |
| Inconsistent totals | Compare confirmed amounts before and after a price edit | Bookbinding retained €193.29 across 11 seats |
| Overbooking | Submit two different participants using the same one-seat snapshot | Second insert rejected |
| Stale quote | Change the event price between lookup and confirmation | No booking at the old price |
| Unauthorized actions | Request another participant’s booking and attempt schedule changes | Restricted list and rejected actions |
| Partial upgrade | Abort the first generated booking with a test trigger | Version 0 remained in place, no new events or accounts |
| Repeated demo inserts | Cancel a sample ticket and reopen the database | Two of Sam’s three initial bookings remained |
| Integrity on upgrade | Reopen a version 3 fixture after dropping duration and its triggers | All 78 bookings retained, €1,389.69 total and 60-minute durations |
| Room or speaker conflict | Create overlapping sessions across midnight and a session starting at the previous end | Overlaps rejected, adjacent slot accepted |
| Changed permissions | Revoke a manager’s scope in another session | Existing session denied schedule and booking access |
| Notifications | Take the last of two seats, then cancel | BookingConfirmed and EventSoldOut, then BookingCancelled |
| Storage failure | Repository double throws StorageException on reserve | Message “Database busy. Please retry.”, no booking and no notice |
| Report export | Title with a comma, quotes and a leading equals sign | Quoted cell, neutralized formula, totals line |
| Booking deadlines | Workshop in 90 minutes, lecture started 5 minutes ago, concert started | Workshop refused, lecture booked, concert refused |
| Login screens | Wrong password, mismatched setup passwords, each role signs in | Error shown on the same form, each role sees only its own menu |

A clean fixture contains 12 events, 11 speakers and 78 bookings with a combined ticket value of €1,389.69. Reserving a student seat for Printmaking studio adds exactly €20.00. The illustrated report then shows 79 seats and €1,409.69. The figures in an existing installation depend on its prior data.

The JavaFX test first exposed a filter timing problem. Selecting **Seats available** before the control finished rendering left all 12 rows visible. A listener on the selected value now applies the predicate directly. The regression check expects 11 events because Wheel throwing is full.

The [test sources](../src/test/java/io/github/asturis/ersystem/) separate database and domain checks from the optional desktop walkthrough. The [README](../README.md#verification) gives the commands to reproduce both runs.

## Conclusions

1. The event hierarchy centralizes shared validation and allows each subtype to price student tickets independently.
2. Database constraints and a single booking record per seat keep availability and reported totals consistent after edits and cancellations.
3. The three roles support scheduling, participant lookup, registration and reporting. Confirmation is local. The system does not verify student status or process payments.
4. A forced migration failure verified rollback, and the UI regression test identified a filter issue that service-level tests could not detect.

## Source code

[Java source in this project](../src/main/java/io/github/asturis/ersystem/) · [Maven configuration](../pom.xml) · [GitHub repository](https://github.com/asturis/ERSystem)
