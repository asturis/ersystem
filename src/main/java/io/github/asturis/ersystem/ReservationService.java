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

    boolean needsAdmin() { return users.needsAdmin(); }

    void setup(String email, String password) {
        checkPassword(password);
        users.createAdmin(validEmail(email), password);
    }

    User current() { return current; }

    void login(String login, String password) {
        current = null;
        current = users.authenticate(login.strip().toLowerCase(Locale.ROOT), password);
        if (current == null) throw new ValidationException("Incorrect login or password.");
    }

    void changePassword(String previous, String replacement) {
        var user = signedIn();
        checkPassword(replacement);
        String login = user.login() == null ? user.email() : user.login();
        if (!user.equals(users.authenticate(login, previous)))
            throw new ValidationException("The current password is incorrect.");
        users.changePassword(user.id(), replacement);
    }

    void logout() { current = null; }

    String register(String first, String last, String email, String password) {
        return saveAccount(0, first, last, email, null, password);
    }

    private String saveAccount(int id, String first, String last, String email, Event.Kind scope, String password) {
        first = first.strip();
        last = last.strip();
        email = validEmail(email);
        if (!first.matches("[\\p{L}\\p{M}'’-]+") || !last.matches("[\\p{L}\\p{M} '’-]+")
                || !first.matches(".*\\p{L}.*") || !last.matches(".*\\p{L}.*"))
            throw new ValidationException("Enter a first name and a last name using letters.");
        boolean keepPassword = id != 0 && password.isEmpty();
        if (!keepPassword) checkPassword(password);
        String base = first.toLowerCase(Locale.ROOT);
        String login = base;
        var taken = users.accounts().stream().filter(u -> u.id() != id && u.login() != null)
                .map(User::login).collect(java.util.stream.Collectors.toSet());
        User old = id == 0 ? null : users.findUser(id);
        if (old != null && old.name().split(" ", 2)[0].equalsIgnoreCase(first)) {
            login = old.login();
        } else {
            for (int suffix = 2; taken.contains(login); suffix++) login = base + suffix;
        }
        users.save(new User(id, first + " " + last, email, login, false, scope),
                keepPassword ? null : password);
        return login == null ? email : login;
    }

    private static String validEmail(String value) {
        String email = value.strip().toLowerCase(Locale.ROOT);
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))
            throw new ValidationException("Enter a valid email address.");
        return email;
    }

    private static void checkPassword(String password) {
        if (password.isBlank() || password.length() < 8)
            throw new ValidationException("Use a password of at least 8 characters.");
    }

    List<User> accounts() { requireAdmin(); return users.accounts(); }

    String manageAccount(int id, String first, String last, String email, Event.Kind scope, String password) {
        requireAdmin();
        if (id == current.id()) throw new AccessDenied("The administrator account is protected.");
        return saveAccount(id, first, last, email, scope, password);
    }

    void delete(User account) {
        requireAdmin();
        users.delete(account);
    }

    private User signedIn() {
        if (current == null) throw new AccessDenied("Sign in first.");
        if (!current.equals(users.findUser(current.id())))
            throw new AccessDenied("Account permissions changed. Sign out and sign in again.");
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
        var requested = event.data();
        // Compare across all categories, without exposing other managers' events.
        for (Event existing : schedule.events()) {
            var other = existing.data();
            if (other.id() == requested.id() || !requested.overlaps(other)) continue;
            if (other.venue().equalsIgnoreCase(requested.venue()))
                throw new Conflict("The venue is occupied during that time.");
            if (other.speaker().id() == requested.speaker().id())
                throw new Conflict("The speaker is already presenting during that time.");
        }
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
