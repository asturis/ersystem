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

A workshop has one place left. Two people may see that place before either confirms a ticket. The organizer needs a reliable answer about who got the seat, how much the ticket cost and whether a cancellation has released it. These questions motivated the design of the Event Reservation System.

*Aim.* To develop a Java desktop application that keeps the event schedule, personal reservations and attendance report consistent across three access levels.

*Objectives.*

+ Model the capacity limits and prices of workshops, lectures and concerts.
+ Preserve registration integrity when users edit, book or cancel an event.
+ Provide separate workflows for administrators, managers and participants.
+ Verify the rules with automated tests and a graphical walkthrough.

*Methods.* The work combines use-case analysis, object modelling, relational database design, boundary tests and simulated database failures. The event types follow Topic 07 of the practice presentation (Liubinas, 2026, slide 25). The practice assignment specifies three access levels (Vilnius University of Applied Sciences, 2026). Figure 1 shows the principal actions at each level.

#diagram("use", [Main use cases by access level])

= System design
== Architecture and responsibilities

The interface uses JavaFX controls and modal forms. A participant selects a row, chooses a ticket type and confirms the price. The form passes the selected event and ticket type to ReservationService. The service checks the session, start time and available seats. Only then does the repository attempt a database write. Figure 2 identifies where these decisions take place.

#diagram("architecture", [Layer dependencies and persistence interfaces])

ReservationApp injects the same SqliteRepository through three interfaces. AccountRepository manages identities, ScheduleRepository maintains events and presenters, and BookingRepository handles reservations. The service can use a test implementation of any one contract without importing JDBC.

The launcher opens the local database in init. Forms read controls on the JavaFX thread. FxJobs.submit queues database work and password hashing on one worker. JavaFX Task handlers restore the controls and display results on the application thread. Closing the last window invokes stop, which queues connection closure behind pending work.

The separate demo uses an in-memory connection and random credentials. The program loads lists into memory for filtering, which limits the size of the schedules it can handle comfortably.

#pagebreak()
== Classes and object-oriented behaviour

An event combines immutable details with rules specific to its category. Details holds the venue, start, duration, speaker, price and capacity. The constructor rejects missing fields and invalid amounts. Each subclass passes a category with a seat limit to the base constructor. Figure 3 shows the hierarchy and the path from a booking to the corresponding user and event.

#diagram("classes", [Core classes, associations, inheritance and interface implementation])

A workshop accepts up to 30 people, a lecture 300 and a concert 2,000. These project limits make it possible to demonstrate different rules for the same form. Event.Kind.create calls the constructor registered for that category. The editor never needs a separate pricing branch for each class.

When the form calls price on an Event, the object supplies its own student percentage. The student pays 80% for a workshop, 50% for a lecture and 90% for a concert. Standard tickets use the full price. An €18.95 workshop therefore costs a student €15.16. Both the price preview and the database insert call the same method.

#pagebreak()
== Relational model and integrity

The SQLite file contains five tables. A speaker may present several events. Each booking connects one participant to one event and one ticket type. Users and events thus have a many-to-many relationship through bookings. Figure 4 gives the keys and cardinalities.

#diagram("er", [Entity relationships and uniqueness constraints])

The users table stores contact data once. The organizer flag identifies the administrator. For other users, an assigned scope identifies a manager and an empty scope identifies a participant. A check constraint prevents assigning a management scope to the administrator. A unique index protects generated logins. Duplicate first names receive numeric suffixes. Legacy accounts can use their email when the login field is null.

Events refer to speakers by identifier. Renaming a speaker updates every schedule view. Version four assigns existing events 60 minutes. Details.overlaps tests whether each session starts before the other ends. This allows adjacent sessions. Insert and update triggers repeat the check for a shared room or speaker, including across midnight.

A booking records the price agreed at confirmation. That amount depends on the individual transaction and survives later changes to the standard price. Available places and occupancy are derived from bookings. A left join includes events with no attendees in the report.

= Implementation and verification
== Main methods and decisions

*Account creation.* ReservationService.register creates a participant. The administrator uses manageAccount to assign or change a manager’s scope. Both paths validate names and email through saveAccount. Passwords.encode creates a fresh salt and a PBKDF2 hash. Passwords.matches verifies the submitted password. The changePassword method verifies the current secret before replacing the hash.

