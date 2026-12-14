package io.github.asturis.ersystem;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.nio.file.Files;
import java.sql.DriverManager;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class ReservationTest {
    private static final DemoData.Keys KEYS = DemoData.Keys.generate();
    private SqliteDatabase db;
    private ReservationService service;
    private String url;

    @TempDir static Path shared;

    @BeforeAll static void fixture() throws Exception {
        try (var db = new SqliteDatabase("jdbc:sqlite:" + shared.resolve("fixture.db"), KEYS)) {
            assertEquals(12, db.schedule().events().size());
            assertEquals(11, db.schedule().speakers().size());
        }
    }

    @BeforeEach void setup(@TempDir Path temp) throws Exception {
        Files.copy(shared.resolve("fixture.db"), temp.resolve("test.db"));
        url = "jdbc:sqlite:" + temp.resolve("test.db");
        db = new SqliteDatabase(url);
        service = new ReservationService(db.accounts(), db.schedule(), db.bookings());
    }

    @AfterEach void close() throws Exception { db.close(); }

    private void admin() { service.accounts.login("admin@example.com", KEYS.admin()); }
    private void sam() { service.accounts.login("Sam", KEYS.participant()); }

    private Event.Details details(int seats) {
        return new Event.Details(0, "Test", "Room", LocalDateTime.now().plusDays(1),
                db.schedule().speakers().getFirst(), seats, 1001, 0, 0);
    }

    @Test void pricingAndLimits() {
        var d = details(30);
        assertEquals(801, new Workshop(d).price(Event.Ticket.Student));
        assertEquals(501, new Lecture(d).price(Event.Ticket.Student));
        assertEquals(901, new Concert(d).price(Event.Ticket.Student));
        assertEquals(1001, new Workshop(d).price(Event.Ticket.Standard));
        assertThrows(IllegalArgumentException.class, () -> new Workshop(details(31)));
        assertThrows(IllegalArgumentException.class, () -> new Lecture(details(301)));
        assertThrows(IllegalArgumentException.class, () -> new Concert(details(2001)));
        assertThrows(IllegalArgumentException.class, () -> details(0));
    }

    @Test void rolesAndValidation() {
        assertThrows(IllegalStateException.class, service.schedule::events);
        assertThrows(IllegalArgumentException.class, () -> service.accounts.register("Test", "Person", "bad", "longpassword"));
        assertThrows(IllegalArgumentException.class, () -> service.accounts.register("Test", "Person", "test@example.com", "short"));
        assertThrows(IllegalArgumentException.class, () -> service.accounts.login("sam@example.com", "bad"));
        sam();
        assertThrows(IllegalStateException.class, () -> service.schedule.delete(service.schedule.events().getFirst()));
        assertThrows(IllegalStateException.class, service.schedule::speakers);
        service.accounts.logout();
        assertThrows(IllegalStateException.class, service.bookings::bookings);
    }

    @Test void persistenceAndCancellation() throws Exception {
        sam();
        Event event = service.schedule.events().getFirst();
        String reference = service.bookings.reserve(event, Event.Ticket.Student).reference();
        assertThrows(IllegalStateException.class, () -> service.bookings.reserve(event, Event.Ticket.Standard));
        db.close();
        db = new SqliteDatabase(url);
        service = new ReservationService(db.accounts(), db.schedule(), db.bookings());
        admin();
        assertEquals(reference, service.bookings.bookings().getFirst().reference());
        assertEquals(2000, service.schedule.events().getFirst().data().revenue());
        assertThrows(IllegalStateException.class, () -> service.schedule.delete(event));
        assertThrows(IllegalStateException.class, () -> service.schedule.delete(event.data().speaker()));
        service.bookings.cancel(service.bookings.bookings().getFirst());
        assertEquals(event.available(), service.schedule.events().getFirst().available());
        assertEquals(0, service.schedule.events().getFirst().data().revenue());
    }

    @Test void staleSeatCountAndPrivacy() {
        admin();
        service.schedule.save(new Workshop(details(1)));
        var lastSeat = service.schedule.events().getFirst();
        sam();
        service.bookings.reserve(lastSeat, Event.Ticket.Standard);
        Booking privateBooking = service.bookings.bookings().getFirst();
        service.accounts.register("Pat", "Rice", "Pat@example.com", "ChosenPass!");
        service.accounts.login("pat", "ChosenPass!");
        assertTrue(service.bookings.bookings().isEmpty());
        assertThrows(IllegalStateException.class, () -> service.bookings.cancel(privateBooking));
        assertThrows(IllegalStateException.class, () -> service.bookings.reserve(lastSeat, Event.Ticket.Standard));
        assertThrows(IllegalArgumentException.class, () -> service.bookings.reserve(service.schedule.events().getFirst(), Event.Ticket.Standard));
    }

    @Test void speakerAndEventCrud() {
        admin();
        service.schedule.save(new Speaker(0, "A new speaker"));
        var speaker = service.schedule.speakers().getFirst();
        service.schedule.save(new Speaker(speaker.id(), "A renamed speaker"));
        assertEquals("A renamed speaker", service.schedule.speakers().getFirst().name());
        service.schedule.delete(speaker);
        service.schedule.save(new Lecture(details(12)));
        var d = service.schedule.events().getFirst().data();
        service.schedule.save(new Concert(new Event.Details(d.id(), "Updated", d.venue(), d.start(), d.speaker(), 40, 100, 0, 0)));
        assertEquals("Updated", service.schedule.events().getFirst().data().title());
        service.schedule.delete(service.schedule.events().getFirst());
        assertEquals(12, service.schedule.events().size());
    }
    @Test void migrationDoesNotReseedOnRestart() throws Exception {
        admin();
        assertEquals(78, service.bookings.bookings().size());
        sam();
        assertEquals(3, service.bookings.bookings().size());
        service.bookings.cancel(service.bookings.bookings().getFirst());
        db.close();
        db = new SqliteDatabase(url);
        service = new ReservationService(db.accounts(), db.schedule(), db.bookings());
        sam();
        assertEquals(2, service.bookings.bookings().size());
        try (var connection = DriverManager.getConnection(url);
             var sql = connection.createStatement();
             var rows = sql.executeQuery("PRAGMA user_version")) {
            assertTrue(rows.next());
            assertEquals(4, rows.getInt(1));
        }
        try (var connection = DriverManager.getConnection(url); var sql = connection.createStatement()) {
            try (var integrity = sql.executeQuery("PRAGMA integrity_check")) {
                assertTrue(integrity.next());
                assertEquals("ok", integrity.getString(1));
            }
            try (var violations = sql.executeQuery("PRAGMA foreign_key_check")) {
                assertFalse(violations.next());
            }
        }
    }

    @Test void failedUpgradeRollsBackDataAndVersion() throws Exception {
        db.close();
        try (var connection = DriverManager.getConnection(url); var sql = connection.createStatement()) {
            removeDuration(sql);
            sql.executeUpdate("PRAGMA user_version=0");
            sql.executeUpdate("DELETE FROM bookings");
            sql.executeUpdate("DELETE FROM events");
            sql.executeUpdate("DELETE FROM speakers");
            sql.executeUpdate("DELETE FROM users");
            sql.executeUpdate("DROP INDEX unique_login");
            sql.executeUpdate("ALTER TABLE users DROP COLUMN scope");
            sql.executeUpdate("ALTER TABLE users DROP COLUMN login");
            sql.executeUpdate("CREATE TRIGGER reject_insert BEFORE INSERT ON bookings BEGIN SELECT RAISE(ABORT,'test failure'); END");
            assertThrows(Conflict.class, () -> new SqliteDatabase(url, KEYS));
            try (var row = sql.executeQuery("SELECT (SELECT count(*) FROM users), (SELECT count(*) FROM events), user_version FROM pragma_user_version")) {
                assertTrue(row.next());
                assertEquals(0, row.getInt(1));
                assertEquals(0, row.getInt(2));
                assertEquals(0, row.getInt(3));
            }
        }
    }

    @Test void changedOfferCannotBeBookedAtOldPrice() {
        admin();
        Event old = service.schedule.events().getFirst();
        var d = old.data();
        service.schedule.save(old.kind().create(new Event.Details(d.id(), d.title(), d.venue(), d.start(), d.speaker(),
                d.capacity(), 1099, d.booked(), d.revenue())));
        sam();
        assertThrows(IllegalStateException.class, () -> service.bookings.reserve(old, Event.Ticket.Standard));
    }
    @Test void confirmedPriceSurvivesEditsAndTotalsStayExact() {
        admin();
        var event = service.schedule.events().stream().filter(e -> e.data().title().equals("Bookbinding")).findFirst().orElseThrow();
        var d = event.data();
        assertEquals(19329, d.revenue());
        assertEquals(1, event.available());
        service.schedule.save(event.kind().create(new Event.Details(d.id(), d.title(), d.venue(), d.start(), d.speaker(),
                d.capacity(), 1200, d.booked(), d.revenue())));
        long recorded = service.bookings.bookings().stream().filter(b -> b.event().data().id() == d.id())
                .mapToLong(Booking::cents).sum();
        assertEquals(19329, recorded);
        assertEquals(138969, service.schedule.events().stream().mapToLong(e -> e.data().revenue()).sum());
    }

    @Test void pastEventsAndInvalidPricesAreRejected() {
        admin();
        var d = details(8);
        var past = new Lecture(new Event.Details(0, "Expired", d.venue(), LocalDateTime.now().minusMinutes(20),
                d.speaker(), 10, 2500, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> service.schedule.save(past));
        assertThrows(IllegalArgumentException.class, () -> new Event.Details(0, d.title(), d.venue(), d.start(),
                d.speaker(), 10, -1, 0, 0));
        sam();
        assertThrows(IllegalArgumentException.class, () -> service.bookings.reserve(past, Event.Ticket.Standard));
    }
    @Test void managerIsRestrictedToAssignedKind() {
        admin();
        var lecture = service.schedule.events().stream().filter(e -> e.kind() == Event.Kind.Lecture).findFirst().orElseThrow();
        var outside = service.bookings.bookings().stream().filter(b -> b.event().kind() == Event.Kind.Concert).findFirst().orElseThrow();
        service.accounts.login("Morgan", KEYS.manager());
        assertEquals(4, service.schedule.events().size());
        assertTrue(service.bookings.bookings().stream().allMatch(b -> b.event().kind() == Event.Kind.Workshop));
        assertThrows(IllegalStateException.class, () -> service.bookings.cancel(outside));
        assertThrows(IllegalStateException.class, service.accounts::accounts);
        assertThrows(IllegalStateException.class, () -> service.schedule.save(lecture));
        assertThrows(IllegalStateException.class, () -> service.schedule.delete(lecture));
        assertThrows(IllegalStateException.class, () -> service.schedule.save(new Speaker(0, "Restricted")));
        var d = service.schedule.events().getFirst().data();
        service.schedule.save(new Workshop(new Event.Details(d.id(), d.title(), d.venue(), d.start(), d.speaker(),
                d.capacity(), 1520, d.booked(), d.revenue())));
        assertEquals(1520, service.schedule.events().getFirst().data().cents());
    }

    @Test void administratorControlsAccountLifecycle() {
        admin();
        service.accounts.manageAccount(0, "Lan", "Ward", "lan@example.com", Event.Kind.Concert, "ChosenPass!");
        var account = service.accounts.accounts().stream().filter(u -> "lan".equals(u.login())).findFirst().orElseThrow();
        assertEquals("lan2", service.accounts.register("LAN", "Other", "other@example.com", "OtherPass!"));
        assertThrows(IllegalStateException.class, () -> service.accounts.delete(service.accounts.current()));
        assertThrows(IllegalArgumentException.class, () -> service.accounts.login("Lan", "Ward"));
        service.accounts.login("Lan", "ChosenPass!");
        assertEquals(Event.Kind.Concert, service.accounts.current().scope());
        assertThrows(IllegalStateException.class, () -> service.accounts.manageAccount(0, "A", "B", "a@b.co", null, "ChosenPass!"));
        admin();
        service.accounts.manageAccount(account.id(), "Lan", "Fox", account.email(), null, "");
        service.accounts.login("Lan", "ChosenPass!");
        assertThrows(IllegalArgumentException.class, () -> service.accounts.login("Lan", "Fox"));
        admin();
        service.accounts.manageAccount(account.id(), "Lan", "Fox", account.email(), null, "ChangedPass!");
        assertThrows(IllegalArgumentException.class, () -> service.accounts.login("Lan", "ChosenPass!"));
        service.accounts.login("Lan", "ChangedPass!");
        assertEquals(User.Role.Participant, service.accounts.current().role());
        admin();
        service.accounts.delete(account);
        assertThrows(IllegalArgumentException.class, () -> service.accounts.login("Lan", "ChangedPass!"));
    }

    private void removeDuration(java.sql.Statement sql) throws Exception {
        sql.executeUpdate("DROP TRIGGER schedule_INSERT");
        sql.executeUpdate("DROP TRIGGER schedule_UPDATE");
        sql.executeUpdate("ALTER TABLE events DROP COLUMN minutes");
        sql.executeUpdate("PRAGMA user_version=3");
    }

    @Test void previousVersionPreservesAccountsBookingsAndPrices() throws Exception {
        db.close();
        try (var connection = DriverManager.getConnection(url); var sql = connection.createStatement()) {
            removeDuration(sql);
        }
        db = new SqliteDatabase(url);
        service = new ReservationService(db.accounts(), db.schedule(), db.bookings());
        admin();
        assertEquals(78, service.bookings.bookings().size());
        assertTrue(service.schedule.events().stream().allMatch(e -> e.data().minutes() == 60));
        assertEquals(138969, service.schedule.events().stream().mapToLong(e -> e.data().revenue()).sum());
    }

    @Test void firstRunHasNoDemoAccessAndOnlyOneAdmin() throws Exception {
        try (var local = new SqliteDatabase("jdbc:sqlite::memory:")) {
            var session = new ReservationService(local.accounts(), local.schedule(), local.bookings());
            assertTrue(session.accounts.needsAdmin());
            session.accounts.setup("owner@example.com", KEYS.admin());
            assertFalse(session.accounts.needsAdmin());
            assertThrows(AccessDenied.class, () -> session.accounts.setup("second@example.com", KEYS.manager()));
            assertThrows(ValidationException.class, () -> session.accounts.login("Sam", KEYS.participant()));
            session.accounts.login("owner@example.com", KEYS.admin());
            assertTrue(session.schedule.events().isEmpty());
            assertEquals(1, session.accounts.accounts().size());
        }
    }

    @Test void duplicateNamesAreStableAndEmailsUnique() {
        assertEquals("sam2", service.accounts.register("SAM", "Smith", "s@example.com", KEYS.admin()));
        assertThrows(Conflict.class, () -> service.accounts.register("Sam", "Hart", "S@example.com", KEYS.manager()));
        service.accounts.login("Sam2", KEYS.admin());
        var user = service.accounts.current();
        admin();
        assertEquals("sam2", service.accounts.manageAccount(user.id(), "Sam", "Smith", user.email(), null, ""));
    }

    private Event slot(int id, String venue, LocalDateTime start, Speaker speaker, int minutes) {
        return new Lecture(new Event.Details(id, "Session", venue, start, speaker, 12, 1500, 0, 0, minutes));
    }

    @Test void overnightOverlapAndAdjacentSlots() {
        admin();
        var midnight = LocalDateTime.now().plusMonths(2).toLocalDate().atStartOfDay();
        var first = service.schedule.speakers().getFirst();
        var second = service.schedule.speakers().getLast();
        service.schedule.save(slot(0, "Room", midnight.minusMinutes(30), first, 90));
        var conflict = slot(0, "ROOM", midnight, second, 20);
        assertThrows(Conflict.class, () -> service.schedule.save(conflict));
        assertThrows(Conflict.class, () -> db.schedule().save(conflict));
        assertThrows(Conflict.class, () -> service.schedule.save(slot(0, "Elsewhere", midnight, first, 20)));
        service.schedule.save(slot(0, "Room", midnight.plusHours(1), first, 30));
        int id = service.schedule.events().getLast().data().id();
        assertThrows(Conflict.class, () -> db.schedule().save(slot(id, "Room", midnight.plusMinutes(59), first, 30)));
        assertThrows(ValidationException.class, () -> slot(0, "Room", midnight, first, 0));
    }

    @Test void staleDurationInvalidatesReservation() {
        admin();
        var offer = service.schedule.events().getFirst();
        var d = offer.data();
        service.schedule.save(offer.kind().create(new Event.Details(d.id(), d.title(), d.venue(), d.start(), d.speaker(),
                d.capacity(), d.cents(), d.booked(), d.revenue(), 75)));
        sam();
        assertThrows(Conflict.class, () -> service.bookings.reserve(offer, Event.Ticket.Standard));
    }

    @Test void revokedManagerCannotKeepUsingOldSession() {
        var other = new ReservationService(db.accounts(), db.schedule(), db.bookings());
        other.accounts.login("Morgan", KEYS.manager());
        var user = other.accounts.current();
        admin();
        service.accounts.manageAccount(user.id(), "Morgan", "Vale", user.email(), null, "");
        assertThrows(AccessDenied.class, other.schedule::events);
        assertThrows(AccessDenied.class, other.bookings::bookings);
    }

    @Test void changeOwnPasswordRequiresCurrentSecret() {
        admin();
        assertThrows(ValidationException.class, () -> service.accounts.changePassword("wrong", "ValidNewPass"));
        service.accounts.changePassword(KEYS.admin(), "ValidNewPass");
        assertThrows(ValidationException.class, this::admin);
        service.accounts.login("admin@example.com", "ValidNewPass");
        assertTrue(service.accounts.current().administrator());
    }

    @Test void categoryAdviceHandlesMidnightAndLargeVenues() {
        var midnight = LocalDateTime.now().plusDays(2).toLocalDate().atStartOfDay();
        Event.Details small = slot(0, "Room", midnight, db.schedule().speakers().getFirst(), 60).data();
        assertEquals(midnight.minusMinutes(10), new Workshop(small).recommendedArrival());
        assertEquals(midnight, new Lecture(small).recommendedArrival());
        var smallConcert = details(300);
        assertEquals(smallConcert.start().minusMinutes(15), new Concert(smallConcert).recommendedArrival());
        var large = details(301);
        assertEquals(large.start().minusMinutes(30), new Concert(large).recommendedArrival());
    }

    @Test void bookingDeadlineDependsOnEventType() {
        var speakers = db.schedule().speakers();
        var now = LocalDateTime.now().withNano(0);
        // Stored directly: the schedule service only accepts future events.
        db.schedule().save(new Workshop(new Event.Details(0, "Soon", "Studio A", now.plusMinutes(90),
                speakers.get(0), 10, 1000, 0, 0)));
        db.schedule().save(new Lecture(new Event.Details(0, "Started", "Hall A", now.minusMinutes(5),
                speakers.get(1), 10, 1000, 0, 0)));
        db.schedule().save(new Concert(new Event.Details(0, "Playing", "Stage A", now.minusMinutes(5),
                speakers.get(2), 10, 1000, 0, 0)));
        sam();
        var events = service.schedule.events();
        Event soon = find(events, "Soon"), started = find(events, "Started"), playing = find(events, "Playing");
        assertFalse(soon.bookable());
        var error = assertThrows(ValidationException.class, () -> service.bookings.reserve(soon, Event.Ticket.Standard));
        assertTrue(error.getMessage().contains("two hours"));
        assertTrue(started.bookable());
        assertEquals("ER-", service.bookings.reserve(started, Event.Ticket.Student).reference().substring(0, 3));
        assertFalse(playing.bookable());
        assertThrows(ValidationException.class, () -> service.bookings.reserve(playing, Event.Ticket.Standard));
        assertEquals(now.plusMinutes(90).minusHours(2), soon.bookingDeadline());
        assertEquals(started.data().start().plusMinutes(15), started.bookingDeadline());
        assertEquals(playing.data().start(), playing.bookingDeadline());
    }

    private static Event find(java.util.List<Event> events, String title) {
        return events.stream().filter(e -> e.data().title().equals(title)).findFirst().orElseThrow();
    }

    @Test void reportRequiresStaffAndRoundsOccupancy() {
        sam();
        assertThrows(AccessDenied.class, service.schedule::report);
        var event = service.schedule.events().getFirst();
        var confirmation = service.bookings.reserve(event, Event.Ticket.Student);
        assertEquals(2000, confirmation.cents());
        assertEquals(event.data().start().minusMinutes(10), confirmation.arrival());
        assertEquals(confirmation.reference(), service.bookings.bookings().getFirst().reference());
        admin();
        var report = service.schedule.report();
        assertEquals(79, report.seats());
        assertEquals(140969, report.cents());
        assertEquals(6, report.events().getFirst().occupancyPercent());
        assertTrue(report.events().stream().anyMatch(e -> e.occupancyPercent() == 100));
        assertTrue(report.events().stream().anyMatch(e -> e.occupancyPercent() == 0));
    }
}
