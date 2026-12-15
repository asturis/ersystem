#import "lib.typ": *
#let repository = sys.inputs.at("repository", default: "https://github.com/asturis/ERSystem")

#show: paper.with(
  faculty: [Faculty of Electronics and Informatics],
  department: [Department of Software Engineering],
  programme: [Software Engineering (state code 6531BX028)],
  authors: ([Antony Yastrub],),
  group: [PI25E],
  title: [Event Reservation System],
  paper-type: [Object-Oriented Programming Practice Report],
  supervisor: [Lekt. V. Liubinas],
  date: [16.12.2026],
  year: 2026,
)
#let diagram(file, caption) = fig(image(file + ".svg", width: 100%), caption: caption)
#let shot(file, caption, w: 97%) = fig(image("../images/" + file + ".png", width: w), caption: caption)

#part[Introduction]

A workshop has five places left and twenty-four participants press *Confirm* at the same moment. Every one of them was shown five free seats. Meanwhile a manager may change the price or move the event to another venue. A correct reservation system must sell exactly five tickets, keep the price each buyer agreed to, and show the same result in the personal ticket list, the staff roster and the attendance report.

*Aim.* To develop a Java 21 desktop application that keeps the event schedule, venues, personal reservations and the attendance report consistent across three access levels.

*Objectives.*

+ Model workshops, lectures and concerts with their own capacity limits, student rates and booking deadlines.
+ Separate the user interface, business rules and storage so that each layer can be replaced or tested alone.
+ Design a normalized relational database that enforces the rules even when the Java checks are bypassed.
+ Provide separate workflows for administrators, managers and participants.
+ Verify the rules with automated unit, database, concurrency and interface tests.

*Methods.* The work combines use-case analysis, object modelling, relational database design, unit tests with in-memory test doubles, database tests on temporary files and a multi-threaded load test. The event types follow Topic 07 of the practice presentation (Liubinas, 2026, slide 25). The assignment specifies three access levels (Vilnius University of Applied Sciences, 2026). Figure 1 shows the principal actions at each level. The report follows the university’s guidelines for written academic papers (Vilnius University of Applied Sciences, 2022).

#diagram("use", [Main use cases by access level])

*Assignment.* Topic 07, event and conference registration: an Event base class with Workshop, Lecture and Concert subtypes that differ in capacity limits and pricing, with participants, speakers, ticket types and registration confirmation. The common requirements are four to five database tables, a hierarchy of three or more classes, at least one programming interface, four dialog forms, persistent storage, roles with login, CRUD, search and filtering, a report and input validation (Liubinas, 2026, slides 12, 13 and 25). Table 1 shows where each requirement is met.

#tbl(caption: [Assignment requirements and their implementation], table(
  columns: (27%, 73%),
  table.header([Requirement], [Implementation in ERSystem]),
  [4–5 tables], [Seven tables: users, speakers, venues, events, bookings and the reference tables event_types and ticket_types, with primary, foreign and unique keys],
  [3+ class hierarchy], [User → Staff → Administrator, Manager and User → Participant (three levels); Event → Workshop, Lecture, Concert; ReservationException → four subclasses],
  [Interfaces], [Five repository interfaces, BookingListener, Page and the sealed BookingNotice],
  [4 dialog forms], [Six FormDialog subclasses: account (also registration), password, speaker, venue, event and reservation],
  [Roles and login], [Administrator, manager per event type and participant; generated logins; PBKDF2 password hashes],
  [CRUD], [Events, speakers, venues, accounts and bookings],
  [Search and filtering], [Text search with a type, role, ticket or availability filter on every list, executed in SQL],
  [Report], [Occupancy and ticket value per event, four totals, type filter and CSV export],
  [Validation], [Model constructors, form parsing, services, CHECK constraints and triggers],
  [Topic behaviour], [Capacity limit, student rate, arrival advice and booking deadline per event type; confirmation reference and booking notices],
))

= System design
== Architecture and layers

The source is divided into packages by responsibility (Figure 2). The ui packages contain JavaFX screens only. The service package holds the business rules and depends on the repository package, which contains interfaces only. The persistence package implements those interfaces with SQLite. The model and exception packages are plain Java and are used by every layer. ReservationApp is the composition root: it opens the database, creates the services and hands them to the user interface. No other class creates a repository.

#diagram("architecture", [Packages and their dependencies])

*Dependency inversion.* Each service receives the repository interface it needs through its constructor (Figure 3). EventService, for example, knows EventRepository but not SqliteEventRepository, JDBC or JavaFX. ServiceTest replaces the repositories with in-memory classes, and the same service code runs against SQLite in DatabaseTest. Replacing SQLite with another database would mean writing five new repository classes; the services and screens would not change.

#diagram("layers", [Services, repository interfaces and their SQLite implementations])

*Single responsibility.* AccountService authenticates users and checks roles. EventService checks the manager’s scope and timetable conflicts. BookingService confirms and cancels reservations and publishes notices. SpeakerService, VenueService and ReportService each serve one page. SqliteDatabase owns the connection, the schema version and the translation of SQL errors into domain exceptions; Schema contains the DDL; each Sqlite repository holds the SQL of one interface. DemoData fills a new demo database through the same interfaces.

