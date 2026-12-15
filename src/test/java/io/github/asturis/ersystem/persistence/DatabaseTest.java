package io.github.asturis.ersystem.persistence;

import io.github.asturis.ersystem.exception.*;
import io.github.asturis.ersystem.model.*;
import io.github.asturis.ersystem.repository.*;
import io.github.asturis.ersystem.service.Services;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Services against real SQLite files. Each test copies a demo database (34 events, 21 speakers,
 * 16 venues, 521 bookings), so tests never affect each other.
 */
class DatabaseTest {
    private static final DemoData.Keys KEYS = DemoData.Keys.generate();
    @TempDir static Path shared;

    private SqliteDatabase db;
    private Repositories data;
    private Services services;
    private String url;

    @BeforeAll static void fixture() throws Exception {
        try (var demo = new SqliteDatabase("jdbc:sqlite:" + shared.resolve("fixture.db"), KEYS)) {
            assertEquals(34, demo.repositories().events().find(EventQuery.all()).size());
            assertEquals(21, demo.repositories().speakers().find("").size());
            assertEquals(16, demo.repositories().venues().find("").size());
        }
    }

    @BeforeEach void open(@TempDir Path temp) throws Exception {
        Files.copy(shared.resolve("fixture.db"), temp.resolve("test.db"));
        url = "jdbc:sqlite:" + temp.resolve("test.db");
        reopen();
    }

    private void reopen() throws Exception {
        if (db != null) db.close();
        db = new SqliteDatabase(url);
        data = db.repositories();
        services = new Services(data);
    }

    @AfterEach void close() throws Exception { db.close(); }

    private void admin() { services.accounts.login("admin@example.com", KEYS.admin()); }
    private void sam() { services.accounts.login("Sam", KEYS.participant()); }
    private void morgan() { services.accounts.login("morgan", KEYS.manager()); }

    private Venue venue(String name) { return data.venues().find(name).getFirst(); }
    private Speaker speaker(int index) { return data.speakers().find("").get(index); }

    private Event.Details details(int seats) {
        return new Event.Details(0, "Test", venue("Main Hall"), LocalDateTime.now().plusDays(1).withNano(0), 60, speaker(0), seats, 1001);
    }

    private Venue newVenue(String name, int seats) {
        int id = data.venues().save(new Venue(0, name, seats));
        return new Venue(id, name, seats);
    }

    private Event titled(String title) {
        return data.events().find(EventQuery.all()).stream().filter(e -> e.title().equals(title)).findFirst().orElseThrow();
    }

    @Test void rolesAreCheckedOnEveryCall() {
        assertThrows(AccessDeniedException.class, services.events::findAll);
        assertThrows(ValidationException.class, () -> services.accounts.register("Test", "Person", "bad", "longpassword"));
        assertThrows(ValidationException.class, () -> services.accounts.register("Test", "Person", "t@example.com", "short"));
        assertThrows(ValidationException.class, () -> services.accounts.login("sam", "wrong password"));
        sam();
        assertThrows(AccessDeniedException.class, () -> services.events.delete(services.events.findAll().getFirst()));
        assertThrows(AccessDeniedException.class, () -> services.speakers.find(""));
        assertThrows(AccessDeniedException.class, () -> services.venues.save(new Venue(0, "Mine", 5)));
        assertThrows(AccessDeniedException.class, () -> services.reports.report());
        services.accounts.logout();
        assertThrows(AccessDeniedException.class, services.bookings::findAll);
    }

    @Test void bookingPersistsAndCancellationReleasesTheSeat() throws Exception {
        sam();
        Event event = services.events.findAll().getFirst();
        String reference = services.bookings.reserve(event, Event.Ticket.STUDENT).reference();
        assertThrows(ConflictException.class, () -> services.bookings.reserve(event, Event.Ticket.STANDARD));
        reopen();
        admin();
        var booking = services.bookings.findAll().getFirst();
        assertEquals(reference, booking.reference());
        assertEquals(2000, booking.cents());
        assertEquals(2000, titled(event.title()).sales().revenue());
        assertThrows(ConflictException.class, () -> services.events.delete(event));
        assertThrows(ConflictException.class, () -> services.speakers.delete(event.details().speaker()));
        assertThrows(ConflictException.class, () -> services.venues.delete(event.details().venue()));
        services.bookings.cancel(booking);
        assertEquals(event.available(), titled(event.title()).available());
        assertEquals(0, titled(event.title()).sales().revenue());
    }

