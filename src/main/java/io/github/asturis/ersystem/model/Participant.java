package io.github.asturis.ersystem.model;

import java.util.List;

/** Books seats and manages only their own tickets. */
public final class Participant extends User {
    public Participant(int id, String firstName, String lastName, String email, String login) {
        super(id, firstName, lastName, email, login);
    }

    @Override public Role role() { return Role.PARTICIPANT; }

    @Override public List<Area> areas() { return List.of(Area.EVENTS, Area.MY_BOOKINGS); }

    @Override public boolean canBook() { return true; }

    @Override public boolean staff() { return false; }

    @Override public boolean manages(Event.Kind kind) { return false; }
}