*Access control.* User.manages compares the event type with the manager’s scope. ReservationService.events filters the schedule. The requireManaged method checks both the proposed type and the existing record before an edit. This second check prevents a manager from claiming an event by changing its type. The bookings query restricts rows by account or event scope. The cancel method verifies that the current user can still see the booking.

*Scheduling.* Forms.eventEditor reads the date, time, duration, seats and price. The form converts euros to cents using exact decimal conversion. Details validates the values. The repository’s save methods choose an insert or update according to the identifier. Foreign keys protect referenced speakers, events and accounts from deletion.

*Booking.* ReservationService.reserve checks that the event is in the future. SqliteRepository.reserve then compares the displayed price and schedule with the stored offer in the insert statement. A stale offer produces an error. A unique participant and event pair prevents duplicate bookings. A trigger checks the seat count at insertion. A successful insert returns a reference, which the confirmation dialog displays.

*Reporting.* SqliteRepository.events groups bookings by event and reads both their count and their total value. ReportView.render calculates occupancy and sums ticket values using integer cents. A cancellation removes one booking. The next report reflects that change without a separate counter update.

*Recovery.* SqliteRepository.migrate reads the database version and applies outstanding changes inside one transaction. Schema changes and demonstration rows commit together. On failure, the constructor rolls back and closes the connection. SQLite result codes distinguish constraint conflicts from storage failures. Prepared statements and result sets use Java’s automatic resource management.

#pagebreak()
== Verification and results

The project uses JUnit 5. Nineteen tests check domain behaviour and SQLite integration. One JavaFX walkthrough creates a local administrator, registers a participant and exercises the three demo roles in separate temporary storage.

*Boundary values.* The pricing test applies three student rates to 1,001 cents. The results are 801, 501 and 901 cents. The lecture result verifies rounding of a half cent. A workshop accepts 30 seats and rejects 31. The tests also reject a past start, zero capacity and a negative price.

*Conflict handling.* Two participants attempt to book the same final place using the same snapshot. The database accepts the first reservation and rejects the second. Changing a price or duration invalidates an open offer. The schedule rejects overlaps across midnight and accepts adjacent slots. For existing bookings, changing the standard price leaves the eleven Bookbinding tickets worth €193.29.

*Role isolation.* The workshop manager can change a workshop price. Attempts to edit a lecture, cancel a concert booking or create an account fail. After an administrator revokes a manager’s scope, the old session loses access. Two participants named Sam can sign in as sam and sam2. A participant cannot cancel another user’s booking.

*Failure recovery.* A trigger aborts the first sample booking. The transaction restores version zero and leaves no accounts or events. A separate upgrade from version three retains all 78 tickets worth €1,389.69 and sets the duration to 60 minutes. A restart after cancellation leaves two of Sam’s three original bookings.

*Interface regression.* Initially the availability filter still showed twelve events when the test selected it before the control finished rendering. Listening to the selected value directly fixed the problem. The test now checks for eleven rows because Wheel throwing is full. It also verifies that mismatched passwords prevent registration and that the chosen password works after correction.

All twenty tests passed on Java 21. The tests use a small local dataset and do not measure performance under sustained concurrent load.

= User manual
== Starting the program and signing in

*Task.* Register participants for workshops, lectures and concerts. Maintain speakers, schedules and prices, issue confirmation references and produce an attendance report. All user operations take place in the graphical interface.

Open the ERSystem folder in IntelliJ IDEA, load the Maven project and select JDK 21. Run the ERSystem configuration. For a new local database, enter an administrator email and confirm a password of at least eight characters. Choose *Create administrator*. Sign out to reach Figure 5.

#shot("login", [Sign-in screen and demonstration accounts], w: 85%)

Choose *Participant* for Sam, *Manager* for Morgan or *Administrator* for the full demo. Sign out to switch roles. The demo retains changes until you close the program. Local data stays separate and persists after exit.

Choose *Create participant account*. Enter both names, a unique email and a password twice. Use the displayed login, usually the first name, with any assigned number. Passwords are case-sensitive. Use *Change password* in the local sidebar to replace an older shared password.

