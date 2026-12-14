package io.github.asturis.ersystem;

import java.util.List;

/**
 * An account. Each role is its own type and answers permission questions itself, so services and
 * screens ask the object ({@code user.canBook()}, {@code user.pages()}) instead of comparing role names.
 * The types are immutable records, so a stored account can be compared with the signed-in one.
 */
sealed interface User permits Administrator, Manager, Participant {
    enum Role { Administrator, Manager, Participant }

    int id();
    String name();
    String email();
    /** Generated login, or null for the administrator, who signs in with the email address. */
    String login();

    /** Factory used by the repository and forms: picks the subtype from the two stored role columns. */
    static User of(int id, String name, String email, String login, boolean administrator, Event.Kind scope) {
        if (administrator) return new Administrator(id, name, email, login);
        return scope == null ? new Participant(id, name, email, login) : new Manager(id, name, email, login, scope);
    }

    Role role();

    /** Navigation pages this role may open, in menu order. */
    List<String> pages();

    /** Role text shown under the user's name in the sidebar. */
    default String label() { return role().name(); }

    /** Only participants hold tickets. */
    default boolean canBook() { return false; }

    /** Administrators and managers are staff: they see rosters and reports. */
    default boolean staff() { return true; }

    /** @return true if this user may edit events of the given type and see their bookings. */
    boolean manages(Event.Kind kind);

    default boolean administrator() { return false; }

    /** The assigned event type of a manager, otherwise null. */
    default Event.Kind scope() { return null; }
}

/** Full access: accounts, speakers and every event type. Exactly one exists. */
record Administrator(int id, String name, String email, String login) implements User {
    @Override public Role role() { return Role.Administrator; }
    @Override public List<String> pages() { return List.of("Events", "Bookings", "Speakers", "Accounts", "Report"); }
    @Override public boolean manages(Event.Kind kind) { return true; }
    @Override public boolean administrator() { return true; }
}

/** Staff member responsible for one event type: its schedule, prices, roster and report. */
record Manager(int id, String name, String email, String login, Event.Kind scope) implements User {
    Manager {
        if (scope == null) throw new ValidationException("Assign the manager to an event type.");
    }

    @Override public Role role() { return Role.Manager; }
    @Override public List<String> pages() { return List.of("Events", "Bookings", "Report"); }
    @Override public String label() { return "Manager · " + scope; }
    @Override public boolean manages(Event.Kind kind) { return kind == scope; }
}

/** Books seats and manages only their own tickets. */
record Participant(int id, String name, String email, String login) implements User {
    @Override public Role role() { return Role.Participant; }
    @Override public List<String> pages() { return List.of("Events", "My bookings"); }
    @Override public boolean canBook() { return true; }
    @Override public boolean staff() { return false; }
    @Override public boolean manages(Event.Kind kind) { return false; }
}
