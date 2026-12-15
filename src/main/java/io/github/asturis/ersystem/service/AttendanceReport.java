package io.github.asturis.ersystem.service;

import io.github.asturis.ersystem.model.Event;
import io.github.asturis.ersystem.model.Money;
import java.util.List;

/** Occupancy and ticket value. Totals and rows come from the same authorized snapshot. */
public final class AttendanceReport {
    private final List<Event> events;
    private final long seats;
    private final long capacity;
    private final long cents;

    public AttendanceReport(List<Event> events) {
        this.events = List.copyOf(events);
        seats = this.events.stream().mapToLong(e -> e.sales().booked()).sum();
        capacity = this.events.stream().mapToLong(e -> e.details().capacity()).sum();
        cents = this.events.stream().mapToLong(e -> e.sales().revenue()).sum();
    }

    public List<Event> events() { return events; }
    public long seats() { return seats; }
    public long cents() { return cents; }

    /** @return booked seats as a whole percentage of all seats, or 0 for an empty report. */
    public int occupancyPercent() {
        return capacity == 0 ? 0 : (int) ((100 * seats + capacity / 2) / capacity);
    }

    /**
     * Exports the rows and a total line as RFC 4180 CSV, which spreadsheet programs open directly.
     * Amounts are plain decimals in euros so they stay numeric.
     */
    public String toCsv() {
        var csv = new StringBuilder("Event,Type,Starts,Venue,Booked,Capacity,Occupancy %,Ticket value EUR\r\n");
        for (Event event : events) {
            var d = event.details();
            row(csv, d.title(), event.kind().toString(), d.start().toString(), d.venue().name(),
                    String.valueOf(event.sales().booked()), String.valueOf(d.capacity()),
                    String.valueOf(event.occupancyPercent()), Money.plain(event.sales().revenue()));
        }
        row(csv, "Total", "", "", "", String.valueOf(seats), String.valueOf(capacity),
                String.valueOf(occupancyPercent()), Money.plain(cents));
        return csv.toString();
    }

    private static void row(StringBuilder csv, String... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) csv.append(',');
            String cell = cells[i];
            // Neutralize leading formula characters, then quote cells that contain separators.
            if (!cell.isEmpty() && "=+-@".indexOf(cell.charAt(0)) >= 0) cell = "'" + cell;
            boolean quote = cell.contains(",") || cell.contains("\"") || cell.contains("\n") || cell.contains("\r");
            csv.append(quote ? '"' + cell.replace("\"", "\"\"") + '"' : cell);
        }
        csv.append("\r\n");
    }
}
