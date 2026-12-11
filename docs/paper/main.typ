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

#diagram("architecture", [Layer dependencies and the persistence interface])

ReservationApp constructs the concrete repository and passes it into the service. The service refers to the Repository interface. It can therefore run against a temporary database during testing without changing the controls or the domain model. The dashed arrow shows the class that implements the contract.

The application uses a single connection for a local session. Database initialization runs in the JavaFX launcher’s init method before the application creates the first window. The start method and control handlers run on the JavaFX application thread. Closing the final window invokes stop, which closes the connection.

The desktop design avoids a separate server. Its limitation is that local searches load records into memory. For larger datasets, database-side filtering and background queries would reduce the time spent waiting for the interface.

#pagebreak()
== Classes and object-oriented behaviour

An event combines immutable details with rules specific to its category. Details holds the venue, start, speaker, price and capacity. The constructor rejects missing fields and invalid amounts. Each subclass supplies its seat limit to the base constructor. Figure 3 shows the hierarchy and the path from a booking to the corresponding user and event.

#diagram("classes", [Core classes, associations, inheritance and interface implementation])

A workshop accepts up to 30 people, a lecture 300 and a concert 2,000. These project limits make it possible to demonstrate different rules for the same form. The factory Event.Kind.create selects the class. The editor never needs a separate pricing branch for each class.

When the form calls price on an Event, the object supplies its own student percentage. The student pays 80% for a workshop, 50% for a lecture and 90% for a concert. Standard tickets use the full price. An €18.95 workshop therefore costs a student €15.16. Both the price preview and the database insert call the same method.

#pagebreak()
== Relational model and integrity

The SQLite file contains five tables. A speaker may present several events. Each booking connects one participant to one event and one ticket type. Users and events thus have a many-to-many relationship through bookings. Figure 4 gives the keys and cardinalities.

#diagram("er", [Entity relationships and uniqueness constraints])

The users table stores contact data once. The organizer flag identifies the administrator. For other users, an assigned scope identifies a manager and an empty scope identifies a participant. A check constraint prevents assigning a management scope to the administrator. A unique login index rejects duplicate first names after case normalization. Legacy accounts can use their email when the login field is null.

Events refer to speakers by identifier. Renaming a speaker updates every schedule view. The unique venue and start pair prevents identical start times in the same room. A second pair protects the speaker. Duration is outside the model, so these checks cannot detect a partial time overlap.

A booking records the price agreed at confirmation. That amount depends on the individual transaction and survives later changes to the standard price. Available places and occupancy are derived from bookings. A left join includes events with no attendees in the report.

= Implementation and verification
== Main methods and decisions

*Account creation.* ReservationService.register creates a participant. The administrator uses manageAccount to assign or change a manager’s scope. Both paths validate names and email through saveAccount. Passwords.encode creates a fresh salt and a PBKDF2 hash. Passwords.matches verifies the submitted password. The revised form requires a separate password and confirmation. It replaces the surname default in the original brief.

*Access control.* User.manages compares the event type with the manager’s scope. ReservationService.events filters the schedule. The requireManaged method checks both the proposed type and the existing record before an edit. This second check prevents a manager from claiming an event by changing its type. The bookings query restricts rows by account or event scope. The cancel method verifies that the current user can still see the booking.

*Scheduling.* Forms.event parses a local date and time, a whole number of seats and a decimal price. The form converts euros to cents using exact decimal conversion. Details validates the values. The repository’s save methods choose an insert or update according to the identifier. Foreign keys protect referenced speakers, events and accounts from deletion.

*Booking.* ReservationService.reserve checks that the event is in the future. SqliteRepository.reserve then compares the displayed price and schedule with the stored offer in the insert statement. A stale offer produces an error. A unique participant and event pair prevents duplicate bookings. A trigger checks the seat count at insertion. A successful insert returns a reference, which the confirmation dialog displays.

*Reporting.* SqliteRepository.events groups bookings by event and reads both their count and their total value. ReservationApp.report calculates occupancy and sums ticket values using integer cents. A cancellation removes one booking. The next report reflects that change without a separate counter update.

*Recovery.* SqliteRepository.migrate reads the database version and applies outstanding changes inside one transaction. Schema changes and demonstration rows commit together. On failure, the constructor rolls back and closes the connection. Prepared statements and result sets use Java’s automatic resource management.

#pagebreak()
== Verification and results

The project uses JUnit 5. Twelve tests check domain behaviour and SQLite integration. One additional JavaFX test opens the application with an in-memory database, visits all three roles and exercises the dialogs. These tests run independently of the demonstration file.

*Boundary values.* The pricing test applies three student rates to 1,001 cents. The results are 801, 501 and 901 cents. The lecture result verifies rounding of a half cent. A workshop accepts 30 seats and rejects 31. The tests also reject a past start, zero capacity and a negative price.

*Conflict handling.* Two participants attempt to book the same final place using the same snapshot. The database accepts the first reservation and rejects the second. A separate test changes the price while a participant still holds the previous offer. The stale reservation fails. For existing bookings, changing the standard price leaves the eleven Bookbinding tickets worth €193.29.

