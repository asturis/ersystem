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

A workshop has one place left. Two participants see it before either confirms. If both forms simply subtract one from the displayed number, both people may receive a ticket. The same problem arises when an organizer changes a price after a participant has opened the form. Which price should the system record?

ERSystem treats a confirmed booking as the evidence that a seat was taken. The participant’s reference, the manager’s roster and the administrator’s figures all come from that record. This report follows one student ticket through those three views.

*Aim.* To develop a Java 21 desktop application that keeps the event schedule, personal reservations and attendance report consistent across three access levels.

*Objectives.*

+ Model the capacity limits and prices of workshops, lectures and concerts.
+ Preserve registration integrity when users edit, book or cancel an event.
+ Provide separate workflows for administrators, managers and participants.
+ Verify the rules with automated tests and a graphical walkthrough.

*Methods.* The work combines use-case analysis, object modelling, relational database design, boundary tests and simulated database failures. The event types follow Topic 07 of the practice presentation (Liubinas, 2026, slide 25). The assignment specifies three access levels (Vilnius University of Applied Sciences, 2026). Figure 1 shows the principal actions at each level. The report follows the university’s guidelines for written academic papers (Vilnius University of Applied Sciences, 2022).

#diagram("use", [Main use cases by access level])

= System design
== Architecture and responsibilities

Figure 2 traces a reservation from the JavaFX form to SQLite. Forms.reserve displays a price for the selected ticket. ReservationService checks the participant’s role and the event time. SqliteRepository sends a parameterized statement through JDBC. Only a successful write returns the reference shown to the participant.

#diagram("architecture", [Layer dependencies and persistence interfaces])

*Dependency inversion.* ReservationService receives three interfaces through its constructor. AccountRepository handles identities, ScheduleRepository handles events and speakers, and BookingRepository handles tickets. ReservationApp supplies one SqliteRepository per workspace. A change to a JDBC query therefore stays outside the service and the forms.

*Single responsibility.* Workspace builds the menu for the signed-in role. DirectoryViews defines the columns and filters. ReportView calculates occupancy. The service enforces permissions even when an operation is invoked directly in a test.

*Threading and shutdown.* The launcher opens the local database in init. FxJobs.submit runs JDBC operations and password hashing on one worker. JavaFX Task handlers restore the controls and display results on the UI thread. On exit, stop queues connection closure after pending work.

*Startup failures.* If opening the file fails, start displays a standard alert and exits. A missing stylesheet leaves the default JavaFX controls available, including the error dialog.

#pagebreak()
== Classes and object-oriented behaviour

*Encapsulation.* Event keeps its category and immutable Details in private final fields. The Details constructor rejects a missing speaker, an invalid duration or capacity below confirmed attendance. An edit creates a new object, so a failed validation leaves the displayed event unchanged.

#diagram("classes", [Core classes, associations, inheritance and interface implementation])

*Inheritance and abstraction.* The sealed abstract class Event defines price and available for every event. Event.Kind.create calls the registered constructor. Workshop accepts up to 30 seats, Lecture up to 300 and Concert up to 2,000. These are project limits. The editor displays the limit for the selected category.

*Polymorphism.* The same call to price dispatches to the subtype’s studentPercent method. A student pays 80% for a workshop, 50% for a lecture and 90% for a concert. Event.price uses this expression for student tickets.

#align(center)[#raw("(data.cents() * studentPercent() + 50) / 100")]

Adding 50 before integer division rounds a half cent up. A €10.01 lecture gives 500.5 cents, rounded to €5.01. Both the preview and the insert use this calculation. A standard ticket keeps the full price.

#pagebreak()
== Relational model and integrity

The SQLite file contains five tables. A speaker may present several events. Each booking connects one participant to one event and one ticket type. Users and events thus have a many-to-many relationship through bookings. Figure 4 gives the keys and cardinalities.

#diagram("er", [Entity relationships and uniqueness constraints])

*Normalization.* The users table holds each email once. An event refers to one speaker by key, so a name correction needs one update. The booking links a participant, event and ticket type. Its price describes that particular agreement. Replacing it with the event’s current price would change the value of previously issued tickets.

