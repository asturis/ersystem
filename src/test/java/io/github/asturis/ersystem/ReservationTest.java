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
    private SqliteRepository db;
    private ReservationService service;
    private String url;

    @TempDir static Path shared;

    @BeforeAll static void fixture() throws Exception {
        try (var db = new SqliteRepository("jdbc:sqlite:" + shared.resolve("fixture.db"), KEYS)) {
            assertEquals(12, db.events().size());
            assertEquals(11, db.speakers().size());
        }
    }

    @BeforeEach void setup(@TempDir Path temp) throws Exception {
        Files.copy(shared.resolve("fixture.db"), temp.resolve("test.db"));
        url = "jdbc:sqlite:" + temp.resolve("test.db");
        db = new SqliteRepository(url);
        service = new ReservationService(db, db, db);
    }

    @AfterEach void close() throws Exception { db.close(); }

    private void admin() { service.login("admin@example.com", KEYS.admin()); }
    private void sam() { service.login("Sam", KEYS.participant()); }

    private Event.Details details(int seats) {
        return new Event.Details(0, "Test", "Room", LocalDateTime.now().plusDays(1),
                db.speakers().getFirst(), seats, 1001, 0, 0);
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
        assertThrows(IllegalStateException.class, service::events);
        assertThrows(IllegalArgumentException.class, () -> service.register("Test", "Person", "bad", "longpassword"));
        assertThrows(IllegalArgumentException.class, () -> service.register("Test", "Person", "test@example.com", "short"));
        assertThrows(IllegalArgumentException.class, () -> service.login("sam@example.com", "bad"));
        sam();
        assertThrows(IllegalStateException.class, () -> service.delete(service.events().getFirst()));
        assertThrows(IllegalStateException.class, service::speakers);
        service.logout();
        assertThrows(IllegalStateException.class, service::bookings);
    }

    @Test void persistenceAndCancellation() throws Exception {
        sam();
        Event event = service.events().getFirst();
        String reference = service.reserve(event, Event.Ticket.Student);
        assertThrows(IllegalStateException.class, () -> service.reserve(event, Event.Ticket.Standard));
        db.close();
        db = new SqliteRepository(url);
        service = new ReservationService(db, db, db);
        admin();
        assertEquals(reference, service.bookings().getFirst().reference());
        assertEquals(2000, service.events().getFirst().data().revenue());
        assertThrows(IllegalStateException.class, () -> service.delete(event));
        assertThrows(IllegalStateException.class, () -> service.delete(event.data().speaker()));
        service.cancel(service.bookings().getFirst());
        assertEquals(event.available(), service.events().getFirst().available());
        assertEquals(0, service.events().getFirst().data().revenue());
    }

    @Test void staleSeatCountAndPrivacy() {
        admin();
        service.save(new Workshop(details(1)));
        var lastSeat = service.events().getFirst();
        sam();
        service.reserve(lastSeat, Event.Ticket.Standard);
        Booking privateBooking = service.bookings().getFirst();
        service.register("Pat", "Rice", "Pat@example.com", "ChosenPass!");
        service.login("pat", "ChosenPass!");
        assertTrue(service.bookings().isEmpty());
        assertThrows(IllegalStateException.class, () -> service.cancel(privateBooking));
        assertThrows(IllegalStateException.class, () -> service.reserve(lastSeat, Event.Ticket.Standard));
        assertThrows(IllegalArgumentException.class, () -> service.reserve(service.events().getFirst(), Event.Ticket.Standard));
    }

    @Test void speakerAndEventCrud() {
        admin();
        service.save(new Speaker(0, "A new speaker"));
        var speaker = service.speakers().getFirst();
        service.save(new Speaker(speaker.id(), "A renamed speaker"));
        assertEquals("A renamed speaker", service.speakers().getFirst().name());
        service.delete(speaker);
        service.save(new Lecture(details(12)));
        var d = service.events().getFirst().data();
        service.save(new Concert(new Event.Details(d.id(), "Updated", d.venue(), d.start(), d.speaker(), 40, 100, 0, 0)));
        assertEquals("Updated", service.events().getFirst().data().title());
        service.delete(service.events().getFirst());
        assertEquals(12, service.events().size());
    }
    @Test void migrationDoesNotReseedOnRestart() throws Exception {
        admin();
        assertEquals(78, service.bookings().size());
        sam();
        assertEquals(3, service.bookings().size());
        service.cancel(service.bookings().getFirst());
        db.close();
        db = new SqliteRepository(url);
        service = new ReservationService(db, db, db);
        sam();
        assertEquals(2, service.bookings().size());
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
            assertThrows(Conflict.class, () -> new SqliteRepository(url, KEYS));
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
        Event old = service.events().getFirst();
        var d = old.data();
        service.save(old.kind().create(new Event.Details(d.id(), d.title(), d.venue(), d.start(), d.speaker(),
                d.capacity(), 1099, d.booked(), d.revenue())));
        sam();
        assertThrows(IllegalStateException.class, () -> service.reserve(old, Event.Ticket.Standard));
    }
    @Test void confirmedPriceSurvivesEditsAndTotalsStayExact() {
        admin();
        var event = service.events().stream().filter(e -> e.data().title().equals("Bookbinding")).findFirst().orElseThrow();
        var d = event.data();
        assertEquals(19329, d.revenue());
        assertEquals(1, event.available());
        service.save(event.kind().create(new Event.Details(d.id(), d.title(), d.venue(), d.start(), d.speaker(),
                d.capacity(), 1200, d.booked(), d.revenue())));
        long recorded = service.bookings().stream().filter(b -> b.event().data().id() == d.id())
                .mapToLong(Booking::cents).sum();
        assertEquals(19329, recorded);
        assertEquals(138969, service.events().stream().mapToLong(e -> e.data().revenue()).sum());
    }

    @Test void pastEventsAndInvalidPricesAreRejected() {
        admin();
        var d = details(8);
        var past = new Lecture(new Event.Details(0, "Expired", d.venue(), LocalDateTime.now().minusMinutes(1),
                d.speaker(), 10, 2500, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> service.save(past));
        assertThrows(IllegalArgumentException.class, () -> new Event.Details(0, d.title(), d.venue(), d.start(),
                d.speaker(), 10, -1, 0, 0));
        sam();
        assertThrows(IllegalArgumentException.class, () -> service.reserve(past, Event.Ticket.Standard));
    }
    @Test void managerIsRestrictedToAssignedKind() {
        admin();
        var lecture = service.events().stream().filter(e -> e.kind() == Event.Kind.Lecture).findFirst().orElseThrow();
        var outside = service.bookings().stream().filter(b -> b.event().kind() == Event.Kind.Concert).findFirst().orElseThrow();
        service.login("Morgan", KEYS.manager());
        assertEquals(4, service.events().size());
        assertTrue(service.bookings().stream().allMatch(b -> b.event().kind() == Event.Kind.Workshop));
        assertThrows(IllegalStateException.class, () -> service.cancel(outside));
        assertThrows(IllegalStateException.class, service::accounts);
        assertThrows(IllegalStateException.class, () -> service.save(lecture));
        assertThrows(IllegalStateException.class, () -> service.delete(lecture));
        assertThrows(IllegalStateException.class, () -> service.save(new Speaker(0, "Restricted")));
        var d = service.events().getFirst().data();
        service.save(new Workshop(new Event.Details(d.id(), d.title(), d.venue(), d.start(), d.speaker(),
                d.capacity(), 1520, d.booked(), d.revenue())));
        assertEquals(1520, service.events().getFirst().data().cents());
    }

    @Test void administratorControlsAccountLifecycle() {
        admin();
        service.manageAccount(0, "Lan", "Ward", "lan@example.com", Event.Kind.Concert, "ChosenPass!");
        var account = service.accounts().stream().filter(u -> "lan".equals(u.login())).findFirst().orElseThrow();
        assertEquals("lan2", service.register("LAN", "Other", "other@example.com", "OtherPass!"));
        assertThrows(IllegalStateException.class, () -> service.delete(service.current()));
        assertThrows(IllegalArgumentException.class, () -> service.login("Lan", "Ward"));
        service.login("Lan", "ChosenPass!");
        assertEquals(Event.Kind.Concert, service.current().scope());
        assertThrows(IllegalStateException.class, () -> service.manageAccount(0, "A", "B", "a@b.co", null, "ChosenPass!"));
        admin();
        service.manageAccount(account.id(), "Lan", "Fox", account.email(), null, "");
        service.login("Lan", "ChosenPass!");
        assertThrows(IllegalArgumentException.class, () -> service.login("Lan", "Fox"));
        admin();
        service.manageAccount(account.id(), "Lan", "Fox", account.email(), null, "ChangedPass!");
        assertThrows(IllegalArgumentException.class, () -> service.login("Lan", "ChosenPass!"));
        service.login("Lan", "ChangedPass!");
        assertEquals(User.Role.Participant, service.current().role());
        admin();
        service.delete(account);
        assertThrows(IllegalArgumentException.class, () -> service.login("Lan", "ChangedPass!"));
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
        db = new SqliteRepository(url);
        service = new ReservationService(db, db, db);
        admin();
        assertEquals(78, service.bookings().size());
        assertTrue(service.events().stream().allMatch(e -> e.data().minutes() == 60));
        assertEquals(138969, service.events().stream().mapToLong(e -> e.data().revenue()).sum());
    }

    @Test void firstRunHasNoDemoAccessAndOnlyOneAdmin() throws Exception {
        try (var local = new SqliteRepository("jdbc:sqlite::memory:")) {
            var session = new ReservationService(local, local, local);
            assertTrue(session.needsAdmin());
            session.setup("owner@example.com", KEYS.admin());
            assertFalse(session.needsAdmin());
            assertThrows(AccessDenied.class, () -> session.setup("second@example.com", KEYS.manager()));
            assertThrows(ValidationException.class, () -> session.login("Sam", KEYS.participant()));
            session.login("owner@example.com", KEYS.admin());
            assertTrue(session.events().isEmpty());
            assertEquals(1, session.accounts().size());
        }
    }

    @Test void duplicateNamesAreStableAndEmailsUnique() {
        assertEquals("sam2", service.register("SAM", "Smith", "s@example.com", KEYS.admin()));
        assertThrows(Conflict.class, () -> service.register("Sam", "Hart", "S@example.com", KEYS.manager()));
        service.login("Sam2", KEYS.admin());
        var user = service.current();
        admin();
        assertEquals("sam2", service.manageAccount(user.id(), "Sam", "Smith", user.email(), null, ""));
    }

    private Event slot(int id, String venue, LocalDateTime start, Speaker speaker, int minutes) {
        return new Lecture(new Event.Details(id, "Session", venue, start, speaker, 12, 1500, 0, 0, minutes));
    }

    @Test void overnightOverlapAndAdjacentSlots() {
        admin();
        var midnight = LocalDateTime.now().plusMonths(2).toLocalDate().atStartOfDay();
        var first = service.speakers().getFirst();
        var second = service.speakers().getLast();
        service.save(slot(0, "Room", midnight.minusMinutes(30), first, 90));
        var conflict = slot(0, "ROOM", midnight, second, 20);
        assertThrows(Conflict.class, () -> service.save(conflict));
        assertThrows(Conflict.class, () -> db.save(conflict));
        assertThrows(Conflict.class, () -> service.save(slot(0, "Elsewhere", midnight, first, 20)));
        service.save(slot(0, "Room", midnight.plusHours(1), first, 30));
        int id = service.events().getLast().data().id();
        assertThrows(Conflict.class, () -> db.save(slot(id, "Room", midnight.plusMinutes(59), first, 30)));
        assertThrows(ValidationException.class, () -> slot(0, "Room", midnight, first, 0));
    }

    @Test void staleDurationInvalidatesReservation() {
        admin();
        var offer = service.events().getFirst();
        var d = offer.data();
        service.save(offer.kind().create(new Event.Details(d.id(), d.title(), d.venue(), d.start(), d.speaker(),
                d.capacity(), d.cents(), d.booked(), d.revenue(), 75)));
        sam();
        assertThrows(Conflict.class, () -> service.reserve(offer, Event.Ticket.Standard));
    }

    @Test void revokedManagerCannotKeepUsingOldSession() {
        var other = new ReservationService(db, db, db);
        other.login("Morgan", KEYS.manager());
        var user = other.current();
        admin();
        service.manageAccount(user.id(), "Morgan", "Vale", user.email(), null, "");
        assertThrows(AccessDenied.class, other::events);
        assertThrows(AccessDenied.class, other::bookings);
    }

    @Test void changeOwnPasswordRequiresCurrentSecret() {
        admin();
        assertThrows(ValidationException.class, () -> service.changePassword("wrong", "ValidNewPass"));
        service.changePassword(KEYS.admin(), "ValidNewPass");
        assertThrows(ValidationException.class, this::admin);
        service.login("admin@example.com", "ValidNewPass");
        assertTrue(service.current().administrator());
    }
}
