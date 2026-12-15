package io.github.asturis.ersystem.service;

import io.github.asturis.ersystem.exception.AccessDeniedException;
import io.github.asturis.ersystem.model.*;
import io.github.asturis.ersystem.repository.BookingQuery;
import io.github.asturis.ersystem.repository.BookingRepository;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Reserves and cancels seats and publishes a {@link BookingNotice} to every {@link BookingListener}
 * after a successful write (observer pattern). A notice is never sent for a failed write.
 */
public final class BookingService {
    private static final Logger LOG = Logger.getLogger(BookingService.class.getName());

    private final AccountService accounts;
    private final BookingRepository bookings;
    private final List<BookingListener> listeners = new CopyOnWriteArrayList<>();

    public BookingService(AccountService accounts, BookingRepository bookings) {
        this.accounts = accounts;
        this.bookings = bookings;
    }

    /** @return an action that removes the listener again */
    public Runnable subscribe(BookingListener listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    /** @param ticket one category, or null for all */
    public List<Booking> find(String text, Event.Ticket ticket) {
        return bookings.find(accounts.signedIn(), new BookingQuery(text, ticket));
    }

    public List<Booking> findAll() { return find("", null); }

    /**
     * Books one seat for the signed-in participant.
     * @throws AccessDeniedException for staff accounts
     * @throws io.github.asturis.ersystem.exception.ValidationException if booking closed or the event is full
     * @throws io.github.asturis.ersystem.exception.ConflictException if the offer changed or the seat was taken
     */
    public BookingConfirmed reserve(Event event, Event.Ticket ticket) {
        var participant = accounts.signedIn();
        if (!participant.canBook()) throw new AccessDeniedException("Use a participant account to book.");
        event.requireBookable();
        int id = bookings.reserve(participant, event, ticket);
        var confirmed = new BookingConfirmed(Booking.reference(id), event.title(), event.price(ticket),
                event.recommendedArrival());
        publish(confirmed);
        if (bookings.seatsLeft(event) == 0) publish(new EventSoldOut(event.title(), event.details().capacity()));
        return confirmed;
    }

    /** Cancels a booking the user may see, before its event starts, and releases the seat. */
    public void cancel(Booking booking) {
        var visible = bookings.findById(accounts.signedIn(), booking.id())
                .orElseThrow(() -> new AccessDeniedException("This booking is unavailable to you."));
        visible.event().requireUpcoming();
        bookings.cancel(visible);
        publish(new BookingCancelled(visible.reference(), visible.event().title()));
    }

    /** A failing listener is logged; it must not undo or hide a booking that is already stored. */
    private void publish(BookingNotice notice) {
        for (var listener : listeners) {
            try {
                listener.onNotice(notice);
            } catch (RuntimeException ex) {
                LOG.log(Level.WARNING, "Booking listener failed", ex);
            }
        }
    }
}
