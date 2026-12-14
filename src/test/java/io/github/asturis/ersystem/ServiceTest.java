package io.github.asturis.ersystem;

import org.junit.jupiter.api.*;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Service tests without SQLite or JavaFX. The services receive in-memory test doubles through the
 * repository interfaces, which shows the dependency inversion and lets a storage failure be simulated.
 */
class ServiceTest {
    private static final User SAM = User.of(1, "Sam Lee", "sam@example.com", "sam", false, null);
    private static final User ADMIN = User.of(2, "Administrator", "admin@example.com", null, true, null);
    private static final Speaker ADA = new Speaker(1, "Ada Brooks");

    private final MemoryAccounts accounts = new MemoryAccounts();
    private final MemorySchedule schedule = new MemorySchedule();
    private final MemoryBookings bookings = new MemoryBookings();
    private final List<BookingNotice> notices = new ArrayList<>();
    private ReservationService service;

    @BeforeEach void setup() {
        accounts.users.addAll(List.of(SAM, ADMIN));
        service = new ReservationService(accounts, schedule, bookings);
        service.bookings.subscribe(notices::add);
    }

    private Event workshop(int seats, int booked) {
        var event = new Workshop(new Event.Details(7, "Bookbinding", "Paper Lab", LocalDateTime.now().plusDays(2),
                ADA, seats, 1895, booked, 0));
        schedule.events.add(event);
        return event;
    }

    @Test void lastSeatPublishesConfirmationThenSoldOut() {
        var event = workshop(2, 1);
        service.accounts.login("sam", "secret");
        var confirmed = service.bookings.reserve(event, Event.Ticket.Student);
        assertEquals("ER-00001", confirmed.reference());
        assertEquals(1516, confirmed.cents());
        assertEquals(List.of(confirmed, new EventSoldOut("Bookbinding", 2)), notices);
        assertEquals("Bookbinding is now sold out (2 of 2 seats).", notices.getLast().describe());
    }

    @Test void seatsLeftPublishesOnlyConfirmation() {
        var event = workshop(10, 0);
        service.accounts.login("sam", "secret");
        service.bookings.reserve(event, Event.Ticket.Standard);
        assertEquals(1, notices.size());
        assertInstanceOf(BookingConfirmed.class, notices.getFirst());
    }

    @Test void cancellationPublishesReleasedSeat() {
        var event = workshop(10, 0);
        service.accounts.login("sam", "secret");
        service.bookings.reserve(event, Event.Ticket.Standard);
        service.bookings.cancel(service.bookings.bookings().getFirst());
        assertEquals(new BookingCancelled("ER-00001", "Bookbinding"), notices.getLast());
        assertTrue(bookings.rows.isEmpty());
    }

    @Test void storageFailureProducesNoConfirmationOrNotice() {
        var event = workshop(10, 0);
        bookings.failure = new StorageException("Database busy. Please retry.", new java.sql.SQLException("locked"));
        service.accounts.login("sam", "secret");
        var error = assertThrows(StorageException.class, () -> service.bookings.reserve(event, Event.Ticket.Standard));
        assertEquals("Database busy. Please retry.", Dialogs.explain(error));
        assertTrue(notices.isEmpty());
        assertTrue(bookings.rows.isEmpty());
    }

    @Test void failingListenerDoesNotUndoBooking() {
        var event = workshop(10, 0);
        service.bookings.subscribe(notice -> { throw new IllegalStateException("listener bug"); });
        service.accounts.login("sam", "secret");
        assertDoesNotThrow(() -> service.bookings.reserve(event, Event.Ticket.Standard));
        assertEquals(1, bookings.rows.size());
        assertEquals(1, notices.size());
    }

    @Test void unsubscribedListenerReceivesNothing() {
        var event = workshop(10, 0);
        var late = new ArrayList<BookingNotice>();
        service.bookings.subscribe(late::add).run();
        service.accounts.login("sam", "secret");
        service.bookings.reserve(event, Event.Ticket.Standard);
        assertTrue(late.isEmpty());
    }

    @Test void staffCannotBookAndNothingIsPublished() {
        var event = workshop(10, 0);
        service.accounts.login("admin@example.com", "secret");
        assertThrows(AccessDenied.class, () -> service.bookings.reserve(event, Event.Ticket.Standard));
        assertTrue(notices.isEmpty());
    }

