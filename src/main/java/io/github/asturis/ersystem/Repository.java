package io.github.asturis.ersystem;

import java.util.List;

/**
 * Storage contracts used by the services. The services depend only on these interfaces
 * (dependency inversion), so SQLite can be replaced by another implementation or a test double.
 * Implementations report constraint violations as {@link Conflict} and I/O failures as
 * {@link StorageException}.
 */
interface AccountRepository {
    /** @return true while no administrator exists, i.e. on the first launch. */
    boolean needsAdmin();

    /** Creates the only administrator. Fails with {@link AccessDenied} if one already exists. */
    void createAdmin(String email, String password);

    /** Replaces the password hash of an existing account. */
    void changePassword(int id, String password);

    /** @return the stored account, or null if it was deleted. */
    User findUser(int id);

    /** @return the account registered with this normalized email, or null. */
    User findByEmail(String email);

    /** @return the account if login and password match, otherwise null. */
    User authenticate(String login, String password);

    /** @return all accounts sorted by name. */
    List<User> accounts();

    /** Inserts (id 0) or updates an account. A null password on update preserves the existing hash. */
    void save(User user, String password);

    /** Deletes a non-administrator account without bookings. */
    void delete(User user);
}

interface ScheduleRepository {
    /** @return all speakers sorted by name. */
    List<Speaker> speakers();

    /** Inserts (id 0) or renames a speaker. Names are unique, ignoring case. */
    void save(Speaker speaker);

    /** Deletes a speaker who presents no events. */
    void delete(Speaker speaker);

    /** @return every event with its current seat count and ticket value, ordered by start. */
    List<Event> events();

    /** Inserts (id 0) or updates an event. Rejects overlapping venue or speaker slots. */
    void save(Event event);

    /** Deletes an event that has no bookings. */
    void delete(Event event);
}

interface BookingRepository {
    /** @return the bookings the viewer may see: own tickets, the assigned type, or all for administrators. */
    List<Booking> bookings(User viewer);

    /**
     * Stores a booking only if the event still matches the displayed offer and has a free seat.
     * @return the new booking id
     */
    int reserve(User participant, Event event, Event.Ticket ticket);

    /** @return free seats for the event according to the stored bookings. */
    int seatsLeft(Event event);

    /** Releases the seat held by this booking. */
    void cancel(Booking booking);
}
