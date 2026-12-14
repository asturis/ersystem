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

A workshop has one place left. Two participants can open the same offer before either confirms. Meanwhile, an organizer can change the price. A correct reservation system must decide who gets the place, preserve the agreed amount and show the same result in the personal ticket, staff roster and attendance report.

*Aim.* To develop a Java 21 desktop application that keeps the event schedule, personal reservations and attendance report consistent across three access levels.

*Objectives.*

+ Model the capacity limits and prices of workshops, lectures and concerts.
+ Preserve registration integrity when users edit, book or cancel an event.
+ Provide separate workflows for administrators, managers and participants.
+ Verify the rules with automated tests and a graphical walkthrough.

*Methods.* The work combines use-case analysis, object modelling, relational database design, boundary tests and simulated database failures. The event types follow Topic 07 of the practice presentation (Liubinas, 2026, slide 25). The assignment specifies three access levels (Vilnius University of Applied Sciences, 2026). Figure 1 shows the principal actions at each level. The report follows the university’s guidelines for written academic papers (Vilnius University of Applied Sciences, 2022).

#diagram("use", [Main use cases by access level])

*Assignment.* Topic 07, event and conference registration: an Event base class with Workshop, Lecture and Concert subtypes that differ in capacity limits and pricing, with participants, speakers, ticket types and registration confirmation. The common requirements are at least four to five database tables, a hierarchy of three or more classes, at least one programming interface, four dialog forms, persistent storage, roles with login, CRUD, search and filtering, a report and input validation (Liubinas, 2026, slides 12, 13 and 25). Table 1 shows where each requirement is met.

#tbl(caption: [Assignment requirements and their implementation], table(
  columns: (30%, 70%),
  table.header([Requirement], [Implementation in ERSystem]),
  [4–5 tables], [users, speakers, events, ticket_types and bookings, with primary and foreign keys],
  [3+ class hierarchy], [Event → Workshop, Lecture, Concert; User → Administrator, Manager, Participant; ReservationException → AccessDenied, Conflict, StorageException],
  [Interfaces], [AccountRepository, ScheduleRepository, BookingRepository, BookingListener, sealed User and BookingNotice],
  [4 dialog forms], [Account, change password, speaker, event and reservation forms],
  [Roles and login], [Administrator, manager per event type and participant; generated logins; PBKDF2 hashes],
  [CRUD], [Events, speakers, accounts and bookings],
  [Search and filtering], [Text search with type, role, ticket or availability filters on every list],
  [Report], [Occupancy and ticket value per event, totals and CSV export],
  [Validation], [Event.Details, form parsing, AccountService and database constraints],
  [Topic behaviour], [Capacity limit, student rate, arrival advice and booking deadline per event type; confirmation reference and booking notices],
))

= System design
== Architecture and responsibilities

Figure 2 follows a request from a JavaFX form to SQLite. The user interface captures the ticket selection. BookingService checks the participant and the event. SqliteBookingRepository submits a parameterized statement through the shared SqliteDatabase connection.

#diagram("architecture", [Layer dependencies and persistence interfaces])

*Dependency inversion.* ReservationService assembles three services for one workspace. AccountService receives AccountRepository, ScheduleService receives ScheduleRepository and BookingService receives BookingRepository. The latter two share the same AccountService. ReservationApp opens a SqliteDatabase and passes its three repositories to the services. None of the three services imports JDBC or JavaFX. ServiceTest replaces all three repositories with in-memory test doubles, which confirms that the services depend only on the interfaces.

*Single responsibility.* AccountService authenticates users and checks roles. ScheduleService checks assignments and timetable conflicts. BookingService controls confirmation and cancellation. SqliteDatabase owns the connection, migrations and error translation. SqliteAccountRepository, SqliteScheduleRepository and SqliteBookingRepository each contain the SQL for one interface. DemoData inserts the sample programme through the same interfaces. AttendanceReport derives totals from one authorized list and exports them as CSV. Event.occupancyPercent rounds each row. ReportView renders those results.

