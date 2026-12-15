package io.github.asturis.ersystem.repository;

import io.github.asturis.ersystem.model.Event;
import java.util.EnumSet;
import java.util.Set;

/**
 * Search and filter criteria for events. The repository turns them into a SQL WHERE clause,
 * so only matching rows leave the database.
 *
 * @param text          words to find in the title, venue or speaker; blank matches everything
 * @param kinds         event types to include; the service narrows this to what the user may see
 * @param availableOnly true to skip sold-out events
 */
public record EventQuery(String text, Set<Event.Kind> kinds, boolean availableOnly) {
    public EventQuery {
        text = text == null ? "" : text.strip();
        kinds = kinds == null || kinds.isEmpty() ? Set.of() : Set.copyOf(kinds);
    }

    public static EventQuery all() { return new EventQuery("", EnumSet.allOf(Event.Kind.class), false); }

    public EventQuery withKinds(Set<Event.Kind> allowed) { return new EventQuery(text, allowed, availableOnly); }
}