    @Test void eachRoleTypeAnswersItsOwnPermissions() {
        var manager = User.of(3, "Morgan Vale", "m@example.com", "morgan", false, Event.Kind.Workshop);
        assertInstanceOf(Administrator.class, ADMIN);
        assertInstanceOf(Manager.class, manager);
        assertInstanceOf(Participant.class, SAM);
        assertEquals(List.of("Events", "Bookings", "Speakers", "Accounts", "Report"), ADMIN.pages());
        assertEquals(List.of("Events", "Bookings", "Report"), manager.pages());
        assertEquals(List.of("Events", "My bookings"), SAM.pages());
        assertEquals("Manager · Workshop", manager.label());
        assertTrue(SAM.canBook() && !manager.canBook() && !ADMIN.canBook());
        assertTrue(manager.manages(Event.Kind.Workshop) && !manager.manages(Event.Kind.Concert));
        assertTrue(ADMIN.manages(Event.Kind.Concert) && !SAM.manages(Event.Kind.Lecture));
        assertThrows(ValidationException.class, () -> new Manager(4, "No Scope", "n@example.com", "no", null));
    }

    @Test void unexpectedErrorsGetAGenericMessage() {
        assertEquals("An unexpected error occurred. Please try again.", Dialogs.explain(new NullPointerException()));
        assertEquals("Enter a venue.", Dialogs.explain(new ValidationException("Enter a venue.")));
    }

    @Test void csvExportQuotesCellsAndAddsTotals() {
        var start = LocalDateTime.of(2027, 3, 5, 18, 30);
        var report = new AttendanceReport(List.of(
                new Lecture(new Event.Details(1, "Cities, \"after\" dark", "Hall", start, ADA, 100, 1000, 3, 2500)),
                new Concert(new Event.Details(2, "=SUM(A1)", "Club", start.plusDays(1), ADA, 40, 0, 0, 0))));
        String[] lines = report.toCsv().split("\r\n");
        assertEquals("Event,Type,Starts,Booked,Capacity,Occupancy %,Ticket value EUR", lines[0]);
        assertEquals("\"Cities, \"\"after\"\" dark\",Lecture,2027-03-05T18:30,3,100,3,25.00", lines[1]);
        assertEquals("'=SUM(A1),Concert,2027-03-06T18:30,0,40,0,0.00", lines[2]);
        assertEquals("Total,,,3,,,25.00", lines[3]);
        assertEquals(4, lines.length);
    }

    /** Accepts the password "secret" for every stored account. */
    private static final class MemoryAccounts implements AccountRepository {
        final List<User> users = new ArrayList<>();

        @Override public boolean needsAdmin() { return users.stream().noneMatch(User::administrator); }
        @Override public void createAdmin(String email, String password) { throw new UnsupportedOperationException(); }
        @Override public void changePassword(int id, String password) { }
        @Override public User findUser(int id) {
            return users.stream().filter(u -> u.id() == id).findFirst().orElse(null);
        }
        @Override public User findByEmail(String email) {
            return users.stream().filter(u -> u.email().equals(email)).findFirst().orElse(null);
        }
        @Override public User authenticate(String login, String password) {
            if (!password.equals("secret")) return null;
            return users.stream().filter(u -> login.equals(u.login() == null ? u.email() : u.login()))
                    .findFirst().orElse(null);
        }
        @Override public List<User> accounts() { return List.copyOf(users); }
        @Override public void save(User user, String password) { users.add(user); }
        @Override public void delete(User user) { users.remove(user); }
    }

    private static final class MemorySchedule implements ScheduleRepository {
        final List<Event> events = new ArrayList<>();

        @Override public List<Speaker> speakers() { return List.of(ADA); }
        @Override public void save(Speaker speaker) { }
        @Override public void delete(Speaker speaker) { }
        @Override public List<Event> events() { return List.copyOf(events); }
        @Override public void save(Event event) { events.add(event); }
        @Override public void delete(Event event) { events.remove(event); }
    }

    private static final class MemoryBookings implements BookingRepository {
        final List<Booking> rows = new ArrayList<>();
        RuntimeException failure;
        private int nextId = 1;

        @Override public List<Booking> bookings(User viewer) {
            return rows.stream().filter(b -> viewer.administrator() || b.participant().equals(viewer)).toList();
        }
        @Override public int reserve(User participant, Event event, Event.Ticket ticket) {
            if (failure != null) throw failure;
            rows.add(new Booking(nextId, participant, event, ticket, event.price(ticket)));
            return nextId++;
        }
        @Override public int seatsLeft(Event event) {
            long held = rows.stream().filter(b -> b.event().data().id() == event.data().id()).count();
            return (int) (event.available() - held);
        }
        @Override public void cancel(Booking booking) { rows.remove(booking); }
    }
}