*Events and threading.* BookingService is an observable subject. Listeners implement BookingListener and register through subscribe, which returns an action that removes them again. After a successful write the service publishes a BookingNotice. This sealed interface has three record types: BookingConfirmed, BookingCancelled, and EventSoldOut, which reports the status change when the last seat is taken. Each notice describes itself. ReservationApp subscribes an audit logger, and the workspace shows the latest notice in the sidebar. A failing listener is logged and cannot undo a stored booking. FxJobs runs database calls on one worker. The JavaFX Task success handler also delivers BookingConfirmed to Forms.showConfirmation in the initiating window. Failed inserts follow the error handler and publish nothing.

*Lifecycle.* Initialization runs before the first window. If opening the file fails, start displays a standard alert and exits. Missing CSS leaves default controls available. On exit, stop queues connection closure after pending work.

#pagebreak()
== Classes and object-oriented behaviour

The abstract class Event encapsulates a category and immutable Details in private final fields. The constructor validates them before saving. Figure 3 shows which operations the services delegate.

#diagram("classes", [Core classes, associations, inheritance and interface implementation])

*Inheritance and polymorphism.* Event.Kind stores the database code, seat limit and constructor. Event enforces that limit and defines price. Each subclass supplies its own student rate and recommendedArrival. A workshop allows ten minutes for materials. A lecture uses its start time. A concert allows fifteen minutes for entry, or thirty when capacity exceeds 300. These are project recommendations. Each subclass also sets its own bookingDeadline. Workshop bookings close two hours before the start so materials can be prepared. Lectures admit latecomers, so registration stays open for 15 minutes after the start. Concert sales close at the start. BookingService calls requireBookable without knowing the type, and the participant event list hides events whose deadline has passed. Cancellation always closes at the start.

*Roles as types.* User is a sealed interface with three record implementations: Administrator, Manager and Participant. Each answers pages, canBook, manages and label itself. Workspace builds the menu from user.pages(), and BookingService refuses staff through canBook, so adding a role means adding one type rather than editing switch statements. The factory User.of selects the subtype from the stored administrator flag and manager assignment.

The form calls the same two methods on every Event. Students pay 80% for workshops, 50% for lectures and 90% for concerts. For a €10.01 lecture, the 50% rate gives 500.5 cents. Adding 50 before integer division by 100 rounds the result to €5.01.

#pagebreak()
== Relational model and integrity

The SQLite file contains five tables. A speaker may present several events. Each booking connects one participant to one event and one ticket type. Users and events thus have a many-to-many relationship through bookings. Figure 4 gives the keys and cardinalities.

#diagram("er", [Entity relationships and uniqueness constraints])

*Normalization.* The users table holds each email once. An event refers to one speaker by key, so a name correction needs one update. The booking links a participant, event and ticket type. Its price describes that particular agreement. Replacing it with the event’s current price would change the value of previously issued tickets. The ticket_types table is a reference table. Its foreign key restricts bookings.ticket to the values the application prices, Standard and Student, so a misspelt or retired category cannot be stored. Adding a category is one row plus a pricing rule in Event.price.

*Integrity.* A CHECK constraint requires positive capacity. NOT NULL makes the participant, event, ticket type and agreed price mandatory. UNIQUE prevents a second booking for the same participant and event. Foreign keys block deletion of a speaker with scheduled events or a user with tickets. Two triggers check seat availability on insertion and reject capacity reductions below attendance. Two more triggers reject overlapping use of a venue or speaker. Each connection enables foreign keys. A trigger can abort a conflicting statement (SQLite, n.d.-a, n.d.-b).

*Query design.* A left join keeps events with no bookings. Counting the booking identifier gives zero for these events. Counting all joined rows would give one. Coalescing an empty sum to zero keeps a free or empty event in the report. Seat availability is capacity minus that count. SqliteScheduleRepository.events groups by event ID and calculates the two quantities in one query.

#align(center)[#raw("count(b.id) booked, coalesce(sum(b.price),0) revenue")]

