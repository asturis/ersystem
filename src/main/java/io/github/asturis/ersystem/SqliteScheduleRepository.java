package io.github.asturis.ersystem;

import java.time.LocalDateTime;
import java.util.List;

/** Stores speakers and events. Seat counts and ticket value are aggregated from bookings on read. */
final class SqliteScheduleRepository implements ScheduleRepository {
    private final SqliteDatabase db;

    SqliteScheduleRepository(SqliteDatabase db) { this.db = db; }

    @Override public List<Speaker> speakers() {
        return db.query("SELECT id,name FROM speakers ORDER BY name", r -> new Speaker(r.getInt(1), r.getString(2)));
    }

    @Override public void save(Speaker speaker) {
        if (!db.query("SELECT 1 FROM speakers WHERE name=? AND id<>?", r -> true, speaker.name(), speaker.id()).isEmpty())
            throw new Conflict("A speaker with this name already exists.");
        if (speaker.id() == 0) db.update("INSERT INTO speakers(name) VALUES(?)", speaker.name());
        else db.update("UPDATE speakers SET name=? WHERE id=?", speaker.name(), speaker.id());
    }

    @Override public void delete(Speaker speaker) {
        db.update("DELETE FROM speakers WHERE id=?", speaker.id());
    }

    // COUNT(b.id) ignores the null side of the left join, so empty events have zero bookings.
    @Override public List<Event> events() {
        return db.query("""
            SELECT e.*, s.name, count(b.id) booked, coalesce(sum(b.price),0) revenue
            FROM events e JOIN speakers s ON s.id=e.speaker_id
            LEFT JOIN bookings b ON b.event_id=e.id GROUP BY e.id ORDER BY e.start
            """, r -> Event.Kind.valueOf(r.getString("kind")).create(new Event.Details(
                r.getInt("id"), r.getString("title"), r.getString("venue"), LocalDateTime.parse(r.getString("start")),
                new Speaker(r.getInt("speaker_id"), r.getString("name")), r.getInt("capacity"),
                r.getInt("cents"), r.getInt("booked"), r.getLong("revenue"), r.getInt("minutes"))));
    }

    @Override public void save(Event event) {
        var d = event.data();
        String sql = d.id() == 0
                ? "INSERT INTO events(title,venue,kind,start,speaker_id,capacity,cents,minutes,id) VALUES(?,?,?,?,?,?,?,?,?)"
                : "UPDATE events SET title=?,venue=?,kind=?,start=?,speaker_id=?,capacity=?,cents=?,minutes=? WHERE id=?";
        db.update(sql, d.title(), d.venue(), event.kind().name(), d.start().toString(), d.speaker().id(),
                d.capacity(), d.cents(), d.minutes(), d.id() == 0 ? null : d.id());
    }

    @Override public void delete(Event event) {
        int bookings = db.query("SELECT count(*) FROM bookings WHERE event_id=?", r -> r.getInt(1),
                event.data().id()).getFirst();
        if (bookings > 0)
            throw new Conflict("This event has " + bookings + " booking(s). Cancel them before deleting it.");
        db.update("DELETE FROM events WHERE id=?", event.data().id());
    }
}
