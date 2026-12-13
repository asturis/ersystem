package io.github.asturis.ersystem;

import java.util.List;

/** Totals and rows come from the same authorized snapshot, including empty events. */
final class AttendanceReport {
    private final List<Event> events;
    private final long seats;
    private final long cents;

    AttendanceReport(List<Event> events) {
        this.events = List.copyOf(events);
        seats = this.events.stream().mapToLong(e -> e.data().booked()).sum();
        cents = this.events.stream().mapToLong(e -> e.data().revenue()).sum();
    }

    List<Event> events() { return events; }
    long seats() { return seats; }
    long cents() { return cents; }
}