*Template methods in the interface.* Six list pages extend the abstract ListPage\<T\>. The base class builds the search box, the filter, the table and the buttons and runs every query on a worker thread; a subclass only supplies load, defineColumns and its actions. Six dialogs extend FormDialog\<T\>: the base class lays out the fields, runs prepare in the background, keeps the form open on a validation error and calls succeeded after a save. Workspace builds the menu from the areas of the signed-in user, so a new page is one class and one Area constant.

*Events and threading.* BookingService is an observable subject. Listeners implement BookingListener and register through subscribe, which returns an action that removes them again. After a successful write the service publishes a BookingNotice. This sealed interface has three record types: BookingConfirmed, BookingCancelled and EventSoldOut. ReservationApp subscribes an audit logger and the workspace shows the latest notice in the sidebar. A failing listener is logged and cannot undo a stored booking. FxJobs runs writes on one worker and disables the window meanwhile; searches run without blocking, and a generation counter discards results that arrive after a newer search.

#pagebreak()
== Classes and object-oriented behaviour

Figure 4 shows the domain model. The abstract class Event keeps the immutable Details record and the Sales figures in private final fields. Its constructor rejects a capacity above the type limit, above the venue’s seats or below the seats already sold.

#diagram("classes", [Domain classes, associations and inheritance])

*Inheritance and polymorphism.* Event is sealed and permits exactly three subclasses. Event.Kind stores the database code and the seat limit and acts as a factory: Kind.create builds the right subclass from a database row. Each subclass supplies its own studentPercent, recommendedArrival and bookingDeadline. A workshop allows ten minutes for materials and closes bookings two hours before the start. A lecture admits latecomers, so registration stays open until 15 minutes after the start. A concert closes sales at the start and allows fifteen minutes for entry, or thirty when capacity exceeds 300. BookingService calls requireBookable without knowing the type.

Students pay 80% for workshops, 50% for lectures and 90% for concerts. Prices are integer cents. For a €10.01 lecture the 50% rate gives 500.5 cents; adding 50 before integer division by 100 rounds the result to €5.01.

*Roles as types.* User is a sealed abstract class. Staff is a second abstract level that answers canBook with false; Administrator and Manager extend it, while Participant extends User directly. Each class answers role, areas, canBook and manages for itself, so a new role is a new class rather than a new branch in every switch. The factory User.of selects the subclass from the stored role. A Manager cannot be created without an assigned event type.

*Encapsulation and validation.* Speaker, Venue and Event.Details validate their values in compact record constructors, so an invalid object cannot exist. The ui.dialog.Inputs helper turns text fields into numbers and times and names the field when parsing fails.

#pagebreak()
== Relational model and integrity

The SQLite file contains seven tables (Figure 5). A speaker may present several events and a venue may host several events, though never at overlapping times. Each booking connects one participant to one event and one ticket type, so users and events have a many-to-many relationship through bookings.

#diagram("er", [Entity relationship diagram])

*Normalization.* Every non-key column depends on the whole key and on nothing else (third normal form). A venue’s name and seat count are stored once in venues; events refer to it by key, so renaming a room is one update. The same holds for speakers. The event types and ticket types are reference tables: the foreign keys in events, users and bookings accept only codes the application knows, and event_types stores each type’s seat limit for the triggers. The booking price is deliberately stored: it records the amount agreed at the time of booking, so a later price change does not alter issued tickets.

*Integrity.* NOT NULL, CHECK, UNIQUE and foreign keys cover every column with a rule. CHECK constraints keep durations within 1–1,440 minutes, prices within €0–€10,000 and venue sizes within 1–5,000 seats. Two CHECK constraints tie the role to the other columns: a manager must have a scope and only a manager may have one; only the administrator has no login. A partial unique index allows a single administrator. Triggers reject an event larger than its venue or its type limit, a capacity below the seats sold, a venue or speaker used twice at overlapping times, a booking for a full event, a booking by a staff account and the promotion of a participant who holds tickets. Each connection enables foreign keys and a five-second busy timeout (SQLite, n.d.-a, n.d.-b). DatabaseTest writes directly to the tables to show that these rules hold without the Java checks.

*One rule, two layers.* Keeping a rule in both Java and SQL is deliberate: the model gives an early message naming the field, and the database guarantees the rule for any writer. To keep the copies from drifting apart, every number is written once. The CHECK bounds are built from Venue.MAX_SEATS, Event.Details.MAX_MINUTES and Event.Details.MAX_CENTS, and the seat limit of each type is copied from Event.Kind into event_types when the database is created. RulesAgreeTest then submits the values on both sides of each limit to the Java model and, as raw SQL, to the database, and expects the same answer from both.

