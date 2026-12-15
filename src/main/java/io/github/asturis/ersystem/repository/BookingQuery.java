package io.github.asturis.ersystem.repository;

import io.github.asturis.ersystem.model.Event;

/**
 * Search and filter criteria for bookings, applied in SQL.
 *
 * @param text   reference, event title or participant name or email; blank matches everything
 * @param ticket ticket category, or null for all
 */
public record BookingQuery(String text, Event.Ticket ticket) {
    public BookingQuery {
        text = text == null ? "" : text.strip();
    }

    public static BookingQuery all() { return new BookingQuery("", null); }
}
