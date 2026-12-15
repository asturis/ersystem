package io.github.asturis.ersystem.model;

import java.time.LocalDateTime;

/** Talk for a larger audience. Latecomers are admitted, so registration stays open briefly. */
public final class Lecture extends Event {
    public Lecture(Details details, Sales sales) { super(details, sales, Kind.LECTURE); }

    public Lecture(Details details) { this(details, Sales.NONE); }

    @Override protected int studentPercent() { return 50; }

    @Override public LocalDateTime recommendedArrival() { return details().start(); }

    @Override public LocalDateTime bookingDeadline() { return details().start().plusMinutes(15); }

    @Override protected String closedMessage() {
        return "Registration for this lecture closed 15 minutes after the start.";
    }
}
