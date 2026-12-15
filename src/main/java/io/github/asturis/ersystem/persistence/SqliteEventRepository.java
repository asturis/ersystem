package io.github.asturis.ersystem.persistence;

import io.github.asturis.ersystem.exception.ConflictException;
import io.github.asturis.ersystem.model.Event;
import io.github.asturis.ersystem.model.Speaker;
import io.github.asturis.ersystem.model.Venue;
import io.github.asturis.ersystem.repository.EventQuery;
import io.github.asturis.ersystem.repository.EventRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Stores events. Seats taken and ticket value are aggregated from {@code bookings} on every read. */
final class SqliteEventRepository implements EventRepository {
    /** Event columns with their venue, speaker and sales. Shared with the booking query. */
    static final String COLUMNS = """
        e.id event_id, e.title, e.kind, e.start, e.minutes, e.capacity, e.cents,
        v.id venue_id, v.name venue_name, v.seats venue_seats, s.id speaker_id, s.name speaker_name,
        (SELECT count(*) FROM bookings x WHERE x.event_id = e.id) booked,
        (SELECT coalesce(sum(x.price), 0) FROM bookings x WHERE x.event_id = e.id) revenue
        """;
    static final String JOINS = " JOIN venues v ON v.id = e.venue_id JOIN speakers s ON s.id = e.speaker_id ";

    private static final String SELECT = "SELECT " + COLUMNS + " FROM events e" + JOINS;

    private final SqliteDatabase db;

    SqliteEventRepository(SqliteDatabase db) { this.db = db; }

    /** Builds the subclass named in the kind column. */
    static Event read(ResultSet row) throws SQLException {
        var details = new Event.Details(row.getInt("event_id"), row.getString("title"),
                new Venue(row.getInt("venue_id"), row.getString("venue_name"), row.getInt("venue_seats")),
                LocalDateTime.parse(row.getString("start")), row.getInt("minutes"),
                new Speaker(row.getInt("speaker_id"), row.getString("speaker_name")),
                row.getInt("capacity"), row.getInt("cents"));
        return Event.Kind.valueOf(row.getString("kind"))
                .create(details, new Event.Sales(row.getInt("booked"), row.getLong("revenue")));
    }

    @Override public List<Event> find(EventQuery query) {
        if (query.kinds().isEmpty()) return List.of();
        List<Object> args = new ArrayList<>();
        query.kinds().forEach(kind -> args.add(kind.name()));
        args.add(SqliteDatabase.contains(query.text()));
        args.add(query.availableOnly() ? 1 : 0);
        return db.query(SELECT + """
                WHERE e.kind IN (%s)
                  AND (e.title || ' ' || v.name || ' ' || s.name) LIKE ? ESCAPE '\\'
                  AND (? = 0 OR (SELECT count(*) FROM bookings x WHERE x.event_id = e.id) < e.capacity)
                ORDER BY e.start, e.id
                """.formatted(SqliteDatabase.placeholders(query.kinds().size())),
                SqliteEventRepository::read, args.toArray());
    }

    @Override public Optional<Event> findById(int id) {
        return db.query(SELECT + "WHERE e.id = ?", SqliteEventRepository::read, id).stream().findFirst();
    }

    @Override public List<Event> overlapping(Event event) {
        var d = event.details();
        return db.query(SELECT + """
                WHERE e.id <> ? AND (e.venue_id = ? OR e.speaker_id = ?)
                  AND datetime(e.start) < datetime(?, '+' || ? || ' minutes')
                  AND datetime(?) < datetime(e.start, '+' || e.minutes || ' minutes')
                ORDER BY e.start
                """, SqliteEventRepository::read, d.id(), d.venue().id(), d.speaker().id(),
                d.start().toString(), d.minutes(), d.start().toString());
    }

    @Override public int save(Event event) {
        var d = event.details();
        Object[] values = {d.title(), event.kind().name(), d.venue().id(), d.speaker().id(), d.start().toString(),
                d.minutes(), d.capacity(), d.cents()};
        if (d.id() == 0) {
            return db.insert("""
                    INSERT INTO events(title, kind, venue_id, speaker_id, start, minutes, capacity, cents)
                    VALUES(?, ?, ?, ?, ?, ?, ?, ?)
                    """, values);
        }
        Object[] withId = java.util.Arrays.copyOf(values, values.length + 1);
        withId[values.length] = d.id();
        if (db.update("""
                UPDATE events SET title = ?, kind = ?, venue_id = ?, speaker_id = ?, start = ?, minutes = ?,
                       capacity = ?, cents = ?
                 WHERE id = ?
                """, withId) != 1)
            throw new ConflictException("This event no longer exists.");
        return d.id();
    }

    @Override public void delete(Event event) {
        int bookings = db.query("SELECT count(*) FROM bookings WHERE event_id = ?", row -> row.getInt(1), event.id())
                .getFirst();
        if (bookings > 0)
            throw new ConflictException("This event has " + bookings + " booking(s). Cancel them before deleting it.");
        db.update("DELETE FROM events WHERE id = ?", event.id());
    }
}
