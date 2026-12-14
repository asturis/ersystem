package io.github.asturis.ersystem;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;

/**
 * Reserves and cancels seats for the signed-in user and notifies listeners about the outcome.
 * Rechecks visibility before cancellation and confirms only a successful write.
 */
final class BookingService {
    private final AccountService accounts;
    private final BookingRepository reservations;
    private final List<BookingListener> listeners = new CopyOnWriteArrayList<>();

    BookingService(AccountService accounts, BookingRepository reservations) {
        this.accounts = accounts;
        this.reservations = reservations;
    }

    /**
     * Registers an observer for confirmations, cancellations and sold-out events.
     * @return an action that removes the listener again
     */
    Runnable subscribe(BookingListener listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    /** @return the bookings visible to the signed-in user. */
    List<Booking> bookings() { return reservations.bookings(accounts.signedIn()); }

    /**
     * Books one seat for the signed-in participant.
     * @throws AccessDenied for staff accounts
     * @throws ValidationException if booking for this event type has closed or the event is full
     * @throws Conflict if the offer changed or the participant already holds a ticket
     */
    BookingConfirmed reserve(Event event, Event.Ticket ticket) {
        var participant = accounts.signedIn();
        if (!participant.canBook()) throw new AccessDenied("Use a participant account to book.");
        event.requireBookable();
        if (event.available() == 0) throw new ValidationException("This event is full.");
        int id = reservations.reserve(participant, event, ticket);
        var confirmed = new BookingConfirmed(Booking.reference(id), event.data().title(),
                event.price(ticket), event.recommendedArrival());
        publish(confirmed);
        if (reservations.seatsLeft(event) == 0)
            publish(new EventSoldOut(event.data().title(), event.data().capacity()));
        return confirmed;
    }

    /** Cancels a visible booking before its event starts and releases the seat. */
    void cancel(Booking booking) {
        var visible = bookings().stream().filter(b -> b.id() == booking.id()).findFirst()
                .orElseThrow(() -> new AccessDenied("This booking is unavailable to you."));
        visible.event().requireUpcoming();
        reservations.cancel(visible);
        publish(new BookingCancelled(visible.reference(), visible.event().data().title()));
    }

    // A failing listener must not undo or hide a booking that is already stored.
    private void publish(BookingNotice notice) {
        for (var listener : listeners) {
            try {
                listener.onNotice(notice);
            } catch (RuntimeException ex) {
                AppLog.LOG.log(Level.WARNING, "Booking listener failed", ex);
            }
        }
    }
}