    @Test void staleSeatCountIsCaughtByTheDatabaseAndBookingsStayPrivate() {
        admin();
        services.events.save(new Workshop(details(1)));
        sam();
        var lastSeat = services.events.findAll().getFirst();
        services.bookings.reserve(lastSeat, Event.Ticket.STANDARD);
        var samsBooking = services.bookings.findAll().getFirst();
        services.accounts.register("Pat", "Rice", "Pat@example.com", "ChosenPass!");
        services.accounts.login("pat", "ChosenPass!");
        assertTrue(services.bookings.findAll().isEmpty());
        assertThrows(AccessDeniedException.class, () -> services.bookings.cancel(samsBooking));
        var full = assertThrows(ConflictException.class, () -> services.bookings.reserve(lastSeat, Event.Ticket.STANDARD));
        assertEquals("This event is full.", full.getMessage(), "message raised by the booking trigger");
        assertTrue(services.events.find("", null, true).stream().noneMatch(e -> e.id() == lastSeat.id()));
    }

    @Test void speakerVenueAndEventCrud() {
        admin();
        services.speakers.save(new Speaker(0, "A new speaker"));
        var speaker = services.speakers.find("new speaker").getFirst();
        services.speakers.save(new Speaker(speaker.id(), "A renamed speaker"));
        assertEquals("A renamed speaker", services.speakers.find("renamed").getFirst().name());
        services.speakers.delete(speaker);
        assertTrue(services.speakers.find("renamed").isEmpty());
        var room = newVenue("Studio B", 40);
        services.venues.save(new Venue(room.id(), "Studio C", 45));
        assertEquals(45, services.venues.find("Studio C").getFirst().seats());
        services.events.save(new Lecture(new Event.Details(0, "Pop-up talk", venue("Studio C"),
                LocalDateTime.now().plusDays(1).withNano(0), 60, speaker(0), 12, 0)));
        var created = titled("Pop-up talk");
        services.events.save(new Concert(new Event.Details(created.id(), "Updated", created.details().venue(),
                created.details().start(), 45, created.details().speaker(), 40, 100)));
        assertEquals(Event.Kind.CONCERT, titled("Updated").kind());
        services.events.delete(titled("Updated"));
        services.venues.delete(venue("Studio C"));
        assertEquals(34, services.events.findAll().size());
    }

    @Test void searchAndFiltersRunInSql() {
        var all = EnumSet.allOf(Event.Kind.class);
        assertEquals(List.of("Midnight jazz", "Jazz standards night"), data.events().find(new EventQuery("JAZZ", all, false)).stream().map(Event::title).toList());
        assertEquals(3, data.events().find(new EventQuery("ada brooks", all, false)).size(), "matches the speaker name");
        assertEquals(3, data.events().find(new EventQuery("forum", all, false)).size(), "matches the venue name");
        assertEquals(12, data.events().find(new EventQuery("", EnumSet.of(Event.Kind.WORKSHOP), false)).size());
        assertEquals(30, data.events().find(new EventQuery("", all, true)).size(), "four events are full");
        assertTrue(data.events().find(new EventQuery("%", all, false)).isEmpty(), "wildcards typed by the user are literal");
        assertTrue(data.events().find(new EventQuery("", EnumSet.noneOf(Event.Kind.class), false)).isEmpty());
        admin();
        assertEquals(1, services.bookings.find("ER-00001", null).size());
        assertEquals(521, services.bookings.findAll().size());
        assertEquals(521, services.bookings.find("", Event.Ticket.STUDENT).size() + services.bookings.find("", Event.Ticket.STANDARD).size());
        assertEquals(3, services.accounts.find(new AccountQuery("", User.Role.MANAGER)).size());
        assertEquals(1, services.accounts.find(new AccountQuery("vale", null)).size());
        assertEquals(List.of("Paper Lab"), services.venues.find("paper").stream().map(Venue::name).toList());
    }