*Query design.* Search and filtering run in the database. Each repository receives a small query record (EventQuery, BookingQuery or AccountQuery) and turns it into parameterized SQL. The text is matched with LIKE against the joined title, venue and speaker; percent signs and underscores typed by the user are escaped. Seats taken and ticket value are computed from bookings in correlated subqueries, which yield zero for an event without bookings.

#align(center)[#raw("SELECT coalesce(sum(price), 0) FROM bookings WHERE event_id = e.id")]

Table 2 shows rows from a new demo database. The Bookbinding student ticket stores 1,516 cents, which is (1,895 × 80 + 50) / 100 with integer division. The administrator has no login and signs in with the email address. Morgan’s scope makes the account a workshop manager.

#tbl(caption: [Sample rows from the events, venues, bookings and users tables], { set text(size: 10pt); table(
  columns: (12%, 17%, 15%, 19%, 19%, 10%, 8%), align: left, inset: 4pt,
  table.header([*events.id*], [*title*], [*kind*], [*venue_id*], [*start*], [*capacity*], [*cents*]),
  [1], [Printmaking studio], [WORKSHOP], [1], [2026-12-19T16:00], [16], [2500],
  [6], [Bookbinding], [WORKSHOP], [6], [2026-12-24T14:00], [12], [1895],
  table.header(level: 2, [*venues.id*], [*name*], [*seats*], [], [], [], []),
  [1], [Art Lab], [20], [], [], [], [],
  [6], [Paper Lab], [14], [], [], [], [],
  table.header(level: 2, [*bookings.id*], [*participant_id*], [*event_id*], [*ticket*], [*price*], [], []),
  [32], [12], [6], [STUDENT], [1516], [], [],
  [33], [13], [6], [STANDARD], [1895], [], [],
  table.header(level: 2, [*users.id*], [*first_name*], [*login*], [*role*], [*scope*], [], []),
  [1], [System], [NULL], [ADMINISTRATOR], [NULL], [], [],
  [3], [Morgan], [morgan], [MANAGER], [WORKSHOP], [], [],
)})

= Implementation and verification
== Method responsibilities and failure handling

Table 3 follows the main operations from login to confirmation; Annex 1 lists every public and protected method by class. AccountService.signedIn reloads the account on each protected operation, so a changed role takes effect immediately. EventService checks both the stored and the proposed type, so a manager cannot claim an event by changing its type.

#tbl(caption: [Selected methods and their observable effects], table(
  columns: (42%, 58%),
  table.header([Method], [Purpose and result]),
  [AccountService.setup], [Creates the administrator only if none exists.],
  [AccountService.register], [Creates a participant and returns a unique login.],
  [AccountService.login], [Verifies credentials and replaces the session.],
  [AccountService.manageAccount], [Requires the administrator, then creates or updates an account and its role.],
  [EventService.find], [Returns the events the user may see that match the text, type and availability.],
  [EventService.save], [Checks the manager’s scope, then names any venue or speaker clash.],
  [Event.price], [Returns the price of a ticket type in integer cents.],
  [Event.requireBookable], [Rejects a past, closed or full event with a message.],
  [BookingService.reserve], [Checks the role and the deadline, stores the booking and publishes notices.],
  [BookingService.subscribe], [Registers a BookingListener and returns its removal action.],
  [SqliteBookingRepository.reserve], [Inserts only if the stored offer equals the displayed one.],
  [ReportService.report], [Builds an AttendanceReport for the user’s event types.],
  [AttendanceReport.toCsv], [Exports the rows and totals as CSV with quoted cells.],
  [SqliteDatabase.translate], [Turns SQLite errors into the domain exceptions below.],
))

*Confirmation.* The booking INSERT selects from events and requires the displayed title, venue, speaker, price, type, start and duration. If the stored offer changed, no row is inserted and the form asks the participant to reopen the list. A unique key prevents the same participant booking twice. The capacity trigger counts existing tickets at the moment of insertion, when a displayed seat count may already be stale.

*Credentials.* Passwords.encode uses a random 16-byte salt and a 256-bit PBKDF2-HMAC-SHA256 result. The 600,000 iterations follow the OWASP work factor for this algorithm (OWASP Foundation, n.d.). A malformed stored hash fails the check instead of throwing.

*Exceptions.* ReservationException is the root of four classes. ValidationException names a value to correct. AccessDeniedException blocks an unauthorized action. ConflictException reports a full event, a changed offer or a busy room; trigger messages reach the user unchanged. StorageException keeps the JDBC cause. Dialogs.explain shows the message of these exceptions and, for any other exception, a generic message while the stack trace goes to the log. AppLog keeps two rotating files in the #raw(".ersystem") folder and records each booking notice as an audit trail.

#pagebreak()
== Verification and results

The project has 55 JUnit 5 test methods in nine classes. ConcurrencyTest is repeated three times, so JUnit reports 57 tests. #raw("mvnw test") runs all of them, including the four JavaFX tests, which open real windows; they are skipped only on a computer without a display. All 57 passed on Java 21 with no failures or skipped tests. Table 4 lists the classes.

