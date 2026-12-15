package io.github.asturis.ersystem.persistence;

import io.github.asturis.ersystem.model.*;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The business rules live in two places on purpose: the Java model gives an early, specific message and
 * the database guarantees the rule for every writer. This test keeps the two copies in sync. For each
 * boundary value it asks the Java model and a raw SQL statement (no Java checks involved) and expects the
 * same answer from both.
 */
class RulesAgreeTest {
    private static final LocalDateTime START = LocalDateTime.of(2030, 1, 1, 9, 0);
    private Connection sql;
    private int day;

    @BeforeEach void open(@TempDir Path dir) throws Exception {
        String url = "jdbc:sqlite:" + dir.resolve("rules.db");
        new SqliteDatabase(url).close();
        sql = DriverManager.getConnection(url);
        sql.createStatement().execute("PRAGMA foreign_keys = ON");
        sql.createStatement().execute("INSERT INTO speakers(id, name) VALUES(1, 'Ada Brooks')");
        sql.createStatement().execute("INSERT INTO venues(id, name, seats) VALUES(1, 'Arena', " + Venue.MAX_SEATS + ")");
        sql.createStatement().execute("INSERT INTO venues(id, name, seats) VALUES(2, 'Room', 20)");
    }

    @AfterEach void close() throws Exception { sql.close(); }

    @Test void venueSeats() {
        for (int seats : new int[]{0, 1, Venue.MAX_SEATS, Venue.MAX_SEATS + 1}) {
            boolean valid = seats >= 1 && seats <= Venue.MAX_SEATS;
            assertEquals(valid, accepts(() -> new Venue(0, "Hall " + seats, seats)), "Java: venue with " + seats + " seats");
            assertEquals(valid, sqlAccepts("INSERT INTO venues(name, seats) VALUES('Hall " + seats + "', " + seats + ")"), "SQL: venue with " + seats + " seats");
        }
    }

    @Test void durationAndPrice() {
        for (int minutes : new int[]{0, 1, Event.Details.MAX_MINUTES, Event.Details.MAX_MINUTES + 1})
            agree(minutes >= 1 && minutes <= Event.Details.MAX_MINUTES, Event.Kind.LECTURE, 1, 10, minutes, 0, "duration " + minutes);
        for (int cents : new int[]{-1, 0, Event.Details.MAX_CENTS, Event.Details.MAX_CENTS + 1})
            agree(cents >= 0 && cents <= Event.Details.MAX_CENTS, Event.Kind.LECTURE, 1, 10, 60, cents, "price " + cents);
    }

    @Test void capacityPerTypeAndVenue() {
        for (var kind : Event.Kind.values())
            for (int capacity : new int[]{1, kind.maxCapacity(), kind.maxCapacity() + 1})
                agree(capacity <= kind.maxCapacity(), kind, 1, capacity, 60, 0, kind + " with " + capacity + " seats");
        for (int capacity : new int[]{20, 21})
            agree(capacity <= 20, Event.Kind.WORKSHOP, 2, capacity, 60, 0, "workshop of " + capacity + " in a 20-seat room");
    }

    @Test void managerScopeAndAdministratorLogin() {
        assertFalse(accepts(() -> new Manager(0, "Morgan", "Vale", "m@example.com", "morgan", null)));
        assertFalse(sqlAccepts("INSERT INTO users(first_name, last_name, email, login, password_hash, role) "
                + "VALUES('Morgan', 'Vale', 'm@example.com', 'morgan', 'h', 'MANAGER')"));
        assertTrue(sqlAccepts("INSERT INTO users(first_name, last_name, email, password_hash, role) "
                + "VALUES('First', 'Admin', 'a@example.com', 'h', 'ADMINISTRATOR')"));
        assertFalse(sqlAccepts("INSERT INTO users(first_name, last_name, email, password_hash, role) "
                + "VALUES('Second', 'Admin', 'b@example.com', 'h', 'ADMINISTRATOR')"), "only one administrator");
    }

    /** Each event gets its own day, so only the rule under test can reject it. */
    private void agree(boolean valid, Event.Kind kind, int venueId, int capacity, int minutes, int cents, String what) {
        var start = START.plusDays(day++);
        var venue = venueId == 1 ? new Venue(1, "Arena", Venue.MAX_SEATS) : new Venue(2, "Room", 20);
        boolean java = accepts(() -> kind.create(new Event.Details(0, "Event", venue, start, minutes,
                new Speaker(1, "Ada Brooks"), capacity, cents)));
        boolean database = sqlAccepts("INSERT INTO events(title, kind, venue_id, speaker_id, start, minutes, capacity, cents) "
                + "VALUES('Event', '" + kind.name() + "', " + venueId + ", 1, '" + start + "', " + minutes + ", " + capacity + ", " + cents + ")");
        assertEquals(valid, java, "Java: " + what);
        assertEquals(valid, database, "SQL: " + what);
    }

    private static boolean accepts(Runnable java) {
        try {
            java.run();
            return true;
        } catch (RuntimeException rejected) {
            return false;
        }
    }

    private boolean sqlAccepts(String statement) {
        try {
            sql.createStatement().executeUpdate(statement);
            return true;
        } catch (SQLException rejected) {
            return false;
        }
    }
}