    @Test void schemaVersionIsStoredAndDataIsNotReseeded() throws Exception {
        sam();
        assertEquals(9, services.bookings.findAll().size());
        services.bookings.cancel(services.bookings.findAll().getFirst());
        reopen();
        sam();
        assertEquals(8, services.bookings.findAll().size());
        try (var connection = DriverManager.getConnection(url); var sql = connection.createStatement()) {
            try (var rows = sql.executeQuery("PRAGMA user_version")) {
                assertTrue(rows.next());
                assertEquals(SqliteDatabase.VERSION, rows.getInt(1));
            }
            try (var rows = sql.executeQuery("PRAGMA integrity_check")) {
                assertTrue(rows.next());
                assertEquals("ok", rows.getString(1));
            }
            try (var rows = sql.executeQuery("PRAGMA foreign_key_check")) {
                assertFalse(rows.next());
            }
            try (var rows = sql.executeQuery("SELECT count(*) FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'")) {
                assertTrue(rows.next());
                assertEquals(7, rows.getInt(1));
            }
        }
    }

    @Test void olderAndNewerSchemasAreRefusedWithoutChanges() throws Exception {
        db.close();
        for (int version : new int[]{4, SqliteDatabase.VERSION + 1}) {
            try (var connection = DriverManager.getConnection(url); var sql = connection.createStatement()) {
                sql.executeUpdate("PRAGMA user_version = " + version);
            }
            var error = assertThrows(ReservationException.class, () -> new SqliteDatabase(url));
            assertTrue(error.getMessage().contains(version == 4 ? "pre-release" : "newer"));
        }
        try (var connection = DriverManager.getConnection(url); var sql = connection.createStatement()) {
            sql.executeUpdate("PRAGMA user_version = " + SqliteDatabase.VERSION);
        }
        db = new SqliteDatabase(url);
        assertEquals(34, db.repositories().events().find(EventQuery.all()).size());
    }

    @Test void failedSetupRollsBackEveryTable(@TempDir Path temp) throws Exception {
        String broken = "jdbc:sqlite:" + temp.resolve("broken.db");
        try (var connection = DriverManager.getConnection(broken); var sql = connection.createStatement()) {
            sql.executeUpdate("CREATE TABLE bookings(x)");
        }
        assertThrows(ReservationException.class, () -> new SqliteDatabase(broken, KEYS));
        try (var connection = DriverManager.getConnection(broken); var sql = connection.createStatement();
             var rows = sql.executeQuery("SELECT group_concat(name), (SELECT user_version FROM pragma_user_version) FROM sqlite_master WHERE type = 'table'")) {
            assertTrue(rows.next());
            assertEquals("bookings", rows.getString(1), "tables created before the failure were rolled back");
            assertEquals(0, rows.getInt(2));
        }
    }

    @Test void databaseConstraintsHoldWithoutTheJavaChecks() throws Exception {
        var manager = data.accounts().findByEmail("manager@example.com").orElseThrow();
        var event = titled("Printmaking studio");
        var staffBooking = assertThrows(ConflictException.class, () -> data.bookings().reserve(manager, event, Event.Ticket.STANDARD));
        assertEquals("Only participant accounts can hold tickets.", staffBooking.getMessage());
        var smaller = assertThrows(ConflictException.class, () -> data.venues().save(new Venue(event.details().venue().id(), "Art Lab", 10)));
        assertEquals("An event at this venue needs more seats.", smaller.getMessage());
        try (var connection = DriverManager.getConnection(url); var sql = connection.createStatement()) {
            sql.execute("PRAGMA foreign_keys = ON");
            assertThrows(java.sql.SQLException.class, () -> sql.executeUpdate(
                    "INSERT INTO users(first_name, last_name, email, password_hash, role) VALUES('Second', 'Admin', 'x@example.com', 'h', 'ADMINISTRATOR')"));
            assertThrows(java.sql.SQLException.class, () -> sql.executeUpdate("UPDATE events SET capacity = 999 WHERE title = 'Printmaking studio'"));
            assertThrows(java.sql.SQLException.class, () -> sql.executeUpdate("UPDATE events SET kind = 'PARTY' WHERE id = 1"));
            assertThrows(java.sql.SQLException.class, () -> sql.executeUpdate("UPDATE users SET scope = NULL WHERE login = 'morgan'"));
        }
    }

