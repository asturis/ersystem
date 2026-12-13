package io.github.asturis.ersystem;

/** One signed-in workspace. All three services share the same account state. */
final class ReservationService {
    final AccountService accounts;
    final ScheduleService schedule;
    final BookingService bookings;

    ReservationService(AccountRepository users, ScheduleRepository events, BookingRepository tickets) {
        accounts = new AccountService(users);
        schedule = new ScheduleService(accounts, events);
        bookings = new BookingService(accounts, tickets);
    }
}