#tbl(caption: [Test classes], { set text(size: 11pt); table(
  columns: (36%, 9%, 55%),
  table.header([Class], [Tests], [What is checked]),
  [model.EventTest], [7], [Student rates and rounding, type and venue limits, invalid details, overlaps across midnight, arrival advice, deadlines, occupancy],
  [model.UserTest], [4], [The factory, permissions per role, name and email validation, equality],
  [service.ServiceTest], [10], [Services with in-memory repositories: notices, listener failures, storage errors, manager scope, conflicts],
  [service.AttendanceReportTest], [2], [CSV quoting, formula neutralization, totals, empty report],
  [ui.ErrorMessageTest], [1], [Known errors keep their text; programming errors get a generic message],
  [persistence.DatabaseTest], [22], [CRUD, SQL search, roles, schema versions, rollback, constraints without Java, stale offers, deadlines, reports],
  [persistence.RulesAgreeTest], [4], [Java model and raw SQL accept and reject the same boundary values],
  [persistence.ConcurrencyTest], [1 × 3], [24 threads with their own connections buy five seats at once],
  [ScreenTest], [4], [Setup form, sign-in per role, event editor validation and the full walkthrough],
)})

*Concurrent buyers.* Each of the 24 threads opens its own connection to the same database file, waits at a latch and then books the same event object, which still shows five free seats. In all three runs exactly five bookings were stored, the event’s total was 5 × €15.00, and the other 19 threads received “This event is full.” from the trigger. No thread failed with a lock error, because the busy timeout makes a writer wait for the previous transaction.

*Search and filtering.* “JAZZ” found Midnight jazz and Jazz standards night, “ada brooks” found the three lectures by that speaker and “forum” the three events in that venue. The availability filter returned 30 of 34 events because four are full. A typed percent sign matched nothing instead of everything.

*Database rules.* Writes that bypass the services, partly as raw SQL, were refused for an event larger than its venue, a second administrator, a manager without a scope, an unknown event type, a venue smaller than its event and a booking by a staff account. Promoting a participant with tickets to manager failed. Opening a database with an older or newer schema version left it unchanged, and a failure while writing the demo data left every table empty.

*Booking deadlines.* A workshop starting in 90 minutes refused a booking with the two-hour message. A lecture that had started five minutes earlier accepted one. A concert that had started refused it.

*Access control.* A participant could neither retrieve nor cancel another user’s booking. The workshop manager could edit a workshop but not a lecture, and lost access in an open session once the administrator changed the assignment.

*Screens.* Mismatched and short setup passwords kept the form open with the matching message. A wrong password showed “Incorrect login or password.” Each role saw only its own menu. In the event editor, 25:00 and a negative price produced field messages while the typed title stayed in place. The walkthrough registered a participant, booked and cancelled a ticket and compared the reports in Table 5; it also produced the illustrations in this report.

*Limitations of the tests.* The load test runs on one computer with one database file, which is the deployment the application is designed for. It shows that the database never oversells; it does not measure throughput.

= User manual
== Access and participant reservations

Install JDK 21 and run #raw("run.cmd"), or in IntelliJ IDEA open pom.xml and run the Maven goal #raw("javafx:run"). On the first start enter an email and a password of eight or more characters twice and select *Create administrator*. Later, sign in with that email. The *Administrator*, *Manager* and *Participant* demo buttons open a separate sample programme in memory that resets on exit: 34 events of all three types (six already held, four sold out, some free or still empty), 21 speakers, 16 venues, a manager for each type, 36 participants and 521 bookings.

#let crop(file, width, x, y, w, h, full: 1211, tall: 760) = {
  let unit = width / w
  box(width: width, height: unit * h, clip: true)[
    #place(top + left, move(dx: -x * unit, dy: -y * unit,
      image("../images/" + file + ".png", width: full * unit, height: tall * unit)))
  ]
}
#fig(grid(columns: (1fr, 1fr), gutter: 8pt,
  crop("login", 7.4cm, 384, 194, 444, 370),
  block({
    set align(left)
    set par(first-line-indent: 0pt, justify: false, leading: .5em)
    [*New participant.* Choose *Create participant account*. Enter both names, a unique email and a password of at least eight characters twice.

    The first name becomes the login in lowercase. If sam is taken, the next Sam receives sam2. Use the displayed login and case-sensitive password. Choose *Change password* in the sidebar to replace it.]
  })), caption: [Sign-in and participant registration])

Search *Events* by title, venue or speaker. Filter by *Seats available*. Select a row and press *Reserve a seat*. Choose the ticket type, check the price and press *Confirm reservation*. If the offer changed in the meantime, reopen *Events*. Workshop booking closes two hours before the start. Lectures accept registrations until 15 minutes after the start, and concerts until the start.

#fig(grid(columns: (1fr, 1fr), gutter: 9pt,
  image("../images/reserve.png", width: 88%), image("../images/confirmed.png", width: 100%)),
  caption: [Student ticket preview and confirmation with suggested arrival])

In *My bookings*, find the reference. Before the event starts, select the ticket and confirm *Cancel booking* to release the seat. The blue notice above your name repeats the latest confirmation or cancellation. It also reports when you took the last seat.