    @Test void changedOfferCannotBeBookedAtOldPrice() {
        admin();
        Event old = titled("Printmaking studio");
        var d = old.details();
        services.events.save(old.withDetails(new Event.Details(d.id(), d.title(), d.venue(), d.start(), d.minutes(), d.speaker(), d.capacity(), 1099)));
        sam();
        assertThrows(ConflictException.class, () -> services.bookings.reserve(old, Event.Ticket.STANDARD));
        admin();
        services.events.save(old.withDetails(new Event.Details(d.id(), d.title(), d.venue(), d.start(), 75, d.speaker(), d.capacity(), d.cents())));
        sam();
        assertThrows(ConflictException.class, () -> services.bookings.reserve(old, Event.Ticket.STANDARD), "a changed duration also invalidates the offer");
    }

    @Test void confirmedPriceSurvivesEditsAndTotalsStayExact() {
        admin();
        var event = titled("Bookbinding");
        var d = event.details();
        assertEquals(19329, event.sales().revenue());
        assertEquals(1, event.available());
        services.events.save(event.withDetails(new Event.Details(d.id(), d.title(), d.venue(), d.start(), d.minutes(), d.speaker(), d.capacity(), 1200)));
        long recorded = services.bookings.findAll().stream().filter(b -> b.event().id() == d.id()).mapToLong(Booking::cents).sum();
        assertEquals(19329, recorded);
        assertEquals(1011729, services.reports.report().cents());
    }

    @Test void pastEventsAreRejected() {
        admin();
        var d = details(8);
        var past = new Lecture(new Event.Details(0, "Expired", d.venue(), LocalDateTime.now().minusMinutes(20), 60, d.speaker(), 10, 2500));
        assertThrows(ValidationException.class, () -> services.events.save(past));
        sam();
        assertThrows(ValidationException.class, () -> services.bookings.reserve(past, Event.Ticket.STANDARD));
    }

    @Test void managerIsRestrictedToAssignedType() {
        admin();
        var lecture = services.events.find("The living city", Event.Kind.LECTURE, false).getFirst();
        var concertBooking = services.bookings.findAll().stream().filter(b -> b.event().kind() == Event.Kind.CONCERT).findFirst().orElseThrow();
        morgan();
        assertEquals(12, services.events.findAll().size());
        assertTrue(services.bookings.findAll().stream().allMatch(b -> b.event().kind() == Event.Kind.WORKSHOP));
        assertThrows(AccessDeniedException.class, () -> services.bookings.cancel(concertBooking));
        assertThrows(AccessDeniedException.class, () -> services.accounts.find(AccountQuery.all()));
        assertThrows(AccessDeniedException.class, () -> services.events.save(lecture));
        assertThrows(AccessDeniedException.class, () -> services.events.delete(lecture));
        assertThrows(AccessDeniedException.class, () -> services.speakers.save(new Speaker(0, "Restricted")));
        assertThrows(AccessDeniedException.class, () -> services.events.save(new Workshop(lecture.details())),
                "changing the type cannot move another manager's event into scope");
        var own = services.events.find("Printmaking studio", null, false).getFirst();
        var d = own.details();
        services.events.save(own.withDetails(new Event.Details(d.id(), d.title(), d.venue(), d.start(), d.minutes(), d.speaker(), d.capacity(), 1520)));
        assertEquals(1520, services.events.find("Printmaking studio", null, false).getFirst().details().cents());
        assertEquals(12, services.reports.report().events().size());
    }

