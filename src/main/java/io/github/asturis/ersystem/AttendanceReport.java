package io.github.asturis.ersystem;

import java.math.BigDecimal;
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

    /**
     * Exports the rows and a total line as RFC 4180 CSV, which spreadsheet programs open directly.
     * Amounts are plain decimals in euros so they stay numeric.
     */
    String toCsv() {
        var csv = new StringBuilder("Event,Type,Starts,Booked,Capacity,Occupancy %,Ticket value EUR\r\n");
        for (Event event : events) {
            var d = event.data();
            row(csv, d.title(), event.kind().name(), d.start().toString(), String.valueOf(d.booked()),
                    String.valueOf(d.capacity()), String.valueOf(event.occupancyPercent()), euros(d.revenue()));
        }
        row(csv, "Total", "", "", String.valueOf(seats), "", "", euros(cents));
        return csv.toString();
    }

    private static String euros(long cents) {
        return BigDecimal.valueOf(cents, 2).toPlainString();
    }

    private static void row(StringBuilder csv, String... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) csv.append(',');
            String cell = cells[i];
            // Quote cells with separators, and neutralize leading formula characters for spreadsheets.
            if (!cell.isEmpty() && "=+-@".indexOf(cell.charAt(0)) >= 0) cell = "'" + cell;
            boolean quote = cell.contains(",") || cell.contains("\"") || cell.contains("\n") || cell.contains("\r");
            csv.append(quote ? '"' + cell.replace("\"", "\"\"") + '"' : cell);
        }
        csv.append("\r\n");
    }
}
