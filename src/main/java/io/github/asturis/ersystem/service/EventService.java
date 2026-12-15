package io.github.asturis.ersystem.service;

import io.github.asturis.ersystem.exception.AccessDeniedException;
import io.github.asturis.ersystem.exception.ConflictException;
import io.github.asturis.ersystem.model.Event;
import io.github.asturis.ersystem.model.User;
import io.github.asturis.ersystem.repository.EventQuery;
import io.github.asturis.ersystem.repository.EventRepository;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Schedule rules: who may see and edit which events, future start times and free slots. */
public final class EventService {
    private final AccountService accounts;
    private final EventRepository events;

    public EventService(AccountService accounts, EventRepository events) {
        this.accounts = accounts;
        this.events = events;
    }

    /** @return the event types the user may see: managed types for staff, every type for participants. */
    static Set<Event.Kind> visibleKinds(User user) {
        if (!user.staff()) return EnumSet.allOf(Event.Kind.class);
        var kinds = EnumSet.noneOf(Event.Kind.class);
        Arrays.stream(Event.Kind.values()).filter(user::manages).forEach(kinds::add);
        return kinds;
    }

    /**
     * Searches the programme. The repository filters in SQL; participants then see only events that are
     * still open, because each event type closes booking at a different time (a rule of the subclass).
     *
     * @param kind one event type, or null for all visible types
     */
    public List<Event> find(String text, Event.Kind kind, boolean availableOnly) {
        var user = accounts.signedIn();
        var kinds = visibleKinds(user);
        if (kind != null) kinds.retainAll(Set.of(kind));
        var found = events.find(new EventQuery(text, kinds, availableOnly));
        return user.staff() ? found : found.stream().filter(Event::bookable).toList();
    }

    public List<Event> findAll() { return find("", null, false); }

    public void save(Event event) {
        requireManaged(event);
        event.requireUpcoming();
        for (Event other : events.overlapping(event)) {
            if (other.details().venue().id() == event.details().venue().id())
                throw new ConflictException(other.details().venue().name() + " is booked for " + other.title() + " at that time.");
            throw new ConflictException(other.details().speaker().name() + " is presenting " + other.title() + " at that time.");
        }
        events.save(event);
    }

    public void delete(Event event) {
        requireManaged(event);
        events.delete(event);
    }

    /** The new type must be managed, and so must the stored one: an edit cannot move an event into scope. */
    private void requireManaged(Event event) {
        var user = accounts.signedIn();
        boolean allowed = user.manages(event.kind()) && (event.id() == 0
                || events.findById(event.id()).map(stored -> user.manages(stored.kind())).orElse(false));
        if (!allowed) throw new AccessDeniedException("You cannot manage this event.");
    }
}