    @Test void administratorControlsAccountLifecycle() {
        admin();
        services.accounts.manageAccount(0, "Lan", "Ward", "lan@example.com", Event.Kind.CONCERT, "ChosenPass!");
        var account = services.accounts.find(new AccountQuery("lan@", null)).getFirst();
        assertEquals("lan2", services.accounts.register("LAN", "Other", "other@example.com", "OtherPass!"));
        assertThrows(AccessDeniedException.class, () -> services.accounts.manageAccount(services.accounts.current().id(), "A", "B", "a@b.co", null, ""));
        assertThrows(ConflictException.class, () -> services.accounts.delete(services.accounts.current()));
        services.accounts.login("Lan", "ChosenPass!");
        assertEquals(Event.Kind.CONCERT, services.accounts.current().scope());
        assertThrows(AccessDeniedException.class, () -> services.accounts.manageAccount(0, "Ann", "Bee", "a@b.co", null, "ChosenPass!"));
        admin();
        services.accounts.manageAccount(account.id(), "Lan", "Fox", account.email(), null, "");
        services.accounts.login("Lan", "ChosenPass!");
        assertEquals(User.Role.PARTICIPANT, services.accounts.current().role());
        admin();
        services.accounts.manageAccount(account.id(), "Lan", "Fox", account.email(), null, "ChangedPass!");
        assertThrows(ValidationException.class, () -> services.accounts.login("Lan", "ChosenPass!"));
        assertNull(services.accounts.current(), "a failed sign-in ends the previous session");
        admin();
        services.accounts.delete(account);
        assertThrows(ValidationException.class, () -> services.accounts.login("Lan", "ChangedPass!"));
    }

    @Test void participantWithBookingsCannotBecomeManager() {
        admin();
        var sam = services.accounts.find(new AccountQuery("sam@", null)).getFirst();
        var error = assertThrows(ConflictException.class,
                () -> services.accounts.manageAccount(sam.id(), "Sam", "Lee", sam.email(), Event.Kind.LECTURE, ""));
        assertEquals("Only accounts without bookings can become managers.", error.getMessage());
        assertThrows(ConflictException.class, () -> services.accounts.delete(sam));
    }

    @Test void firstRunHasNoDemoAccessAndOnlyOneAdmin() throws Exception {
        try (var local = new SqliteDatabase("jdbc:sqlite::memory:")) {
            var session = new Services(local.repositories());
            assertTrue(session.accounts.needsAdmin());
            session.accounts.setup("owner@example.com", KEYS.admin());
            assertFalse(session.accounts.needsAdmin());
            assertThrows(AccessDeniedException.class, () -> session.accounts.setup("second@example.com", KEYS.manager()));
            assertThrows(ValidationException.class, () -> session.accounts.login("sam", KEYS.participant()));
            session.accounts.login("owner@example.com", KEYS.admin());
            assertTrue(session.events.findAll().isEmpty());
            assertEquals(1, session.accounts.find(AccountQuery.all()).size());
        }
    }

    @Test void duplicateNamesGetStableLoginsAndEmailsAreUnique() {
        assertEquals("sam2", services.accounts.register("SAM", "Smith", "s@example.com", KEYS.admin()));
        assertThrows(ConflictException.class, () -> services.accounts.register("Sam", "Hart", "S@example.com", KEYS.manager()));
        services.accounts.login("Sam2", KEYS.admin());
        var user = services.accounts.current();
        admin();
        assertEquals("sam2", services.accounts.manageAccount(user.id(), "Sam", "Smythe", user.email(), null, ""));
    }

