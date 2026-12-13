package io.github.asturis.ersystem;

import java.util.List;

/** Rechecks visibility before cancellation and confirms only a successful write. */
final class BookingService {
    private final AccountService accounts;
    private final BookingRepository reservations;

    BookingService(AccountService accounts, BookingRepository reservations) {
        this.accounts = accounts;
        this.reservations = reservations;
    }

    List<Booking> bookings() { return reservations.bookings(accounts.signedIn()); }

    BookingConfirmed reserve(Event event, Event.Ticket ticket) {
        var participant = accounts.signedIn();
        if (participant.staff()) throw new AccessDenied("Use a participant account to book.");
        event.requireUpcoming();
        if (event.available() == 0) throw new ValidationException("This event is full.");
        int id = reservations.reserve(participant, event, ticket);
        return new BookingConfirmed("ER-%05d".formatted(id), event.data().title(),
                event.price(ticket), event.recommendedArrival());
    }

    void cancel(Booking booking) {
        var visible = bookings().stream().filter(b -> b.id() == booking.id()).findFirst()
                .orElseThrow(() -> new AccessDenied("This booking is unavailable to you."));
        visible.event().requireUpcoming();
        reservations.cancel(visible);
    }
}
