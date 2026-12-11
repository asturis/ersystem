package io.github.asturis.ersystem;

import java.util.List;

record Speaker(int id, String name) {
    Speaker {
        name = name.strip();
        if (name.isBlank()) throw new ValidationException("Enter a speaker or performer name.");
    }

    @Override public String toString() { return name; }
}

record User(int id, String name, String email, String login, boolean administrator, Event.Kind scope) {
    enum Role { Administrator, Manager, Participant }

    Role role() {
        return administrator ? Role.Administrator : scope == null ? Role.Participant : Role.Manager;
    }

    boolean staff() { return administrator || scope != null; }

    boolean manages(Event.Kind kind) { return administrator || scope == kind; }
}
record Booking(int id, User participant, Event event, Event.Ticket ticket, int cents) {
    String reference() { return "ER-%05d".formatted(id); }
}

interface AccountRepository {
    boolean needsAdmin();
    void createAdmin(String email, String password);
    void changePassword(int id, String password);
    User findUser(int id);
    User authenticate(String login, String password);
    List<User> accounts();
    // A null password on update preserves the existing hash.
    void save(User user, String password);
    void delete(User user);
}

interface ScheduleRepository {
    List<Speaker> speakers();
    void save(Speaker speaker);
    void delete(Speaker speaker);
    List<Event> events();
    void save(Event event);
    void delete(Event event);
}

interface BookingRepository {
    List<Booking> bookings(User viewer);
    int reserve(User participant, Event event, Event.Ticket ticket);
    void cancel(Booking booking);
}
