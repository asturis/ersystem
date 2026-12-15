package io.github.asturis.ersystem.persistence;

import io.github.asturis.ersystem.model.Event;
import io.github.asturis.ersystem.model.Venue;
import java.util.List;

/**
 * Table definitions. Seven tables in third normal form: every fact is stored once and referenced by key.
 * Seats taken and ticket value are never stored; they are counted from {@code bookings}.
 * Triggers repeat the business rules inside the write, so a second window or a direct insert cannot
 * break them. Their messages are full sentences because they reach the user.
 * Each limit is written once: the CHECK bounds come from {@link Venue#MAX_SEATS} and the
 * {@link Event.Details} constants, and the type limits are copied from {@link Event.Kind} into
 * event_types. RulesAgreeTest checks that Java and SQL accept and reject the same boundary values.
 */
final class Schema {
    private Schema() {}

    private static final List<String> TABLES = List.of("""
        CREATE TABLE event_types(
          code TEXT PRIMARY KEY,
          max_capacity INTEGER NOT NULL CHECK(max_capacity > 0))
        """, """
        CREATE TABLE ticket_types(
          code TEXT PRIMARY KEY)
        """, """
        CREATE TABLE users(
          id INTEGER PRIMARY KEY,
          first_name TEXT NOT NULL CHECK(length(trim(first_name)) > 0),
          last_name TEXT NOT NULL CHECK(length(trim(last_name)) > 0),
          email TEXT NOT NULL UNIQUE,
          login TEXT UNIQUE,
          password_hash TEXT NOT NULL,
          role TEXT NOT NULL CHECK(role IN ('ADMINISTRATOR','MANAGER','PARTICIPANT')),
          scope TEXT REFERENCES event_types(code),
          CHECK((role = 'MANAGER') = (scope IS NOT NULL)),
          CHECK((role = 'ADMINISTRATOR') = (login IS NULL)))
        """, """
        CREATE TABLE speakers(
          id INTEGER PRIMARY KEY,
          name TEXT NOT NULL UNIQUE COLLATE NOCASE CHECK(length(trim(name)) > 0))
        """, """
        CREATE TABLE venues(
          id INTEGER PRIMARY KEY,
          name TEXT NOT NULL UNIQUE COLLATE NOCASE CHECK(length(trim(name)) > 0),
          seats INTEGER NOT NULL CHECK(seats BETWEEN 1 AND %d))
        """.formatted(Venue.MAX_SEATS), """
        CREATE TABLE events(
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          title TEXT NOT NULL CHECK(length(trim(title)) > 0),
          kind TEXT NOT NULL REFERENCES event_types(code),
          venue_id INTEGER NOT NULL REFERENCES venues(id),
          speaker_id INTEGER NOT NULL REFERENCES speakers(id),
          start TEXT NOT NULL,
          minutes INTEGER NOT NULL CHECK(minutes BETWEEN 1 AND %d),
          capacity INTEGER NOT NULL CHECK(capacity > 0),
          cents INTEGER NOT NULL CHECK(cents BETWEEN 0 AND %d))
        """.formatted(Event.Details.MAX_MINUTES, Event.Details.MAX_CENTS), """
        CREATE TABLE bookings(
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          participant_id INTEGER NOT NULL REFERENCES users(id),
          event_id INTEGER NOT NULL REFERENCES events(id),
          ticket TEXT NOT NULL REFERENCES ticket_types(code),
          price INTEGER NOT NULL CHECK(price >= 0),
          booked_at TEXT NOT NULL,
          UNIQUE(event_id, participant_id))
        """);

    private static final List<String> INDEXES = List.of(
        "CREATE UNIQUE INDEX one_administrator ON users(role) WHERE role = 'ADMINISTRATOR'",
        "CREATE INDEX events_by_start ON events(start)",
        "CREATE INDEX events_by_venue ON events(venue_id)",
        "CREATE INDEX events_by_speaker ON events(speaker_id)",
        "CREATE INDEX bookings_by_participant ON bookings(participant_id)");

    /** Overlap test shared by both event triggers: a.start < b.end AND b.start < a.end. */
    private static final String OVERLAP = """
        EXISTS (SELECT 1 FROM events e WHERE e.id <> NEW.id
          AND (e.venue_id = NEW.venue_id OR e.speaker_id = NEW.speaker_id)
          AND datetime(e.start) < datetime(NEW.start, '+' || NEW.minutes || ' minutes')
          AND datetime(NEW.start) < datetime(e.start, '+' || e.minutes || ' minutes'))
        """;

    private static final String EVENT_RULES = """
          SELECT RAISE(ABORT, 'The capacity is larger than the venue.')
            WHERE NEW.capacity > (SELECT seats FROM venues WHERE id = NEW.venue_id);
          SELECT RAISE(ABORT, 'The capacity is larger than this event type allows.')
            WHERE NEW.capacity > (SELECT max_capacity FROM event_types WHERE code = NEW.kind);
          SELECT RAISE(ABORT, 'The venue or the speaker is busy during that time.') WHERE %s;
        """.formatted(OVERLAP);

    private static final List<String> TRIGGERS = List.of(
        "CREATE TRIGGER event_insert BEFORE INSERT ON events BEGIN\n" + EVENT_RULES + "END",
        "CREATE TRIGGER event_update BEFORE UPDATE ON events BEGIN\n" + EVENT_RULES + """
          SELECT RAISE(ABORT, 'The capacity cannot be lower than the seats already booked.')
            WHERE NEW.capacity < (SELECT count(*) FROM bookings WHERE event_id = OLD.id);
        END""", """
        CREATE TRIGGER venue_seats BEFORE UPDATE OF seats ON venues BEGIN
          SELECT RAISE(ABORT, 'An event at this venue needs more seats.')
            WHERE EXISTS (SELECT 1 FROM events WHERE venue_id = NEW.id AND capacity > NEW.seats);
        END""", """
        CREATE TRIGGER booking_insert BEFORE INSERT ON bookings BEGIN
          SELECT RAISE(ABORT, 'Only participant accounts can hold tickets.')
            WHERE (SELECT role FROM users WHERE id = NEW.participant_id) <> 'PARTICIPANT';
          SELECT RAISE(ABORT, 'This event is full.')
            WHERE (SELECT count(*) FROM bookings WHERE event_id = NEW.event_id)
               >= (SELECT capacity FROM events WHERE id = NEW.event_id);
        END""", """
        CREATE TRIGGER role_change BEFORE UPDATE OF role ON users BEGIN
          SELECT RAISE(ABORT, 'Only accounts without bookings can become managers.')
            WHERE NEW.role <> 'PARTICIPANT' AND EXISTS (SELECT 1 FROM bookings WHERE participant_id = NEW.id);
        END""");

    static void create(SqliteDatabase db) {
        for (String sql : TABLES) db.update(sql);
        for (String sql : INDEXES) db.update(sql);
        for (String sql : TRIGGERS) db.update(sql);
        for (var kind : Event.Kind.values())
            db.update("INSERT INTO event_types(code, max_capacity) VALUES(?, ?)", kind.name(), kind.maxCapacity());
        for (var ticket : Event.Ticket.values())
            db.update("INSERT INTO ticket_types(code) VALUES(?)", ticket.name());
    }
}
