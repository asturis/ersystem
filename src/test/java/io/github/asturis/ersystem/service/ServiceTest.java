package io.github.asturis.ersystem.service;

import io.github.asturis.ersystem.exception.AccessDeniedException;
import io.github.asturis.ersystem.exception.StorageException;
import io.github.asturis.ersystem.model.*;
import io.github.asturis.ersystem.repository.*;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Service tests without SQLite or JavaFX. The services receive in-memory test doubles through the
 * repository interfaces, which shows the dependency inversion and lets a storage failure be simulated.
 */
class ServiceTest {
    private static final User SAM = User.of(1, "Sam", "Lee", "sam@example.com", "sam", User.Role.PARTICIPANT, null);
    private static final User ADMIN = User.of(2, "System", "Administrator", "admin@example.com", null, User.Role.ADMINISTRATOR, null);
    private static final User MORGAN = User.of(3, "Morgan", "Vale", "m@example.com", "morgan", User.Role.MANAGER, Event.Kind.WORKSHOP);
    private static final Speaker ADA = new Speaker(1, "Ada Brooks");
    private static final Venue LAB = new Venue(1, "Paper Lab", 14);

    private final MemoryAccounts accounts = new MemoryAccounts();
    private final MemoryEvents events = new MemoryEvents();
    private final MemoryBookings bookings = new MemoryBookings();
    private final List<BookingNotice> notices = new ArrayList<>();
    private Services services;

    @BeforeEach void setup() {
        accounts.users.addAll(List.of(SAM, ADMIN, MORGAN));
        services = new Services(new Repositories(accounts, null, null, events, bookings));
        services.bookings.subscribe(notices::add);
    }

    private Event workshop(int seats, int booked) {
        var event = new Workshop(new Event.Details(7, "Bookbinding", LAB, LocalDateTime.now().plusDays(2), 60, ADA, seats, 1895),
                new Event.Sales(booked, 0));
        events.rows.add(event);
        return event;
    }

    @Test void lastSeatPublishesConfirmationThenSoldOut() {
        var event = workshop(2, 1);
        services.accounts.login("sam", "secret");
        var confirmed = services.bookings.reserve(event, Event.Ticket.STUDENT);
        assertEquals("ER-00001", confirmed.reference());
        assertEquals(1516, confirmed.cents());
        assertEquals(List.of(confirmed, new EventSoldOut("Bookbinding", 2)), notices);
        assertEquals("Bookbinding is now sold out (2 of 2 seats).", notices.getLast().describe());
    }

    @Test void seatsLeftPublishesOnlyConfirmation() {
        var event = workshop(10, 0);
        services.accounts.login("sam", "secret");
        services.bookings.reserve(event, Event.Ticket.STANDARD);
        assertEquals(1, notices.size());
        assertInstanceOf(BookingConfirmed.class, notices.getFirst());
    }

    @Test void cancellationPublishesReleasedSeat() {
        var event = workshop(10, 0);
        services.accounts.login("sam", "secret");
        services.bookings.reserve(event, Event.Ticket.STANDARD);
        services.bookings.cancel(services.bookings.findAll().getFirst());
        assertEquals(new BookingCancelled("ER-00001", "Bookbinding"), notices.getLast());
        assertTrue(bookings.rows.isEmpty());
    }

    @Test void storageFailureProducesNoConfirmationOrNotice() {
        var event = workshop(10, 0);
        bookings.failure = new StorageException("Database busy. Please retry.", new java.sql.SQLException("locked"));
        services.accounts.login("sam", "secret");
        var error = assertThrows(StorageException.class, () -> services.bookings.reserve(event, Event.Ticket.STANDARD));
        assertEquals("Database busy. Please retry.", error.getMessage());
        assertInstanceOf(java.sql.SQLException.class, error.getCause());
        assertTrue(notices.isEmpty());
        assertTrue(bookings.rows.isEmpty());
    }

    @Test void failingListenerDoesNotUndoBooking() {
        var event = workshop(10, 0);
        services.bookings.subscribe(notice -> { throw new IllegalStateException("listener bug"); });
        services.accounts.login("sam", "secret");
        assertDoesNotThrow(() -> services.bookings.reserve(event, Event.Ticket.STANDARD));
        assertEquals(1, bookings.rows.size());
        assertEquals(1, notices.size());
    }

    @Test void unsubscribedListenerReceivesNothing() {
        var event = workshop(10, 0);
        var late = new ArrayList<BookingNotice>();
        services.bookings.subscribe(late::add).run();
        services.accounts.login("sam", "secret");
        services.bookings.reserve(event, Event.Ticket.STANDARD);
        assertTrue(late.isEmpty());
    }