Table 2 shows rows from a new demo database. The Bookbinding student tickets store 1,516 cents, which is (1,895 × 80 + 50) / 100 with integer division. The administrator has no login and signs in with the email address. Morgan’s scope column makes the account a workshop manager.

#tbl(caption: [Sample rows from the events, bookings and users tables], table(
  columns: 6, align: left, inset: 4pt,
  table.header([events.id], [title], [kind], [start], [capacity], [cents]),
  [1], [Printmaking studio], [Workshop], [2026-12-19T16:00], [16], [2500],
  [5], [Wheel throwing], [Workshop], [2026-12-21T11:00], [8], [3200],
  [2], [Cities after dark], [Lecture], [2026-12-22T18:30], [120], [1000],
  table.header(level: 2, [*bookings.id*], [*participant*], [*event_id*], [*ticket*], [*price*], []),
  [32], [12], [7], [Student], [1516], [],
  [33], [13], [7], [Standard], [1895], [],
  table.header(level: 2, [*users.id*], [*name*], [*login*], [*organizer*], [*scope*], []),
  [1], [Administrator], [NULL], [1], [NULL], [],
  [3], [Morgan Vale], [morgan], [0], [Workshop], [],
))

= Implementation and verification
== Method responsibilities and failure handling

Table 3 follows the main operations from login to confirmation. AccountService.signedIn checks the stored role on each protected operation. ScheduleService checks the saved and proposed category so a manager cannot claim an event by changing its type.

#tbl(caption: [Selected methods and their observable effects], table(
  columns: (43%, 57%),
  table.header([Method], [Purpose and result]),
  [AccountService.setup], [Creates an administrator only if none exists.],
  [AccountService.register], [Creates a participant and returns a unique login.],
  [AccountService.login], [Verifies credentials and replaces the session.],
  [AccountService.manageAccount], [Checks administrator rights before assigning a role.],
  [ScheduleService.save], [Checks the existing and proposed scopes, then rejects room or speaker conflicts.],
  [Event.price], [Returns the agreed amount in integer cents.],
  [Event.recommendedArrival], [Calculates the suggested arrival for this event.],
  [BookingService.reserve], [Checks role and time, then returns BookingConfirmed after a successful insert.],
  [BookingService.subscribe], [Registers a BookingListener and returns its removal action.],
  [SqliteBookingRepository.reserve], [Matches the displayed offer and returns the new booking identifier.],
  [BookingService.cancel], [Rechecks visibility and time before releasing a seat.],
  [ScheduleService.report], [Builds an AttendanceReport for authorized staff.],
  [AttendanceReport.toCsv], [Exports the rows and totals as CSV with quoted cells.],
  [SqliteDatabase.migrate], [Applies outstanding schema changes by version.],
))

*Confirmation.* The insert requires a matching title, venue, speaker, price, category, start and duration. If the stored offer changed, the SELECT returns no row and the form stays open. A unique constraint prevents the same participant booking twice. The capacity trigger counts existing tickets at insertion, when a displayed seat count may already be stale.

*Credentials.* Passwords.encode uses a random 16-byte salt and a 256-bit PBKDF2-HMAC-SHA256 result. The 600,000 iterations follow the OWASP work factor for this algorithm (OWASP Foundation, n.d.). Passwords.matches compares the derived values.

*Exceptions.* ValidationException identifies a field to correct. AccessDenied blocks unauthorized actions. Conflict reports a changed offer or occupied room. StorageException retains the JDBC cause for diagnostics. Dialogs.explain presents a safe message and writes unexpected failures, with their stack traces, to the log. AppLog keeps two rotating files, #raw("ersystem-0.log") and #raw("ersystem-1.log"), in the #raw(".ersystem") folder. The same log records each booking notice as an audit trail. A failed submission leaves the modal form open for correction. Deleting an event with bookings is refused with the number of tickets to cancel first.

#pagebreak()

== Verification and results