#pagebreak()
== Managing an assigned event type

Use the login and initial password supplied by the administrator. The sidebar shows your assigned type and the list shows only those events.

#fig(crop("manager", 16.9cm, 240, 142, 942, 288),
  caption: [Manager’s workshop schedule with seat counts and standard prices])

#fig(grid(columns: (45%, 1fr), gutter: 13pt,
  image("../images/editor.png", width: 100%),
  block({
    set align(left)
    set par(first-line-indent: 0pt, justify: false, leading: .55em)
    [*Create.* Choose *+ Add event*. Enter the title and select a speaker and a venue. Ask the administrator to add a missing presenter or room.

    Enter a future date, the time in HH:mm format and a duration of 1–1,440 minutes. The capacity label shows the limit of the type and the venue. Enter a price from €0 to €10,000 and press *Save event*.

    *Edit.* Select a row and *Edit event*. Existing tickets keep their original price. Capacity must cover all confirmed seats. *Delete* works only for events without bookings.]
  })), caption: [Event editor with capacity and time validation])

*Scheduling conflicts.* Workshops allow 30 seats, lectures 300 and concerts 2,000, and never more than the venue holds. A session from 23:30 to 01:00 blocks the venue and the speaker at 00:30; a session starting at 01:00 is valid. The message names the clashing event. Correct the field in the open form and save again.

*Roster and report.* Search *Bookings* by participant or reference and filter by ticket type. Check the event and participant, then confirm *Cancel booking*. Open *Report* for occupancy and ticket value of your events.

#pagebreak()
== Administering accounts, speakers and venues

Sign in with the administrator email. In *Accounts*, select *+ Add account*. Enter both names and a unique email, choose *Participant* or a manager assignment and enter the initial password twice. Give the user the login shown in *Accounts* and the password.

#fig(grid(columns: (1fr, 1fr), gutter: 10pt,
  crop("account", 8cm, 15, 267, 400, 202, full: 431, tall: 566),
  image("../images/validation.png", width: 100%)),
  caption: [Manager assignment and the empty speaker name warning])

*Account changes.* Search by name or email and filter by role. In *Edit account*, leave both password fields blank to keep the current password. A participant with bookings cannot become a manager. The administrator account cannot be deleted.

*Speakers and venues.* Open *Speakers* or *Venues*, select the add button, enter the name (and for a venue the number of seats) and save. Correct any warning in the same form. A venue cannot be made smaller than an event scheduled there, and a speaker or venue with events cannot be deleted until the events are moved.

#fig(grid(columns: (1fr, 1fr), gutter: 10pt,
  crop("venues", 8.6cm, 240, 142, 560, 330),
  image("../images/venue.png", width: 92%)),
  caption: [Venue list with scheduled events, and the venue form])

*Attendance.* Open *Bookings* to search the full roster or cancel a future ticket. Open *Report* for all types; the type filter and search narrow the rows and the four totals. Totals include events without bookings and free tickets. Press *Export CSV* and choose a file name to open the report in a spreadsheet.

#fig(crop("report", 16.9cm, 241, 145, 941, 330),
  caption: [Administrator report: totals and the first event rows])

#part[Conclusions]

+ Separating the code into ui, service, repository and persistence packages made each rule testable at the right level. The same services passed ten tests with in-memory repositories and twenty-two with SQLite, without a single change.
+ The subclasses earn their place: besides the student rate they decide when to arrive and when bookings close. Keeping this behaviour beside pricing lets every form and service handle any Event uniformly.
+ Moving the venue into its own table removed a repeated, free-text room name and let the database enforce that an event fits its room and that a room is not double-booked.
+ The final seat is protected by the database, not by the screen. Twenty-four simultaneous buyers with their own connections bought exactly five seats in every run.
+ Role checks apply to both reads and changes on every call. The test that removed a manager’s scope showed that a check only at login would leave an open session with outdated permissions.

*Reproducing the demonstration.* Restart the application to get a fresh demo. Select *Participant* and reserve a student ticket for Printmaking studio. Sign out and choose *Administrator*: Figure 12 shows the result. Add an empty workshop. Sign out and select *Manager*, find the ticket by reference and cancel it. Compare the reports. Table 5 records the expected sequence from the automated walkthrough.

#tbl(caption: [Attendance and ticket value by role and action], table(
  columns: (44%, 13%, 13%, 13%, 17%),
  align: (left, right, right, right, right),
  table.header([Report and action], [Events], [Seats], [Occupancy], [Value]),
  [Administrator before booking], [34], [521], [11%], [€10,117.29],
  [Administrator after booking], [34], [522], [11%], [€10,137.29],
  [Manager after cancellation], [13], [112], [62%], [€2,389.49],
  [Administrator after cancellation], [35], [521], [11%], [€10,117.29],
))

The manager sees only workshops. In the full report the €20.00 increase disappears after cancellation, while the extra empty workshop remains.