*Integrity.* A unique event and participant pair prevents duplicate seats. Foreign keys block deletion of a speaker with scheduled events or a user with tickets. Two triggers check seat availability on insertion and reject capacity reductions below attendance. A separate pair checks schedule overlaps on insertion and update.

*Query design.* A left join keeps events with no bookings. Counting the booking identifier gives zero for these events. Counting all joined rows would give one. Coalescing an empty sum to zero keeps a free or empty event in the report. Seat availability is capacity minus that count. SqliteRepository.events groups by event ID and calculates the two quantities in one query.

#align(center)[#raw("count(b.id) booked, coalesce(sum(b.price),0) revenue")]

= Implementation and verification
== Main methods and decisions

*Account creation and login.* ReservationService.setup uses a conditional insert to create the first administrator only once. Registering through the public form always creates a participant. The administrator uses manageAccount to assign one category to a manager. The organizer flag identifies the administrator. Other users without an assignment are participants. Passwords.encode derives a 256-bit hash with PBKDF2-HMAC-SHA256, 600,000 iterations and a random 16-byte salt. Passwords.matches verifies the submitted secret.

*Authorization.* The signedIn method compares the session with the stored account. If an administrator revokes a manager’s scope, the next protected operation fails. Before an edit, requireManaged checks both the saved event and its proposed type. Otherwise a workshop manager could claim a concert by submitting it as a workshop. The bookings query limits rows by user or category. The cancel method retrieves the visible booking again before releasing a seat.

*Scheduling.* Forms.eventEditor converts the euro amount to integer cents with BigDecimal. Details.overlaps compares each start with the other event’s end. A session from 23:30 to 01:00 blocks the same venue or speaker at 00:30. A session starting at 01:00 is valid. The service checks every category while keeping other managers’ schedules private.

*Confirmation.* ReservationService.reserve checks the role, time and displayed availability. SqliteRepository.reserve uses an INSERT with a SELECT that matches the stored title, venue, speaker, type, start, duration and price. If any value has changed, zero rows qualify. The participant must reopen the offer. If two people saw the last seat, the capacity trigger decides which insert succeeds. Only the successful insert produces a confirmation.

*Dialog behaviour.* Dialogs.create attaches each modal form to its owner. Forms.form consumes the submit action so invalid input stays visible. During a save it disables the form to prevent a second submission. After a successful write, the dialog closes and the table refreshes. Deletion and cancellation require a separate confirmation.

*Recovery.* SqliteRepository.migrate reads the schema version. Version four adds duration and overlap checks. Initialization commits the schema, version and any demo rows together. On failure it rolls back and closes the connection. SQLite result codes distinguish conflicts from storage failures. Dialogs.explain supplies a message for the user while technical details go to standard error.

#pagebreak()
== Verification and results

On Java 21, all 20 JUnit 5 tests passed with no failures, errors or skipped tests. ReservationTest contains 19 domain and SQLite tests. ScreenTest drives the JavaFX controls using disposable databases.

*Pricing and limits.* The pricingAndLimits test applied three student rates to 1,001 cents. The workshop, lecture and concert returned 801, 501 and 901 cents respectively. A workshop accepted 30 seats and rejected 31. After a price edit, the eleven existing Bookbinding tickets still totalled €193.29.

*Competing requests.* Two participants submitted the same one-seat snapshot in sequence. The second insert failed even though the old snapshot indicated availability. Changing only the price or duration also invalidated an open offer. An overnight overlap failed both through the service and in a direct database write. A slot starting at the previous end succeeded.

*Access control.* A participant could neither retrieve nor cancel another user’s booking. The workshop manager could edit a workshop price but could not edit a lecture or cancel a concert ticket. After reassignment in a second session, the original manager session lost access to both lists.

*Migration and rollback.* A test trigger aborted the first sample booking. The database remained at version zero with no users or events. A separate version-three fixture retained all 78 bookings worth €1,389.69 after upgrade. Every existing event received a 60-minute duration.

*Interface regression.* Initially the availability filter still showed twelve events when selected before the control finished rendering. Listening to the selected value directly fixed the problem. ScreenTest now expects eleven rows because Wheel throwing is full. It also checks password confirmation, registration, booking, cancellation and both staff reports.

*Account isolation.* A fresh local database accepted one administrator and refused a second setup attempt. The demo participant could not sign in locally. A second Sam received sam2 and kept that login after an edit. A wrong current password prevented a password change.

