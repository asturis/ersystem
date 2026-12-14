# ERSystem · Event Reservation System

ERSystem is a Java 21 and JavaFX desktop app for workshops, lectures and concerts. Participants can search events, compare standard and student prices, and reserve one seat per event. Staff can track attendance and ticket value. SQLite stores reservations locally through JDBC.

![Event schedule with prices, presenters and available seats](docs/images/events.png)

## Run in IntelliJ IDEA

1. Open the project folder, load [pom.xml](pom.xml) as a Maven project and select JDK 21 as the project SDK.
2. Wait for Maven to download the dependencies, then run **ERSystem** or [Launcher.main](src/main/java/io/github/asturis/ersystem/Launcher.java).

On Windows, you can also double-click [run.cmd](run.cmd) with JDK 21 configured. On first launch, enter an administrator email and confirm your chosen password (at least eight characters). Local records persist in `%USERPROFILE%\.ersystem\events.db`. Errors and an audit trail of bookings are written to `ersystem-0.log` in the same folder. Add a speaker before scheduling the first event.

After signing out, choose **Create participant account** or use **Accounts** as administrator to assign a manager. The app generates a case-insensitive login from the first name, adding a suffix when needed (Sam, sam2). Passwords are case-sensitive.

**Upgrading an existing installation** preserves accounts, passwords and bookings. Existing events get a 60-minute duration. If you previously used shared classroom credentials, use **Change password** after signing in and reset other shared passwords in **Accounts** before entering personal data.

## Demo workspace

Choose a role directly on the opening screen. All three shortcuts share a separate in-memory database with 12 events, 11 speakers and 78 bookings. Sign out to switch roles. Closing the app resets the demo.

| Role | Demo identity | Access |
| --- | --- | --- |
| Participant | Sam Lee | Browse events, reserve tickets and cancel personal bookings |
| Manager | Morgan Vale | Manage workshops, prices, bookings and workshop reports |
| Administrator | Administrator | Manage accounts, speakers and all event categories |

## Try a reservation

1. Sign in as **Participant**. Filter by **Seats available** and choose a workshop you haven’t booked.
2. Select **Reserve a seat**, choose **Student**, confirm the price and check the suggested arrival time on the confirmation. Find the reference in **My bookings**.
3. Sign in as **Manager**. Search **Bookings** for the reference, then open **Report** to see occupancy and ticket totals. Press **Export CSV** to save the report for a spreadsheet. Cancel the booking to release the seat.

Select **Administrator** to try adding an event. Set a duration of 1–1,440 minutes. Two events can share a venue or speaker only when their time slots do not overlap.

## Verification

With `JAVA_HOME` set to JDK 21, run `.\mvnw.cmd test` for the 32 JUnit 5 domain, database and service tests. Run `.\mvnw.cmd "-Dscreens=true" package` on a desktop to include the JavaFX walkthrough and regenerate the screenshots. Tests use disposable databases.

## Requirements mapping

| Requirement (slides 12, 13, 25) | Where |
| --- | --- |
| 4–5 tables | users, speakers, events, ticket_types, bookings ([SqliteDatabase](src/main/java/io/github/asturis/ersystem/SqliteDatabase.java)) |
| Hierarchy of 3+ classes | `Event` → `Workshop`, `Lecture`, `Concert`; `User` → `Administrator`, `Manager`, `Participant` |
| Interfaces | `AccountRepository`, `ScheduleRepository`, `BookingRepository`, `BookingListener` |
| 4 dialog forms | account, change password, speaker, event, reservation ([Forms](src/main/java/io/github/asturis/ersystem/Forms.java)) |
| Roles and login | `AccountService`, `LoginView`, generated logins, PBKDF2 |
| CRUD, search, filter | Events, Speakers, Accounts, Bookings lists |
| Report | Report page with totals and CSV export |
| Validation | `Event.Details`, `Forms`, `AccountService`, SQL constraints |
| Topic behaviour | per-type capacity, student rate, arrival advice and booking deadline; confirmation reference and notices |

[Practice report and illustrated manual](docs/ERSystem.pdf) · [Architecture and diagrams](docs/design.md) · [Typst source](docs/paper/main.typ)
