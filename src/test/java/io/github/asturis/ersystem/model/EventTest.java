package io.github.asturis.ersystem.model;

import io.github.asturis.ersystem.exception.ValidationException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Rules that live in the event hierarchy: prices, limits, arrival advice and booking deadlines. */
class EventTest {
    private static final Speaker ADA = new Speaker(1, "Ada Brooks");
    private static final Venue ARENA = new Venue(1, "Arena", 5000);
    private static final LocalDateTime START = LocalDateTime.now().plusDays(2).withNano(0);

    private static Event.Details details(int seats, Venue venue) {
        return new Event.Details(0, "Test", venue, START, 60, ADA, seats, 1001);
    }

    @Test void studentPriceDependsOnTheSubclassAndRoundsHalfUp() {
        var d = details(30, ARENA);
        assertEquals(801, new Workshop(d).price(Event.Ticket.STUDENT));
        assertEquals(501, new Lecture(d).price(Event.Ticket.STUDENT));
        assertEquals(901, new Concert(d).price(Event.Ticket.STUDENT));
        assertEquals(1001, new Workshop(d).price(Event.Ticket.STANDARD));
        var bookbinding = new Event.Details(0, "Bookbinding", ARENA, START, 60, ADA, 12, 1895);
        assertEquals(1516, new Workshop(bookbinding).price(Event.Ticket.STUDENT), "1,895 × 80 % = 1,516 cents");
    }

    @Test void eachTypeAndVenueLimitsCapacity() {
        assertThrows(ValidationException.class, () -> new Workshop(details(31, ARENA)));
        assertThrows(ValidationException.class, () -> new Lecture(details(301, ARENA)));
        assertThrows(ValidationException.class, () -> new Concert(details(2001, ARENA)));
        var room = new Venue(2, "Room", 20);
        var error = assertThrows(ValidationException.class, () -> new Lecture(details(21, room)));
        assertEquals("Room has only 20 seats.", error.getMessage());
        assertThrows(ValidationException.class, () -> new Workshop(details(10, ARENA), new Event.Sales(11, 0)));
    }

    @Test void detailsRejectInvalidInput() {
        assertThrows(ValidationException.class, () -> details(0, ARENA));
        assertThrows(ValidationException.class, () -> new Event.Details(0, "  ", ARENA, START, 60, ADA, 5, 0));
        assertThrows(ValidationException.class, () -> new Event.Details(0, "T", null, START, 60, ADA, 5, 0));
        assertThrows(ValidationException.class, () -> new Event.Details(0, "T", ARENA, START, 0, ADA, 5, 0));
        assertThrows(ValidationException.class, () -> new Event.Details(0, "T", ARENA, START, 60, ADA, 5, -1));
        assertThrows(ValidationException.class, () -> new Event.Details(0, "T", ARENA, START, 60, ADA, 5, 1_000_001));
        assertThrows(ValidationException.class, () -> new Venue(0, "Hall", 0));
        assertThrows(ValidationException.class, () -> new Speaker(0, " "));
    }

    @Test void overlapAllowsBackToBackSlotsAndHandlesMidnight() {
        var midnight = START.toLocalDate().plusDays(1).atStartOfDay();
        var late = new Event.Details(0, "Late", ARENA, midnight.minusMinutes(30), 90, ADA, 5, 0);
        var early = new Event.Details(0, "Early", ARENA, midnight, 20, ADA, 5, 0);
        var after = new Event.Details(0, "After", ARENA, midnight.plusHours(1), 30, ADA, 5, 0);
        assertTrue(late.overlaps(early));
        assertFalse(late.overlaps(after), "one event may start exactly when the other ends");
    }

    @Test void arrivalAdviceDependsOnType() {
        assertEquals(START.minusMinutes(10), new Workshop(details(20, ARENA)).recommendedArrival());
        assertEquals(START, new Lecture(details(20, ARENA)).recommendedArrival());
        assertEquals(START.minusMinutes(15), new Concert(details(300, ARENA)).recommendedArrival());
        assertEquals(START.minusMinutes(30), new Concert(details(301, ARENA)).recommendedArrival());
    }

    @Test void bookingDeadlineBoundariesDependOnType() {
        var workshop = new Workshop(details(10, ARENA));
        var lecture = new Lecture(details(10, ARENA));
        var concert = new Concert(details(10, ARENA));
        assertTrue(workshop.bookable(START.minusHours(2).minusSeconds(1)));
        assertFalse(workshop.bookable(START.minusHours(2)), "the deadline itself is already closed");
        assertTrue(lecture.bookable(START.plusMinutes(14)));
        assertFalse(lecture.bookable(START.plusMinutes(15)));
        assertTrue(concert.bookable(START.minusSeconds(1)));
        assertFalse(concert.bookable(START));
    }

    @Test void occupancyRoundsToNearestPercent() {
        var event = new Workshop(details(16, ARENA), new Event.Sales(1, 2000));
        assertEquals(6, event.occupancyPercent());
        assertEquals(15, event.available());
        assertEquals("€20.00", Money.format(event.sales().revenue()));
        var full = new Workshop(details(1, ARENA), new Event.Sales(1, 0));
        var error = assertThrows(ValidationException.class, full::requireBookable);
        assertEquals("This event is full.", error.getMessage());
    }
}
