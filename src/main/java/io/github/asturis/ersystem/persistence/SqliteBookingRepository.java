package io.github.asturis.ersystem.persistence;

import io.github.asturis.ersystem.exception.ConflictException;
import io.github.asturis.ersystem.model.Booking;
import io.github.asturis.ersystem.model.Event;
import io.github.asturis.ersystem.model.User;
import io.github.asturis.ersystem.repository.BookingQuery;
import io.github.asturis.ersystem.repository.BookingRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** Stores reservations. Visibility and search are both applied in SQL, before rows leave the database. */
final class SqliteBookingRepository implements BookingRepository {
    private static final String SELECT = "SELECT b.id booking_id, b.ticket, b.price, b.booked_at, "
            + SqliteAccountRepository.COLUMNS + ", " + SqliteEventRepository.COLUMNS + """
             FROM bookings b
             JOIN users u ON u.id = b.participant_id
             JOIN events e ON e.id = b.event_id
            """ + SqliteEventRepository.JOINS + """
            WHERE (? = 'ADMINISTRATOR' OR (? = 'MANAGER' AND e.kind = ?) OR (? = 'PARTICIPANT' AND b.participant_id = ?))
            """;

    private final SqliteDatabase db;

    SqliteBookingRepository(SqliteDatabase db) { this.db = db; }

    private static Object[] visibility(User viewer, Object... more) {
        String role = viewer.role().name();
        Object[] head = {role, role, viewer.scope() == null ? null : viewer.scope().name(), role, viewer.id()};
        Object[] all = java.util.Arrays.copyOf(head, head.length + more.length);
        System.arraycopy(more, 0, all, head.length, more.length);
        return all;
    }

    private static Booking read(java.sql.ResultSet row) throws java.sql.SQLException {
        return new Booking(row.getInt("booking_id"), SqliteAccountRepository.read(row), SqliteEventRepository.read(row),
                Event.Ticket.valueOf(row.getString("ticket")), row.getInt("price"),
                LocalDateTime.parse(row.getString("booked_at")));
    }

    @Override public List<Booking> find(User viewer, BookingQuery query) {
        return db.query(SELECT + """
                  AND (? IS NULL OR b.ticket = ?)
                  AND (printf('ER-%05d', b.id) || ' ' || e.title || ' ' || u.first_name || ' ' || u.last_name
                       || ' ' || u.email) LIKE ? ESCAPE '\\'
                ORDER BY b.id DESC
                """, SqliteBookingRepository::read, visibility(viewer,
                ticket(query.ticket()), ticket(query.ticket()), SqliteDatabase.contains(query.text())));
    }

    private static String ticket(Event.Ticket ticket) { return ticket == null ? null : ticket.name(); }

    @Override public Optional<Booking> findById(User viewer, int id) {
        return db.query(SELECT + " AND b.id = ?", SqliteBookingRepository::read, visibility(viewer, id))
                .stream().findFirst();
    }

    @Override public int reserve(User participant, Event event, Event.Ticket ticket) {
        var d = event.details();
        if (!db.query("SELECT 1 FROM bookings WHERE participant_id = ? AND event_id = ?", row -> true,
                participant.id(), d.id()).isEmpty())
            throw new ConflictException("You already reserved this event.");
        // Another window may have changed the price or schedule since the dialog opened.
        int inserted = db.update("""
                INSERT INTO bookings(participant_id, event_id, ticket, price, booked_at)
                SELECT ?, e.id, ?, ?, ? FROM events e JOIN speakers s ON s.id = e.speaker_id
                 WHERE e.id = ? AND e.cents = ? AND e.kind = ? AND e.start = ? AND e.title = ?
                   AND e.venue_id = ? AND e.minutes = ? AND s.id = ? AND s.name = ?
                """, participant.id(), ticket.name(), event.price(ticket), LocalDateTime.now().withNano(0).toString(),
                d.id(), d.cents(), event.kind().name(), d.start().toString(), d.title(), d.venue().id(), d.minutes(),
                d.speaker().id(), d.speaker().name());
        if (inserted != 1) throw new ConflictException("Event changed. Reopen Events to check the details.");
        return db.query("SELECT last_insert_rowid()", row -> row.getInt(1)).getFirst();
    }

    @Override public int seatsLeft(Event event) {
        return db.query("""
                SELECT e.capacity - (SELECT count(*) FROM bookings b WHERE b.event_id = e.id) FROM events e WHERE e.id = ?
                """, row -> row.getInt(1), event.id()).stream().findFirst().orElse(0);
    }

    @Override public void cancel(Booking booking) {
        int deleted = db.update("DELETE FROM bookings WHERE id = ? AND participant_id = ?",
                booking.id(), booking.participant().id());
        if (deleted != 1) throw new ConflictException("This reservation is no longer available.");
    }
}
