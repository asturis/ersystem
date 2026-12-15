package io.github.asturis.ersystem.service;

import io.github.asturis.ersystem.model.*;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AttendanceReportTest {
    private static final Speaker ADA = new Speaker(1, "Ada Brooks");
    private static final Venue HALL = new Venue(1, "Hall, east", 500);

    @Test void csvQuotesCellsNeutralizesFormulasAndAddsTotals() {
        var start = LocalDateTime.of(2027, 3, 5, 18, 30);
        var report = new AttendanceReport(List.of(
                new Lecture(new Event.Details(1, "Cities, \"after\" dark", HALL, start, 60, ADA, 100, 1000), new Event.Sales(3, 2500)),
                new Concert(new Event.Details(2, "=SUM(A1)", HALL, start.plusDays(1), 60, ADA, 40, 0))));
        String[] lines = report.toCsv().split("\r\n");
        assertEquals("Event,Type,Starts,Venue,Booked,Capacity,Occupancy %,Ticket value EUR", lines[0]);
        assertEquals("\"Cities, \"\"after\"\" dark\",Lecture,2027-03-05T18:30,\"Hall, east\",3,100,3,25.00", lines[1]);
        assertEquals("'=SUM(A1),Concert,2027-03-06T18:30,\"Hall, east\",0,40,0,0.00", lines[2]);
        assertEquals("Total,,,,3,140,2,25.00", lines[3]);
        assertEquals(4, lines.length);
    }

    @Test void emptyReportHasZeroOccupancy() {
        var report = new AttendanceReport(List.of());
        assertEquals(0, report.occupancyPercent());
        assertEquals(0, report.cents());
    }
}
