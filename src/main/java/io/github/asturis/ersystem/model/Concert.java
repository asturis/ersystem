package io.github.asturis.ersystem.model;

import java.time.LocalDateTime;

/** Performance. Nobody is admitted once it has started, and large audiences need longer to enter. */
public final class Concert extends Event {
    public Concert(Details details, Sales sales) { super(details, sales, Kind.CONCERT); }

    public Concert(Details details) { this(details, Sales.NONE); }

    @Override protected int studentPercent() { return 90; }

    @Override public LocalDateTime recommendedArrival() {
        return details().start().minusMinutes(details().capacity() > 300 ? 30 : 15);
    }

    @Override public LocalDateTime bookingDeadline() { return details().start(); }

    @Override protected String closedMessage() { return "Ticket sales close when the concert starts."; }
}