On Java 21, all 36 JUnit 5 tests passed with no failures, errors or skipped tests. ReservationTest contains 22 domain and SQLite tests. ServiceTest contains 10 service tests that use in-memory repositories. ScreenTest contains 4 JavaFX tests using disposable databases: the full walkthrough, administrator setup, sign-in for each role and event-editor validation.

*Booking deadlines.* A workshop starting in 90 minutes refused a booking with the two-hour message. A lecture that had started five minutes earlier accepted one. A concert that had started refused it.

*Screens and login.* Mismatched setup passwords and a seven-character password kept the setup form open with the matching message. A wrong password showed “Incorrect login or password.” and stayed on the sign-in screen. The administrator, a lecture manager and a participant each saw only their own menu pages. In the event editor, 25:00 and a negative price produced field messages while the typed title stayed in place. The corrected form saved the event.

*Notifications and failures.* Taking the second of two seats published BookingConfirmed and then EventSoldOut. Cancelling published BookingCancelled. When the test repository raised a StorageException, the participant saw “Database busy. Please retry.”, and no booking or notice was produced. A listener that threw an exception was logged, and the booking was still stored. An unsubscribed listener received nothing.

*Report export.* A title containing a comma and quotation marks was quoted according to RFC 4180. A title starting with an equals sign was prefixed so that a spreadsheet does not run it as a formula. The last line contained the seat and value totals.

*Pricing and limits.* The pricingAndLimits test applied three student rates to 1,001 cents. The workshop, lecture and concert returned 801, 501 and 901 cents respectively. A workshop accepted 30 seats and rejected 31. After a price edit, the eleven existing Bookbinding tickets still totalled €193.29.

*Competing requests.* Two participants submitted the same one-seat snapshot in sequence. The second insert failed even though the old snapshot indicated availability. Changing only the price or duration also invalidated an open offer. The conditional insert compares the stored offer with the displayed one. An overnight overlap failed both through the service and in a direct database write. A slot starting at the previous end succeeded.

*Access control.* A participant could neither retrieve nor cancel another user’s booking. The workshop manager could edit a workshop price but could not edit a lecture or cancel a concert ticket. After reassignment in a second session, the original manager session lost access to both lists.

*Migration and rollback.* Initialization commits schema, version and sample data together. A test trigger aborted the first sample booking. The database remained at version zero with no users or events. A separate version-three fixture retained all 78 bookings worth €1,389.69 after upgrade. Every existing event received a 60-minute duration.

*Interface regression.* Initially the availability filter still showed twelve events when selected before the control finished rendering. Listening to the selected value directly fixed the problem. ScreenTest now expects eleven rows because Wheel throwing is full. It also checks password confirmation, registration, booking, cancellation and both staff reports.

*Account isolation.* A fresh local database accepted one administrator and refused a second setup attempt. The demo participant could not sign in locally. A second Sam received sam2 and kept that login after an edit. A wrong current password prevented a password change.

*Arrival and occupancy.* A workshop at midnight produced 23:50 on the previous day. A 300-seat concert allowed fifteen minutes for entry and a 301-seat concert allowed thirty. The JavaFX test verified 15:50 on the confirmation for a 16:00 workshop. The report test checked 0%, 6% and 100% occupancy and rejected a participant’s report request.

*Scope.* The last-seat test simulates two stale views deterministically. It does not measure throughput under concurrent load.

= User manual
== Access and participant reservations

*Topic 07. Event and conference registration.* Maintain participants, speakers and scheduled events. Offer standard and student tickets, enforce capacity and confirm each successful registration with a reference. Administrators control the full programme. Managers work within an assigned category. Participants manage their own tickets.

In IntelliJ IDEA open pom.xml, choose JDK 21 and run *ERSystem*. Enter an email and confirm a password of eight or more characters. Select *Create administrator*. Later, sign in with that email. Demo shortcuts open separate data that resets on exit.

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
    [*New participant.* Sign out and choose *Create participant account*. Enter both names, a unique email and a chosen password twice. Use at least eight characters.

    The first name becomes the login in lowercase. If sam is taken, the next Sam receives sam2. Use the displayed login and case-sensitive password. Choose *Change password* in the local sidebar to replace it.]
  })), caption: [Local sign-in and participant registration])