*Role isolation.* The workshop manager can change a workshop price. Attempts to edit a lecture, cancel a concert booking or create an account fail. The administrator test creates a manager, changes that account to a participant, verifies its new credentials and deletes it. A participant cannot cancel another user’s booking.

*Failure recovery.* A test trigger aborts the first sample booking during an upgrade. Reopening the file shows the former schema version and no partial set of events. Another test cancels one sample ticket, closes the file and reopens it. Two of the three original personal reservations remain. The upgrade never recreates the cancelled row.

*Interface regression.* Initially the availability filter still showed twelve events when the test selected it before the control finished rendering. Listening to the selected value directly fixed the problem. The test now checks for eleven rows because Wheel throwing is full. It also verifies that mismatched passwords prevent registration and that the chosen password works after correction.

All thirteen tests passed on Java 21. The tests use a small local dataset and do not measure performance under sustained concurrent load.

= User manual
== Starting the program and signing in

*Task.* Register participants for workshops, lectures and concerts. Maintain speakers, schedules and prices, issue confirmation references and produce an attendance report. All user operations take place in the graphical interface.

Open the ERSystem folder in IntelliJ IDEA, load the Maven project and select JDK 21. Run the ERSystem configuration. On first launch the program creates a local SQLite database. Figure 5 shows the three demonstration shortcuts.

#shot("login", [Sign-in screen and demonstration accounts], w: 85%)

Choose a shortcut and press *Sign in*, or enter the credentials manually. The administrator uses #raw("admin@example.com") and #raw("Organize21!"). The workshop manager uses *Morgan* and *Vale*. The participant uses *Sam* and *Lee*.

To register, choose *Create participant account*. Enter a unique first name, last name and email. Choose a password of at least eight characters and retype it. The first name is the login, regardless of capitalization. Passwords are case-sensitive. Sign out before switching accounts.

#pagebreak()
== Reserving and cancelling a ticket

Sign in as Sam. In *Events*, search by title, speaker or venue. Select *Seats available* to exclude full sessions. Clear the search and select Printmaking studio as shown in Figure 6. The seat column shows the number remaining followed by the total capacity.

#shot("events", [Participant schedule with a selected workshop], w: 87%)

Select *Reserve a seat*. Choose Student to reduce the €25.00 price to €20.00. Check the date and venue before pressing *Confirm reservation*. Figure 7 shows the price preview and the resulting reference.

#fig(grid(columns: (1fr, 1fr), gutter: 9pt,
  image("../images/reserve.png", width: 100%), image("../images/confirmed.png", width: 100%)),
  caption: [Student ticket selection and registration confirmation])

Open *My bookings* and search by reference. To release the place, select the future booking, press *Cancel booking* and confirm. Leave the ticket in place to reproduce the report in Figure 11.

#pagebreak()
== Managing an assigned category

Sign in as Morgan. Figure 8 shows the four workshops in the sample schedule. The manager sees bookings and report totals for workshops only. An administrator assigns the category.

#shot("manager", [Workshop manager’s schedule], w: 87%)

#fig(grid(columns: (40%, 1fr), gutter: 16pt,
  image("../images/editor.png", width: 100%),
  block({
    set align(left)
    set par(first-line-indent: 0pt, justify: false, leading: .55em)
    [Choose *+ Add event*. Enter a title and select an existing speaker. Ask the administrator to add any missing speaker.

    Enter a venue, a future date and a time in 24-hour format. Set the capacity and standard price. Press *Save event*.

    To change a price, select the event and choose *Edit event*. Existing tickets retain their agreed amounts. Delete only events without bookings.

    Search *Bookings* by participant or reference. Check the date before cancelling a ticket. Reopen *Report* to see the revised occupancy.]
  })), caption: [Event editor and scheduling procedure])



#pagebreak()
== Administering accounts and speakers

Sign in as the administrator and open *Accounts*. Choose *+ Add account*. Enter the name and email, choose a role and confirm a password. Figure 10 shows a workshop assignment. In *Edit account*, leave both password fields blank to keep the current password.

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

The program is intended for a local classroom demonstration. The public demonstration accounts are unsuitable for real personal data. A deployment beyond the exercise would need individual secrets and removal of the demo shortcuts.

#references[
+ Liubinas, V. (2026). _Object-oriented programming practice_ [Slides and notes]. Vilnius University of Applied Sciences.
+ Vilnius University of Applied Sciences. (2022). #link("https://en.viko.lt/wp-content/uploads/sites/9/2022/10/GENERAL-REQUIREMENTS-FOR-WRITTEN-ACADEMIC-PAPERS.pdf")[#emph[General requirements for written academic papers]].
+ Vilnius University of Applied Sciences. (2026). _Practice assignment, description and evaluation_ [Course materials].
]

#heading(level: 2, numbering: none, outlined: false)[Project source code]

#if repository == "" [GitHub repository link pending publication.] else { link(repository) }
