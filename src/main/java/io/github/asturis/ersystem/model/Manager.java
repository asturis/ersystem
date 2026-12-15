package io.github.asturis.ersystem.model;

import io.github.asturis.ersystem.exception.ValidationException;
import java.util.List;

/** Staff member responsible for one event type: its schedule, prices, roster and report. */
public final class Manager extends Staff {
    private final Event.Kind scope;

    public Manager(int id, String firstName, String lastName, String email, String login, Event.Kind scope) {
        super(id, firstName, lastName, email, login);
        if (scope == null) throw new ValidationException("Assign the manager to an event type.");
        this.scope = scope;
    }

    @Override public Role role() { return Role.MANAGER; }

    @Override public List<Area> areas() { return List.of(Area.EVENTS, Area.BOOKINGS, Area.REPORT); }

    @Override public boolean manages(Event.Kind kind) { return kind == scope; }

    @Override public Event.Kind scope() { return scope; }

    @Override public String label() { return "Manager · " + scope; }
}