#pagebreak()
== Reserving and cancelling a ticket

Choose *Participant*. In *Events*, search by title, speaker or venue. Select *Seats available* to exclude full sessions. Clear the search and select Printmaking studio as shown in Figure 6. The seat column shows the number remaining followed by the total capacity.

#shot("events", [Participant schedule with a selected workshop], w: 87%)

Select *Reserve a seat*. Choose Student to reduce the €25.00 price to €20.00. Check the date and venue before pressing *Confirm reservation*. Figure 7 shows the price preview and the resulting reference.

#fig(grid(columns: (1fr, 1fr), gutter: 9pt,
  image("../images/reserve.png", width: 100%), image("../images/confirmed.png", width: 100%)),
  caption: [Student ticket selection and registration confirmation])

Open *My bookings* and search by reference. To release the place, select the future booking, press *Cancel booking* and confirm. Leave the ticket in place to reproduce the report in Figure 11.

#pagebreak()
== Managing an assigned category

Choose *Manager*. Figure 8 shows the four workshops in the sample schedule. The manager sees bookings and report totals for workshops only. An administrator assigns the category.

#shot("manager", [Workshop manager’s schedule], w: 87%)

#fig(grid(columns: (40%, 1fr), gutter: 16pt,
  image("../images/editor.png", width: 100%),
  block({
    set align(left)
    set par(first-line-indent: 0pt, justify: false, leading: .55em)
    [Choose *+ Add event*. Enter a title and select an existing speaker. Ask the administrator to add any missing speaker.

    Enter a venue, a future date and a time in 24-hour format. Set the duration (1–1,440 minutes), seats and price. Press *Save event*.

    To change a price, select the event and choose *Edit event*. Existing tickets retain their agreed amounts. Delete only events without bookings.

    Search *Bookings* by participant or reference. Check the date before cancelling a ticket. Reopen *Report* to see the revised occupancy.]
  })), caption: [Event editor and scheduling procedure])



#pagebreak()
== Administering accounts and speakers

Sign in as the administrator and open *Accounts*. Choose *+ Add account*. Enter the name and email, choose a role and confirm a password. Find the assigned login in *Accounts*. Figure 10 shows a workshop assignment. In *Edit account*, leave both password fields blank to keep the current password.

#fig(grid(columns: (33%, 1fr), gutter: 12pt,
 image("../images/account.png", width: 100%), image("../images/validation.png", width: 100%)),
 caption: [Manager assignment and validation of a missing speaker name])

Open *Speakers* to add, edit or remove a presenter. If validation fails, correct the indicated field and save again. The administrator can manage all event types and inspect the full roster. After Sam’s €20.00 booking, the sample report shows 79 tickets worth €1,409.69.

#shot("report", [Administrator’s report after one additional student booking], w: 79%)

#part[Conclusions]

+ The event hierarchy supplies three capacity limits and three student rates through a single pricing operation. The same calculation determines the displayed price and the confirmed amount.
+ Relational constraints prevent duplicate reservations and preserve references to speakers, events and participants. Recording the agreed price keeps historical ticket values stable after an edit.
+ The administrator controls accounts, presenters and the full schedule. Managers work within an assigned category. Participants receive a reference and can retrieve their own tickets.
+ The verification run reproduced a stale price, competition for the final place and a failed database upgrade. Each case left the expected records intact. The graphical test also identified a timing problem in the availability filter and verified the correction.

The application uses local time and stores records on one computer. It does not process payments or verify student eligibility. Existing installations retain their accounts, so previously shared passwords should be changed.

#references[
+ Liubinas, V. (2026). _Object-oriented programming practice_ [Slides and notes]. Vilnius University of Applied Sciences.
+ Vilnius University of Applied Sciences. (2022). #link("https://en.viko.lt/wp-content/uploads/sites/9/2022/10/GENERAL-REQUIREMENTS-FOR-WRITTEN-ACADEMIC-PAPERS.pdf")[#emph[General requirements for written academic papers]].
+ Vilnius University of Applied Sciences. (2026). _Practice assignment, description and evaluation_ [Course materials].
]

#heading(level: 2, numbering: none, outlined: false)[Project source code]

#if repository == "" [GitHub repository link pending publication.] else { link(repository) }
