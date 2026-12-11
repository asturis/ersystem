package io.github.asturis.ersystem;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

final class ReservationService {
    private final AccountRepository users;
    private final ScheduleRepository schedule;
    private final BookingRepository reservations;
    private volatile User current;

    ReservationService(AccountRepository users, ScheduleRepository schedule, BookingRepository reservations) {
        this.users = users;
        this.schedule = schedule;
        this.reservations = reservations;
    }

    User current() { return current; }

    void login(String login, String password) {
        current = null;
        current = users.authenticate(login.strip().toLowerCase(Locale.ROOT), password);
        if (current == null) throw new ValidationException("Incorrect login or password.");
    }

    void logout() { current = null; }

    void register(String first, String last, String email, String password) {
        saveAccount(0, first, last, email, null, password);
    }

    private void saveAccount(int id, String first, String last, String email, Event.Kind scope, String password) {
        first = first.strip();
        last = last.strip();
        email = email.strip().toLowerCase(Locale.ROOT);
        if (!first.matches("[\\p{L}\\p{M}'’-]+") || !last.matches("[\\p{L}\\p{M} '’-]+")
                || !first.matches(".*\\p{L}.*") || !last.matches(".*\\p{L}.*"))
            throw new ValidationException("Enter a first name and a last name using letters.");
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))
            throw new ValidationException("Enter a valid email address.");
        boolean keepPassword = id != 0 && password.isEmpty();
        if (!keepPassword && (password.isBlank() || password.length() < 8))
            throw new ValidationException("Use a password of at least 8 characters.");
        users.save(new User(id, first + " " + last, email, first.toLowerCase(Locale.ROOT), false, scope),
                keepPassword ? null : password);
    }

    List<User> accounts() { requireAdmin(); return users.accounts(); }

    void manageAccount(int id, String first, String last, String email, Event.Kind scope, String password) {
        requireAdmin();
        if (id == current.id()) throw new AccessDenied("The administrator account is protected.");
        saveAccount(id, first, last, email, scope, password);
    }

    void delete(User account) {
        requireAdmin();
        users.delete(account);
    }

    private User signedIn() {
        if (current == null) throw new AccessDenied("Sign in first.");
        return current;
    }

    private void requireAdmin() {
        if (!signedIn().administrator()) throw new AccessDenied("Administrator access required.");
    }

    List<Event> events() {
        var user = signedIn();
        return schedule.events().stream().filter(e -> !user.staff() || user.manages(e.kind())).toList();
    }

    List<Booking> bookings() { return reservations.bookings(signedIn()); }

    List<Speaker> speakers() {
        if (!signedIn().staff()) throw new AccessDenied("Staff access required.");
        return schedule.speakers();
    }

    void save(Speaker speaker) { requireAdmin(); schedule.save(speaker); }
    void delete(Speaker speaker) { requireAdmin(); schedule.delete(speaker); }

    private void requireManaged(Event event) {
        if (!signedIn().manages(event.kind()) || event.data().id() != 0 && events().stream()
                .noneMatch(e -> e.data().id() == event.data().id()))
            throw new AccessDenied("You cannot manage this event.");
    }

    void delete(Event event) {
        requireManaged(event);
        schedule.delete(event);
    }

    void save(Event event) {
        requireManaged(event);
        checkUpcoming(event);
        schedule.save(event);
    }

    private void checkUpcoming(Event event) {
        if (!event.data().start().isAfter(LocalDateTime.now()))
            throw new ValidationException("The event must start in the future.");
    }

    String reserve(Event event, Event.Ticket ticket) {
        if (signedIn().staff()) throw new AccessDenied("Use a participant account to book.");
        checkUpcoming(event);
        if (event.available() == 0) throw new ValidationException("This event is full.");
        return "ER-%05d".formatted(reservations.reserve(current, event, ticket));
    }

    void cancel(Booking booking) {
        var visible = bookings().stream().filter(b -> b.id() == booking.id()).findFirst()
                .orElseThrow(() -> new AccessDenied("This booking is unavailable to you."));
        checkUpcoming(visible.event());
        reservations.cancel(visible);
    }
}