Search *Events* by title, venue or speaker. Filter by *Seats available*. Select a row and press *Reserve a seat*. Choose the ticket type, check the price and press *Confirm reservation*. Reopen *Events* if the offer changed. Workshop booking closes two hours before the start. Lectures accept registrations until 15 minutes after the start, and concerts until the start.

#fig(grid(columns: (1fr, 1fr), gutter: 9pt,
  image("../images/reserve.png", width: 88%), image("../images/confirmed.png", width: 100%)),
  caption: [Student ticket preview and confirmation with suggested arrival])

In *My bookings*, find the reference. Before the event starts, select the ticket and confirm *Cancel booking* to release the seat. The blue notice above your name repeats the latest confirmation or cancellation. It also reports when you took the last seat.

#pagebreak()
== Managing an assigned category

Use the login and initial password supplied by the administrator. The sidebar shows your assigned category. Figure 7 shows a workshop assignment. Select *Seats available* to see upcoming sessions with space.

#fig(crop("manager", 16.9cm, 240, 142, 942, 288),
  caption: [Manager’s workshop schedule with seat counts and standard prices])

#fig(grid(columns: (45%, 1fr), gutter: 13pt,
  image("../images/editor.png", width: 100%),
  block({
    set align(left)
    set par(first-line-indent: 0pt, justify: false, leading: .55em)
    [*Create.* Choose *+ Add event*. Enter the title and select a speaker. Ask the administrator to add any missing presenter.

    Enter a venue, a future local date, time in HH:mm format and a duration of 1–1,440 minutes. Enter the capacity and a price from €0 to €10,000. Press *Save event*.

    *Edit.* Select a row and *Edit event*. Existing tickets keep their original price. Capacity must cover all confirmed seats. Use *Delete* only for events without bookings.]
  })), caption: [Event editor with category-specific capacity validation])

*Scheduling conflicts.* Workshops allow 30 seats, lectures 300 and concerts 2,000. A session from 23:30 to 01:00 blocks the room and speaker at 00:30. A session starting at 01:00 is valid. Correct the field in the open form and save again.

*Roster and report.* Search *Bookings* by participant or reference and filter by ticket type. Before cancelling, check the event and participant. Confirm *Cancel booking*. Reopen *Report* to see updated occupancy and ticket value for your category.

#pagebreak()
== Administering accounts and speakers

Sign in with the administrator email. In *Accounts*, select *+ Add account*. Enter both names and a unique email. Choose *Participant* or a manager assignment and confirm a password. Give the user the login shown in *Accounts* and the initial password. A manager can sign in with that login and change the password.

#fig(grid(columns: (1fr, 1fr), gutter: 10pt,
  crop("account", 8cm, 15, 267, 390, 202, full: 421, tall: 566),
  image("../images/validation.png", width: 100%)),
  caption: [Manager assignment and the empty speaker name warning])

*Account changes.* Search by name or email and filter by role. In *Edit account*, leave both password fields blank to keep the current password. A participant with bookings cannot become a manager. The administrator account is protected from deletion.

*Speakers and events.* Open *Speakers*, select *+ Add speaker*, enter the name and save. Correct any warning in the same form. To rename a presenter use *Edit speaker*. Reassign linked events before deleting a speaker. An administrator can create and edit events in all categories using the form in Figure 8.

*Attendance.* Open *Bookings* to search the full roster or cancel a future ticket. Open *Report* for all categories. The three totals include events without bookings and tickets with a zero price. Press *Export CSV* and choose a file name to open the report in a spreadsheet. Managers can export the report for their category in the same way.

#fig(crop("report", 16.9cm, 241, 145, 941, 270),
  caption: [Administrator totals and the first three event rows])

#part[Conclusions]

