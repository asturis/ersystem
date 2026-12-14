package io.github.asturis.ersystem;

/**
 * An account. The role is derived from two stored facts: the administrator flag and,
 * for managers, the single event type they are assigned to.
 */
record User(int id, String name, String email, String login, boolean administrator, Event.Kind scope) {
    enum Role { Administrator, Manager, Participant }

    Role role() {
        if (administrator) return Role.Administrator;
        return scope == null ? Role.Participant : Role.Manager;
    }

    /** Administrators and managers are staff. Staff cannot book seats. */
    boolean staff() { return administrator || scope != null; }

    boolean manages(Event.Kind kind) { return administrator || scope == kind; }
}