*Limitations.* The application is a single-user desktop program with a local SQLite file; several copies may share the file, but it is not a server. It uses local time. Text search ignores case only for Latin letters, because SQLite’s LIKE does so. Ticket value represents confirmed reservations: the system does not process payments or verify student eligibility.

#references[
+ Liubinas, V. (2026). _Object-oriented programming practice_ [Slides and notes]. Vilnius University of Applied Sciences.
+ OWASP Foundation. (n.d.). #link("https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html#pbkdf2")[#emph[Password storage cheat sheet]]. OWASP Cheat Sheet Series.
+ SQLite. (n.d.-a). #link("https://www.sqlite.org/lang_createtrigger.html")[#emph[CREATE TRIGGER]].
+ SQLite. (n.d.-b). #link("https://www.sqlite.org/foreignkeys.html")[#emph[SQLite foreign key support]].
+ Vilnius University of Applied Sciences. (2022). #link("https://en.viko.lt/wp-content/uploads/sites/9/2022/10/GENERAL-REQUIREMENTS-FOR-WRITTEN-ACADEMIC-PAPERS.pdf")[#emph[General requirements for written academic papers]].
+ Vilnius University of Applied Sciences. (2026). _Practice assignment, description and evaluation_ [Course materials].
]

#heading(level: 2, numbering: none, outlined: false)[Reproducing the verification]

Open the project with JDK 21. Run #raw("mvnw test") and keep the desktop available while ScreenTest opens the JavaFX windows. #raw("-Dscreens=false") skips them; #raw("-Dscreenshots=true") also refreshes the illustrations in #raw("docs/images"). All tests use temporary databases. #raw("java docs/diagrams/Diagrams.java") redraws the five diagrams from code.

#heading(level: 2, numbering: none, outlined: false)[Project source code]

The base package is #raw("io.github.asturis.ersystem") with the subpackages model, exception, repository, persistence, service, ui, ui.page and ui.dialog. Start at Launcher.main and ReservationApp.start. To trace a ticket, follow ReservationDialog, BookingService.reserve and SqliteBookingRepository.reserve. The corresponding walkthrough is ScreenTest.walkthrough.

To inspect the stored data after a local booking, exit the application and open a copy of #raw(".ersystem/events.db") from your home folder in a SQLite viewer. The number in the confirmation reference is the id in bookings. Follow event_id to events and venues, and participant_id to users. Demo rows exist only in memory.

#if repository == "" [GitHub repository link pending publication.] else { link(repository) }

#annexes[
= Method reference

The tables list every public and protected method by package and class. Trivial getters of records and the constructors that only store their arguments are grouped in one row per class.

#let methods(caption, ..rows) = tbl(caption: caption, {
  set text(size: 10pt)
  set par(justify: false)
  table(columns: (36%, 64%), align: left, inset: 4pt,
    table.header([Class and method], [Purpose and result]), ..rows)
})

#methods([Methods of the root package and the exception package],
  table.cell(colspan: 2)[*Launcher, ReservationApp, AppLog*],
  [Launcher.main], [Plain main class that starts ReservationApp, so a jar starts without the JavaFX launcher check.],
  [ReservationApp.init], [Opens #raw("~/.ersystem/events.db") and checks whether the administrator must be created.],
  [ReservationApp.start], [Shows the sign-in screen, or an alert with the reason when the database could not be opened.],
  [ReservationApp.services], [Builds Services for one database and subscribes the audit log to booking notices.],
  [ReservationApp.show], [Shows the sign-in or setup screen for a database; also used by ScreenTest.],
  [ReservationApp.stop], [Closes the local and demo databases after pending work.],
  [AppLog.writeTo], [Sends log records to two rotating files in the given folder.],
  table.cell(colspan: 2)[*ReservationException and subclasses*],
  [ReservationException(message, cause)], [Base of the expected failures; the message is safe to show to the user.],
  [ValidationException], [Rejected input; the form stays open for correction.],
  [AccessDeniedException], [The signed-in user may not perform the action.],
  [ConflictException], [The data changed or a database rule refused the write (full event, busy venue, duplicate).],
  [StorageException], [The database could not be read or written; keeps the JDBC cause for the log.],
)