*Scope.* The last-seat test simulates two stale views deterministically. It does not measure throughput under concurrent load.

= User manual
== Starting the program and signing in

*Task.* Set up a local schedule or use the sample data to reserve a ticket, find it in the staff roster and verify the resulting attendance figures.

Open the project folder in IntelliJ IDEA, load pom.xml as a Maven project, select JDK 21 and run *ERSystem*. Maven downloads missing dependencies on the first build. The program stores local records in the user’s home folder under #raw(".ersystem/events.db").

#let access-card(file) = box(width: 100%, height: 6.7cm, clip: true)[
  #place(center + horizon, image("../images/" + file + ".png", width: 230%))
]
#fig(grid(columns: (1fr, 1fr), gutter: 9pt, access-card("setup"), access-card("login")),
  caption: [First launch and subsequent sign-in, with demo shortcuts below])

*Demo.* Select *Participant* for Sam, *Manager* for Morgan or *Administrator* for the full schedule. No typing is required. Choose *Sign out* to switch roles. All three roles share a temporary in-memory database with randomly generated credentials. Restarting restores the samples. Demo actions leave the local database unchanged.

*Local workspace.* On first launch, enter an administrator email and a password of at least eight characters. Repeat it and select *Create administrator*. Add a speaker before scheduling the first event. For later access use the email, password and *Sign in*.

*Participant registration.* Sign out and select *Create participant account*. Enter both names, a unique email and the chosen password twice. The login uses the first name in lowercase. If sam is taken, the next Sam receives sam2. Use the displayed login. Passwords are case-sensitive.

*Manager access.* Ask the administrator for the login shown in *Accounts* and the initial password. Sign in, choose *Change password*, enter the current password and confirm a new one of at least eight characters.

#pagebreak()
== Reserving and cancelling a ticket

Choose *Participant*. In *Events*, search by title, speaker or venue. Select *Seats available* to exclude full sessions. Clear the search and select Printmaking studio as shown in Figure 6. The seat column shows the number remaining followed by the total capacity.

#let detail(file, height, caption) = fig(
  box(width: 100%, height: height, clip: true)[
    #place(center + horizon, move(dx: -1.65cm, dy: if file == "events" { 1.16cm } else { 0.8cm }, image("../images/" + file + ".png", width: 119%, height: 12.69cm)))
  ], caption: caption)
#detail("events", 5.8cm, [Participant schedule with a selected workshop])

Select *Reserve a seat*. Choose Student to reduce the €25.00 price to €20.00. Check the date, duration and venue before pressing *Confirm reservation*. Figure 7 shows the price preview and the resulting reference.

#fig(grid(columns: (1fr, 1fr), gutter: 9pt,
  image("../images/reserve.png", width: 100%), image("../images/confirmed.png", width: 100%)),
  caption: [Student ticket selection and registration confirmation])

Open *My bookings* and search for the new reference. In a fresh demo the first new ticket is *ER-00079*. Sign out with the ticket in place for Figure 11. To release a seat, select a future ticket and confirm *Cancel booking*.

If the offer has changed, reopen *Events* to review the new details.

#pagebreak()
== Managing an assigned category

Choose *Manager*. Morgan manages four workshops. Open *Bookings* and search for Sam’s reference. The roster shows the participant, email, ticket type and agreed price. Only workshops contribute to Morgan’s report.

#shot("manager", [Workshop manager’s schedule], w: 87%)

#fig(grid(columns: (40%, 1fr), gutter: 16pt,
  image("../images/editor.png", width: 100%),
  block({
    set align(left)
    set par(first-line-indent: 0pt, justify: false, leading: .55em)
    [For the totals in Figure 11, first sign out and check the administrator’s report. Then return as manager.

    Choose *+ Add event*. Enter a title and select an existing speaker.

    Enter a venue, a future date and a time in 24-hour format. Set the duration (1–1,440 minutes), seats and price. Press *Save event*.

    To change a price, select the event and choose *Edit event*. Existing tickets retain their agreed amounts. Delete only events without bookings.

    Find Sam’s reference in *Bookings*, select the row and confirm *Cancel booking*.]
  })), caption: [Event editor and scheduling procedure])

