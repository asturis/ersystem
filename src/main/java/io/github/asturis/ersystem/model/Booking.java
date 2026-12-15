package io.github.asturis.ersystem.model;

import java.time.LocalDateTime;

/** One reserved seat. {@code cents} is the price agreed at confirmation and never follows later edits. */
public record Booking(int id, User participant, Event event, Event.Ticket ticket, int cents, LocalDateTime bookedAt) {
    /** @return the printed reference, for example {@code ER-00042}. */
    public static String reference(int id) { return "ER-%05d".formatted(id); }

    public String reference() { return reference(id); }
}