#methods([Methods of the model package],
  table.cell(colspan: 2)[*Event (abstract, sealed) and its nested types*],
  [Event(details, sales, kind)], [Rejects a capacity above the type limit, above the venue’s seats or below the seats sold.],
  [details, sales, kind, id, title], [Return the stored values.],
  [studentPercent (abstract)], [Student rate of the subclass: 80, 50 or 90.],
  [recommendedArrival (abstract)], [Suggested arrival time for this type of event.],
  [bookingDeadline (abstract)], [Last moment at which a booking is accepted.],
  [closedMessage (abstract)], [Message shown after the deadline.],
  [bookable(now), bookable()], [True before the deadline and while seats remain.],
  [requireBookable], [Throws ValidationException or ConflictException when the event is closed or full.],
  [requireUpcoming], [Throws ValidationException when the event has started.],
  [price(ticket)], [Ticket price in cents; the student price is rounded half up.],
  [available, occupancyPercent], [Free seats and booked seats as a rounded percentage.],
  [withDetails(changed)], [Copy of the event with new details and the same sales.],
  [Details(…)], [Record of the editable values; rejects an empty title, a duration outside 1–1,440 minutes and a price outside €0–€10,000.],
  [Details.end, Details.overlaps], [End time, and whether two time slots overlap (back-to-back slots do not).],
  [Sales(booked, revenue)], [Seats sold and their value, read from the bookings table.],
  [Kind.maxCapacity, Kind.create], [Seat limit of the type, and factory that builds the matching subclass.],
  [Ticket.toString, Kind.toString], [Labels shown in the interface.],
  table.cell(colspan: 2)[*Workshop, Lecture, Concert*],
  [Workshop], [80% student rate; arrive 10 min early; bookings close 2 h before the start.],
  [Lecture], [50% student rate; arrive at the start; bookings close 15 min after the start.],
  [Concert], [90% student rate; arrive 15 min early, or 30 min above 300 seats; bookings close at the start.],
  table.cell(colspan: 2)[*User (abstract, sealed), Staff, Administrator, Manager, Participant*],
  [User.of], [Factory: builds the subclass for a stored role and scope.],
  [User.normalizeEmail], [Trims and lower-cases an email and checks its form.],
  [id, firstName, lastName, name, email, login], [Return the stored values; name joins first and last name.],
  [signInName], [The login, or the email for the administrator, who has no login.],
  [role, areas (abstract)], [Role of the account and the menu areas it may open.],
  [canBook, staff (abstract)], [Whether the account may hold tickets and whether it is staff.],
  [manages(kind) (abstract)], [Whether the account may edit events of a type.],
  [administrator, scope, label], [Administrator flag, assigned type of a manager, and the text shown in the sidebar.],
  [equals, hashCode], [Compare every stored field and the class, so a changed role is a different user.],
  [Staff.canBook, Staff.staff], [Final answers for all staff: no tickets, staff menu.],
  [Administrator], [Manages every type; areas include Accounts, Speakers and Venues.],
  [Manager], [Requires a scope; manages only that type.],
  [Participant], [May book; manages nothing; areas are Events and My bookings.],
  table.cell(colspan: 2)[*Records and helpers*],
  [Booking.reference], [Confirmation reference such as ER-00042.],
  [Venue(id, name, seats)], [Rejects an empty name and a size outside 1–5,000 seats.],
  [Speaker(id, name)], [Rejects an empty name or one over 80 characters.],
  [BookingNotice.describe], [One-line text of a notice; implemented by BookingConfirmed, BookingCancelled and EventSoldOut.],
  [Money.format, Money.plain], [Amount in cents as “€12.50” for the screen and “12.50” for CSV.],
  [Area.toString], [Menu label of an area.],
)

#methods([Methods of the repository package (interfaces and query records)],
  table.cell(colspan: 2)[*AccountRepository*],
  [needsAdmin, createAdmin], [Whether the administrator is missing, and creates it.],
  [authenticate(login, password)], [The account whose login or administrator email and password match.],
  [findById, findByEmail], [One account, if present.],
  [find(AccountQuery)], [Accounts matching the text and role, filtered in SQL.],
  [loginTaken(login, exceptId)], [Whether another account already uses a login.],
  [save(user, password), changePassword, delete], [Insert or update an account, replace a password, remove an account.],
  table.cell(colspan: 2)[*EventRepository, SpeakerRepository, VenueRepository*],
  [EventRepository.find(EventQuery)], [Events of the given types matching the text, optionally only those with free seats.],
  [EventRepository.findById, overlapping], [One event, and the events that share its venue or speaker at an overlapping time.],
  [save, delete (all three)], [Insert when the id is 0, otherwise update; delete.],
  [SpeakerRepository.find, VenueRepository.find], [Speakers or venues whose name contains the text.],
  table.cell(colspan: 2)[*BookingRepository*],
  [find(viewer, BookingQuery)], [Bookings the viewer may see, matching the text and ticket type.],
  [findById(viewer, id)], [One booking if the viewer may see it.],
  [reserve(participant, event, ticket)], [Inserts a booking only if the stored offer equals the displayed one; returns its id.],
  [seatsLeft, cancel], [Free seats of an event, and removes a booking.],
  table.cell(colspan: 2)[*Query records*],
  [EventQuery.all, withKinds], [Query without filters, and a copy limited to the types a user may see.],
  [BookingQuery.all, AccountQuery.all], [Queries without filters.],
)