    @Test void overlappingSlotsAreRefusedByServiceAndDatabase() {
        admin();
        var midnight = LocalDateTime.now().plusMonths(2).toLocalDate().atStartOfDay();
        var room = newVenue("Room", 50);
        var elsewhere = newVenue("Elsewhere", 50);
        var first = speaker(0);
        var second = speaker(10);
        services.events.save(new Lecture(new Event.Details(0, "Late", room, midnight.minusMinutes(30), 90, first, 12, 0)));
        var clash = new Lecture(new Event.Details(0, "Clash", room, midnight, 20, second, 12, 0));
        assertThrows(ConflictException.class, () -> services.events.save(clash));
        var direct = assertThrows(ConflictException.class, () -> data.events().save(clash));
        assertEquals("The venue or the speaker is busy during that time.", direct.getMessage());
        assertThrows(ConflictException.class,
                () -> services.events.save(new Lecture(new Event.Details(0, "Busy", elsewhere, midnight, 20, first, 12, 0))));
        services.events.save(new Lecture(new Event.Details(0, "Next", room, midnight.plusHours(1), 30, first, 12, 0)));
        int id = titled("Next").id();
        assertThrows(ConflictException.class,
                () -> data.events().save(new Lecture(new Event.Details(id, "Next", room, midnight.plusMinutes(59), 30, first, 12, 0))));
    }

    @Test void revokedManagerCannotKeepUsingOldSession() {
        var other = new Services(data);
        other.accounts.login("morgan", KEYS.manager());
        var user = other.accounts.current();
        admin();
        services.accounts.manageAccount(user.id(), "Morgan", "Vale", user.email(), null, "");
        assertThrows(AccessDeniedException.class, other.events::findAll);
        assertThrows(AccessDeniedException.class, other.bookings::findAll);
    }

    @Test void changeOwnPasswordRequiresCurrentSecret() {
        admin();
        assertThrows(ValidationException.class, () -> services.accounts.changePassword("wrong", "ValidNewPass"));
        services.accounts.changePassword(KEYS.admin(), "ValidNewPass");
        assertThrows(ValidationException.class, this::admin);
        services.accounts.login("admin@example.com", "ValidNewPass");
        assertTrue(services.accounts.current().administrator());
    }

    @Test void bookingDeadlineDependsOnEventType() {
        var now = LocalDateTime.now().withNano(0);
        // Stored directly: the event service accepts only future events.
        data.events().save(new Workshop(new Event.Details(0, "Soon", newVenue("Studio A", 20), now.plusMinutes(90), 60, speaker(0), 10, 1000)));
        data.events().save(new Lecture(new Event.Details(0, "Started", newVenue("Hall A", 20), now.minusMinutes(5), 60, speaker(1), 10, 1000)));
        data.events().save(new Concert(new Event.Details(0, "Playing", newVenue("Stage A", 20), now.minusMinutes(5), 60, speaker(2), 10, 1000)));
        sam();
        var visible = services.events.findAll().stream().map(Event::title).toList();
        assertTrue(visible.contains("Started"));
        assertFalse(visible.contains("Soon") || visible.contains("Playing"), "closed events are hidden from participants");
        var error = assertThrows(ValidationException.class, () -> services.bookings.reserve(titled("Soon"), Event.Ticket.STANDARD));
        assertTrue(error.getMessage().contains("two hours"));
        assertTrue(services.bookings.reserve(titled("Started"), Event.Ticket.STUDENT).reference().startsWith("ER-"));
        assertThrows(ValidationException.class, () -> services.bookings.reserve(titled("Playing"), Event.Ticket.STANDARD));
    }

    @Test void reportRequiresStaffAndRoundsOccupancy() {
        sam();
        assertThrows(AccessDeniedException.class, () -> services.reports.report());
        var event = services.events.findAll().getFirst();
        var confirmation = services.bookings.reserve(event, Event.Ticket.STUDENT);
        assertEquals(2000, confirmation.cents());
        assertEquals(event.details().start().minusMinutes(10), confirmation.arrival());
        admin();
        var report = services.reports.report();
        assertEquals(522, report.seats());
        assertEquals(1013729, report.cents());
        assertEquals(6, report.events().stream().filter(e -> e.title().equals("Printmaking studio")).findFirst().orElseThrow().occupancyPercent());
        assertTrue(report.events().stream().anyMatch(e -> e.occupancyPercent() == 100));
        assertTrue(report.events().stream().anyMatch(e -> e.occupancyPercent() == 0));
        assertEquals(12, services.reports.report(Event.Kind.WORKSHOP, "").events().size());
        assertEquals(2, services.reports.report(null, "jazz").events().size());
    }
}
