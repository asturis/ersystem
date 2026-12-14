package io.github.asturis.ersystem;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Stores reservations. Each booking row is one occupied seat at its agreed price. */
final class SqliteBookingRepository implements BookingRepository {
    private final SqliteDatabase db;
    private final ScheduleRepository schedule;

    SqliteBookingRepository(SqliteDatabase db, ScheduleRepository schedule) {
        this.db = db;
        this.schedule = schedule;
    }

    // Restrict roster rows in SQL before any participant details reach the caller.
    @Override public List<Booking> bookings(User viewer) {
        Map<Integer, Event> byId = new HashMap<>();
        for (Event event : schedule.events()) byId.put(event.data().id(), event);
        return db.query("""
            SELECT b.id ref,b.event_id,b.ticket,b.price,u.id,u.name,u.email,u.organizer,u.login,u.scope
            FROM bookings b JOIN users u ON u.id=b.participant
            JOIN events e ON e.id=b.event_id
            WHERE ?=1 OR e.kind=? OR (?=0 AND participant=?) ORDER BY b.id DESC
            """, r -> new Booking(r.getInt("ref"), SqliteAccountRepository.user(r), byId.get(r.getInt("event_id")),
                        Event.Ticket.valueOf(r.getString("ticket")), r.getInt("price")),
                viewer.administrator() ? 1 : 0, viewer.scope() == null ? null : viewer.scope().name(),
                viewer.staff() ? 1 : 0, viewer.id());
    }

    @Override public int reserve(User participant, Event event, Event.Ticket ticket) {
        var d = event.data();
        if (!db.query("SELECT 1 FROM bookings WHERE participant=? AND event_id=?", r -> true,
                participant.id(), d.id()).isEmpty())
            throw new Conflict("You already reserved this event.");
        // A second window may have changed the price or schedule since the dialog opened.
        int inserted = db.update("""
            INSERT INTO bookings(participant,event_id,ticket,price)
            SELECT ?,id,?,? FROM events WHERE id=? AND cents=? AND kind=? AND start=? AND title=? AND venue=?
              AND minutes=? AND speaker_id=? AND EXISTS (SELECT 1 FROM speakers WHERE id=speaker_id AND name=?)
            """, participant.id(), ticket.name(), event.price(ticket), d.id(), d.cents(), event.kind().name(),
                d.start().toString(), d.title(), d.venue(), d.minutes(), d.speaker().id(), d.speaker().name());
        if (inserted != 1) throw new Conflict("Event changed. Reopen Events to check the details.");
        return db.query("SELECT last_insert_rowid()", r -> r.getInt(1)).getFirst();
    }

    @Override public int seatsLeft(Event event) {
        return db.query("""
            SELECT e.capacity - (SELECT count(*) FROM bookings b WHERE b.event_id=e.id) FROM events e WHERE e.id=?
            """, r -> r.getInt(1), event.data().id()).stream().findFirst().orElse(0);
    }

    @Override public void cancel(Booking booking) {
        int deleted = db.update("DELETE FROM bookings WHERE id=? AND participant=?",
                booking.id(), booking.participant().id());
        if (deleted != 1) throw new Conflict("This reservation is no longer available.");
    }
}