For page 14, add one empty workshop. If a room or speaker is busy, change the time in the open form and save again.



#pagebreak()
== Administering accounts and speakers

Select *Administrator* and open *Accounts*. Choose *+ Add account*. Enter both names and a unique email, select a role and confirm a password. For a manager, choose the assigned event type as shown in Figure 10. Give the user the login shown in *Accounts*. In *Edit account*, leave both password fields blank to preserve the existing password.

#fig(grid(columns: (33%, 1fr), gutter: 12pt,
 image("../images/account.png", width: 100%), image("../images/validation.png", width: 100%)),
 caption: [Manager assignment and validation of a missing speaker name])

In *Speakers*, choose *+ Add speaker*, enter the name and save. To remove a speaker, reassign their events first. In *Events*, the administrator can edit all three categories. Open *Report* before adding a workshop or cancelling Sam’s ticket.

#detail("report", 6.45cm, [Administrator’s report after one additional student booking])

#part[Conclusions]

+ One Event hierarchy supports the three capacity limits and student prices. The same method produces the preview and the price stored in cents. Testing a half-cent result demonstrated why the rounding rule matters.
+ The booking record keeps availability, attendance and ticket value consistent. A unique constraint prevents a second ticket for the same participant. A trigger protects the final seat when two participants rely on an outdated view.
+ The role checks apply to both reads and changes. The test that removed a manager’s scope showed that checking a role only at login would leave an existing session with outdated permissions.
+ A failed sample insert rolled back the schema change and the data together. The separate upgrade test showed that adding a duration preserved the original ticket values.

*Interpreting the demonstration.*

The fresh demo begins with 12 events, 11 speakers and 78 bookings worth €1,389.69. Sam’s €20.00 student ticket raises the total to 79 bookings worth €1,409.69, as shown in Figure 11. Printmaking studio has one of 16 seats booked. ReportView.render rounds 6.25% occupancy to 6%.

The automated walkthrough then adds an empty workshop and cancels Sam’s ticket through the manager’s roster. Morgan sees five workshops, 26 tickets and €606.09. The administrator sees 13 events, 78 tickets and €1,389.69. The ticket value returns to its starting amount while the new workshop remains. This demonstrates that the report counts events independently of sales.

*Limitations.* The application uses local time and loads lists into memory. For larger schedules the next step would be to filter results in SQLite and return one page at a time. It records confirmed ticket value, without processing payments or checking student eligibility. Existing accounts retain their passwords during an upgrade. Use *Change password* in the local sidebar to replace any previously shared password.

#references[
+ Liubinas, V. (2026). _Object-oriented programming practice_ [Slides and notes]. Vilnius University of Applied Sciences.
+ Vilnius University of Applied Sciences. (2022). #link("https://en.viko.lt/wp-content/uploads/sites/9/2022/10/GENERAL-REQUIREMENTS-FOR-WRITTEN-ACADEMIC-PAPERS.pdf")[#emph[General requirements for written academic papers]].
+ Vilnius University of Applied Sciences. (2026). _Practice assignment, description and evaluation_ [Course materials].
]

#heading(level: 2, numbering: none, outlined: false)[Reproducing the verification]

Open the project with JDK 21. In IntelliJ IDEA, run ReservationTest for the domain and SQLite checks. For the complete run, open the Maven tool window, choose *Execute Maven Goal* and enter #raw("package -Dscreens=true"). Keep the desktop available while ScreenTest opens the JavaFX windows. The walkthrough refreshes the illustrations in #raw("docs/images"). Both suites use temporary databases.

#heading(level: 2, numbering: none, outlined: false)[Project source code]

The main package is #raw("io.github.asturis.ersystem"). Start at Launcher.main and ReservationApp.start. To trace a ticket, follow Forms.reserve, ReservationService.reserve and SqliteRepository.reserve. The corresponding walkthrough is ScreenTest.walkthrough.

To inspect the stored data after a local booking, open a copy of the closed database in a SQLite viewer. Match the numeric part of the confirmation to the id in bookings. Follow event_id to events and participant to users. For a €20.00 ticket, the price column contains 2000. Demo rows exist only in memory.

#if repository == "" [GitHub repository link pending publication.] else { link(repository) }
