package io.github.asturis.ersystem.model;

import java.util.List;

/** Full access: accounts, speakers, venues and every event type. Exactly one exists. */
public final class Administrator extends Staff {
    public Administrator(int id, String firstName, String lastName, String email) {
        super(id, firstName, lastName, email, null);
    }

    @Override public Role role() { return Role.ADMINISTRATOR; }

    @Override public List<Area> areas() {
        return List.of(Area.EVENTS, Area.BOOKINGS, Area.SPEAKERS, Area.VENUES, Area.ACCOUNTS, Area.REPORT);
    }

    @Override public boolean manages(Event.Kind kind) { return true; }

    @Override public boolean administrator() { return true; }
}
