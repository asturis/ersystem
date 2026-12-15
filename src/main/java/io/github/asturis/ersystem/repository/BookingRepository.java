package io.github.asturis.ersystem.repository;

import io.github.asturis.ersystem.model.Booking;
import io.github.asturis.ersystem.model.Event;
import io.github.asturis.ersystem.model.User;
import java.util.List;
import java.util.Optional;

/** Storage contract for reservations. Each booking row is one occupied seat at its agreed price. */
public interface BookingRepository {
    /**
     * @return the matching bookings the viewer may see: own tickets for a participant, the assigned
     *         event type for a manager, everything for the administrator. Newest first.
     */
    List<Booking> find(User viewer, BookingQuery query);

    /** @return the booking if it exists and the viewer may see it. */
    Optional<Booking> findById(User viewer, int id);

    /**
     * Stores a booking only if the event still matches the offer the participant saw and has a free seat.
     * @return the new booking id
     */
    int reserve(User participant, Event event, Event.Ticket ticket);

    /** @return free seats according to the stored bookings. */
    int seatsLeft(Event event);

    /** Releases the seat held by this booking. */
    void cancel(Booking booking);
}
