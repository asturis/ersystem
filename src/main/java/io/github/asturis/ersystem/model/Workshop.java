package io.github.asturis.ersystem.model;

import java.time.LocalDateTime;

/** Small hands-on group. Materials are prepared for the confirmed list, so booking closes early. */
public final class Workshop extends Event {
    public Workshop(Details details, Sales sales) { super(details, sales, Kind.WORKSHOP); }

    public Workshop(Details details) { this(details, Sales.NONE); }

    @Override protected int studentPercent() { return 80; }

    /** Ten minutes to collect materials before the instructor starts. */
    @Override public LocalDateTime recommendedArrival() { return details().start().minusMinutes(10); }

    @Override public LocalDateTime bookingDeadline() { return details().start().minusHours(2); }

    @Override protected String closedMessage() {
        return "Workshop booking closes two hours before the start so materials can be prepared.";
    }
}