#methods([Methods of the persistence package],
  [SqliteDatabase(url\[, demo\])], [Opens the file, enables foreign keys and the busy timeout, creates the schema and optional demo data in one transaction, and refuses other schema versions.],
  [repositories, close], [The five SQLite repositories, and closes the connection.],
  [update, insert, query], [Run one parameterized statement; constraint errors become ConflictException, other errors StorageException.],
  [contains, placeholders], [LIKE pattern with escaped wildcards, and a list of “?” for IN clauses.],
  [translate], [Maps SQLite error codes and trigger messages to the domain exceptions.],
  [Schema.create], [Creates the seven tables, indexes and triggers and fills the reference tables.],
  [Passwords.encode, matches], [PBKDF2-HMAC-SHA256 hash with a random salt, and constant-time check.],
  [DemoData.populate, Keys.generate], [Fills the demo database, and creates random demo passwords.],
  [SqliteAccountRepository.read], [Builds a User subclass from a row.],
  [SqliteEventRepository.read], [Builds an Event subclass with its venue, speaker and sales from a row.],
  [Sqlite\*Repository], [Implement the methods of their interfaces with the SQL described in Chapter 1.3.],
)

#methods([Methods of the service package],
  table.cell(colspan: 2)[*AccountService*],
  [needsAdmin, setup], [Whether setup is needed, and creates the administrator only if none exists.],
  [login, logout, current], [Signs in and replaces the session, signs out, and returns the session user.],
  [signedIn], [Reloads the session user from the database; throws if signed out or removed.],
  [requireAdmin, requireStaff], [Return the user or throw AccessDeniedException.],
  [register], [Creates a participant and returns the generated login.],
  [manageAccount], [Administrator only: creates or edits an account and its role; returns the login.],
  [changePassword], [Checks the current password before storing the new one.],
  [find, delete], [Administrator only: searches accounts; deletes any account except the administrator.],
  table.cell(colspan: 2)[*EventService, SpeakerService, VenueService, ReportService*],
  [EventService.find, findAll], [Events of the types the user may see; participants see only bookable events.],
  [EventService.save], [Checks the manager’s scope and the start time, names a venue or speaker clash, then stores.],
  [EventService.delete], [Checks the scope, then deletes an event without bookings.],
  [SpeakerService, VenueService: find, save, delete], [Staff may search; only the administrator may change.],
  [ReportService.report(kind, text), report()], [AttendanceReport over the events the staff member manages.],
  table.cell(colspan: 2)[*BookingService, AttendanceReport, Services*],
  [BookingService.subscribe], [Registers a BookingListener and returns the action that removes it.],
  [BookingService.find, findAll], [Bookings visible to the user, filtered by text and ticket type.],
  [BookingService.reserve], [Checks the role and deadline, stores the booking and publishes BookingConfirmed and, for the last seat, EventSoldOut.],
  [BookingService.cancel], [Checks visibility and the start time, releases the seat and publishes BookingCancelled.],
  [BookingListener.onNotice], [Called after every successful booking change.],
  [AttendanceReport.seats, cents, occupancyPercent], [Totals over the rows; occupancy is booked seats over all seats.],
  [AttendanceReport.toCsv], [RFC 4180 CSV with a total row; cells starting with = + - \@ are neutralized.],
  [Services(repositories)], [Creates the six services around one AccountService.],
)

#methods([Methods of the ui, ui.page and ui.dialog packages],
  [Page.description, render], [Subtitle of a page, and draws it into the workspace.],
  [ListPage.render, reload], [Builds the search box, filter, table and buttons; reloads in the background and ignores outdated results.],
  [ListPage.load, defineColumns, searchPrompt (abstract)], [Supplied by each page: rows for the search, the columns and the prompt.],
  [ListPage.filterOptions, toolbarActions, rowActions, header, shown], [Optional hooks for the filter, buttons, a header above the table and the shown rows.],
  [ListPage.column, tagColumn, button, forSelected, confirm], [Helpers for text and coloured columns, buttons, row actions and confirmations.],
  [EventsPage, BookingsPage, SpeakersPage, VenuesPage, AccountsPage, ReportPage], [Each implements load and defineColumns for one area; ReportPage adds the four totals and CSV export.],
  [FormDialog.open], [Shows the form, runs prepare in the background, keeps the form open on an error and calls succeeded.],
  [FormDialog.title, action, fields, prepare (abstract)], [Supplied by each dialog.],
  [FormDialog.succeeded, caption], [Optional hook after a save, and a field label.],
  [AccountDialog, AccountDialog.registration], [Administrator account form, and the participant registration form.],
  [EventDialog.open], [Loads speakers and venues, then shows the event form.],
  [PasswordDialog, SpeakerDialog, VenueDialog, ReservationDialog], [Change password, speaker, venue and reservation forms.],
  [Inputs.whole, time, cents], [Parse a number, an HH:mm time and a euro amount, naming the field on error.],
  [LoginView.show], [Setup form on first run, otherwise sign-in with the demo buttons.],
  [Workspace.navigate], [Shows the sidebar for the user’s areas and opens one page.],
  [FxJobs.submit, run, query], [Run a write with the window disabled, or a search without blocking, on the worker thread.],
  [FxJobs.busy, stop], [Whether work is pending, and closes the database after it.],
  [Dialogs.explain], [User message of an exception; unexpected errors get a generic text and go to the log.],
  [Dialogs.create, message, confirm, style], [Create styled dialogs, information and yes/no questions.],
  [Ui.label, spacer, date, when], [Small layout and date-formatting helpers.],
)
]