    @Test void staffCannotBookAndNothingIsPublished() {
        var event = workshop(10, 0);
        services.accounts.login("admin@example.com", "secret");
        assertThrows(AccessDeniedException.class, () -> services.bookings.reserve(event, Event.Ticket.STANDARD));
        assertTrue(notices.isEmpty());
    }

    @Test void managerQueriesOnlyTheAssignedType() {
        services.accounts.login("morgan", "secret");
        services.events.find("", null, false);
        assertEquals(Set.of(Event.Kind.WORKSHOP), events.lastQuery.kinds());
        services.events.find("jazz", Event.Kind.CONCERT, false);
        assertEquals(Set.of(), events.lastQuery.kinds(), "a manager asking for another type gets nothing");
        services.accounts.login("sam", "secret");
        services.events.find("jazz", null, true);
        assertEquals(EnumSet.allOf(Event.Kind.class), events.lastQuery.kinds());
        assertEquals("jazz", events.lastQuery.text());
        assertTrue(events.lastQuery.availableOnly());
    }

    @Test void participantsDoNotSeeEventsWhoseBookingClosed() {
        var open = workshop(10, 0);
        var closing = new Workshop(new Event.Details(8, "Too soon", LAB, LocalDateTime.now().plusMinutes(90), 60, ADA, 10, 0));
        events.rows.add(closing);
        services.accounts.login("sam", "secret");
        assertEquals(List.of(open), services.events.findAll());
        services.accounts.login("admin@example.com", "secret");
        assertEquals(2, services.events.findAll().size());
    }

    @Test void overlappingSlotNamesTheClash() {
        var existing = workshop(10, 0);
        events.overlap = List.of(existing);
        services.accounts.login("admin@example.com", "secret");
        var error = assertThrows(io.github.asturis.ersystem.exception.ConflictException.class,
                () -> services.events.save(new Lecture(new Event.Details(0, "Talk", LAB, LocalDateTime.now().plusDays(2), 30, ADA, 10, 0))));
        assertEquals("Paper Lab is booked for Bookbinding at that time.", error.getMessage());
    }

    /** Accepts the password "secret" for every stored account. */
    private static final class MemoryAccounts implements AccountRepository {
        final List<User> users = new ArrayList<>();

        @Override public boolean needsAdmin() { return users.stream().noneMatch(User::administrator); }
        @Override public void createAdmin(String email, String password) { throw new UnsupportedOperationException(); }
        @Override public void changePassword(int id, String password) { }
        @Override public Optional<User> findById(int id) { return users.stream().filter(u -> u.id() == id).findFirst(); }
        @Override public Optional<User> findByEmail(String email) {
            return users.stream().filter(u -> u.email().equals(email)).findFirst();
        }
        @Override public Optional<User> authenticate(String login, String password) {
            return password.equals("secret") ? users.stream().filter(u -> login.equals(u.signInName())).findFirst() : Optional.empty();
        }
        @Override public List<User> find(AccountQuery query) { return List.copyOf(users); }
        @Override public boolean loginTaken(String login, int exceptId) {
            return users.stream().anyMatch(u -> login.equals(u.login()) && u.id() != exceptId);
        }
        @Override public int save(User user, String password) { users.add(user); return user.id(); }
        @Override public void delete(User user) { users.remove(user); }
    }

    private static final class MemoryEvents implements EventRepository {
        final List<Event> rows = new ArrayList<>();
        List<Event> overlap = List.of();
        EventQuery lastQuery;

        @Override public List<Event> find(EventQuery query) {
            lastQuery = query;
            return rows.stream().filter(e -> query.kinds().contains(e.kind())).toList();
        }
        @Override public Optional<Event> findById(int id) { return rows.stream().filter(e -> e.id() == id).findFirst(); }
        @Override public List<Event> overlapping(Event event) { return overlap; }
        @Override public int save(Event event) { rows.add(event); return event.id(); }
        @Override public void delete(Event event) { rows.remove(event); }
    }

    private static final class MemoryBookings implements BookingRepository {
        final List<Booking> rows = new ArrayList<>();
        RuntimeException failure;
        private int nextId = 1;

        @Override public List<Booking> find(User viewer, BookingQuery query) {
            return rows.stream().filter(b -> viewer.administrator() || b.participant().equals(viewer)).toList();
        }
        @Override public Optional<Booking> findById(User viewer, int id) {
            return find(viewer, BookingQuery.all()).stream().filter(b -> b.id() == id).findFirst();
        }
        @Override public int reserve(User participant, Event event, Event.Ticket ticket) {
            if (failure != null) throw failure;
            rows.add(new Booking(nextId, participant, event, ticket, event.price(ticket), LocalDateTime.now()));
            return nextId++;
        }
        @Override public int seatsLeft(Event event) {
            long held = rows.stream().filter(b -> b.event().id() == event.id()).count();
            return (int) (event.available() - held);
        }
        @Override public void cancel(Booking booking) { rows.remove(booking); }
    }
}
