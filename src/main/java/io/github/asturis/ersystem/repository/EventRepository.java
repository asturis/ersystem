package io.github.asturis.ersystem.repository;

import io.github.asturis.ersystem.model.Event;
import java.util.List;
import java.util.Optional;

/** Storage contract for events. Seats taken and ticket value are counted from bookings on every read. */
public interface EventRepository {
    /** @return the matching events, ordered by start time. */
    List<Event> find(EventQuery query);

    Optional<Event> findById(int id);

    /** @return other events that share the venue or the speaker and overlap the time slot. */
    List<Event> overlapping(Event event);

    /** Inserts (id 0) or updates an event. Rejects overlapping slots in the database as well. @return the id */
    int save(Event event);

    /** Deletes an event that has no bookings. */
    void delete(Event event);
}