+ A lookup table would suffice for three fixed discounts. The subclasses also calculate when to arrive. A concert uses capacity to choose an entry window, whereas a lecture uses its start time. Keeping this behaviour beside pricing lets the form handle every Event uniformly.
+ The booking record keeps availability, attendance and ticket value consistent. A unique constraint prevents a second ticket for the same participant. A trigger protects the final seat when two participants rely on an outdated view.
+ The role checks apply to both reads and changes. The test that removed a manager’s scope showed that checking a role only at login would leave an existing session with outdated permissions.
+ A failed sample insert rolled back the schema change and the data together. The separate upgrade test showed that adding a duration preserved the original ticket values.

*Reproducing the demonstration.* Restart the application to get a fresh demo. Select *Participant* and reserve a student ticket for Printmaking studio. Sign out and choose *Administrator*. Figure 10 shows the result. One seat out of 16 produces 6.25% occupancy, displayed as 6%.

Add an empty workshop as administrator. Sign out and select *Manager*. Find the ticket by reference and cancel it. Compare the manager’s report with the administrator’s report. Table 4 records the expected sequence from the automated walkthrough.

#tbl(caption: [Attendance and ticket value by role and action], table(
  columns: (48%, 15%, 14%, 23%),
  align: (left, right, right, right),
  table.header([Report and action], [Events], [Seats], [Value]),
  [Administrator before booking], [12], [78], [€1,389.69],
  [Administrator after booking], [12], [79], [€1,409.69],
  [Manager after cancellation], [5], [26], [€606.09],
  [Administrator after cancellation], [13], [78], [€1,389.69],
))

The manager sees only workshops. In the full report the €20.00 increase disappears after cancellation, while the extra workshop remains. The left join preserves that empty event.

*Limitations.* The application uses local time and filters lists in memory. Larger schedules would benefit from database-side filtering. Ticket value represents confirmed reservations. The system does not process payments or verify student eligibility.

#references[
+ Liubinas, V. (2026). _Object-oriented programming practice_ [Slides and notes]. Vilnius University of Applied Sciences.
+ OWASP Foundation. (n.d.). #link("https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html#pbkdf2")[#emph[Password storage cheat sheet]]. OWASP Cheat Sheet Series.
+ SQLite. (n.d.-a). #link("https://www.sqlite.org/lang_createtrigger.html")[#emph[CREATE TRIGGER]].
+ SQLite. (n.d.-b). #link("https://www.sqlite.org/foreignkeys.html")[#emph[SQLite foreign key support]].
+ Vilnius University of Applied Sciences. (2022). #link("https://en.viko.lt/wp-content/uploads/sites/9/2022/10/GENERAL-REQUIREMENTS-FOR-WRITTEN-ACADEMIC-PAPERS.pdf")[#emph[General requirements for written academic papers]].
+ Vilnius University of Applied Sciences. (2026). _Practice assignment, description and evaluation_ [Course materials].
]

#heading(level: 2, numbering: none, outlined: false)[Reproducing the verification]

Open the project with JDK 21. In IntelliJ IDEA, run ReservationTest for the domain and SQLite checks. For the complete run, open the Maven tool window, choose *Execute Maven Goal* and enter #raw("package -Dscreens=true"). Keep the desktop available while ScreenTest opens the JavaFX windows. The walkthrough refreshes the illustrations in #raw("docs/images"). Both suites use temporary databases.

#heading(level: 2, numbering: none, outlined: false)[Project source code]

The main package is #raw("io.github.asturis.ersystem"). Start at Launcher.main and ReservationApp.start. To trace a ticket, follow Forms.reserve, BookingService.reserve and SqliteBookingRepository.reserve. The corresponding walkthrough is ScreenTest.walkthrough.

To inspect the stored data after a local booking, exit the application and open a copy of #raw(".ersystem/events.db") from your home folder in a SQLite viewer. Match the numeric part of the confirmation to the id in bookings. Follow event_id to events and participant to users. For a €20.00 ticket, the price column contains 2000. Demo rows exist only in memory.

#if repository == "" [GitHub repository link pending publication.] else { link(repository) }
