package io.github.asturis.ersystem.model;

import io.github.asturis.ersystem.exception.ValidationException;
import java.time.LocalDateTime;
import java.util.function.BiFunction;

/**
 * Base class of the event hierarchy. It holds the validated schedule data and the seat arithmetic.
 * Each subclass decides the rules that differ by type: the student discount, the suggested arrival
 * time and when booking closes. Callers such as {@code BookingService} use only this type, so
 * {@code event.price(ticket)} and {@code event.requireBookable()} dispatch to the subclass (polymorphism).
 */
public abstract sealed class Event permits Workshop, Lecture, Concert {

    /** Schedule data entered in the editor. The compact constructor rejects invalid values. */
    public record Details(int id, String title, Venue venue, LocalDateTime start, int minutes,
                          Speaker speaker, int capacity, int cents) {
        public static final int MAX_CENTS = 1_000_000;
        public static final int MAX_MINUTES = 1440;

        public Details {
            title = title == null ? "" : title.strip();
            if (title.isEmpty()) throw new ValidationException("Enter an event title.");
            if (title.length() > 100) throw new ValidationException("Keep the title under 100 characters.");
            if (venue == null) throw new ValidationException("Select a venue.");
            if (speaker == null) throw new ValidationException("Select a speaker or performer.");
            if (start == null) throw new ValidationException("Select a start date and time.");
            if (minutes < 1 || minutes > MAX_MINUTES)
                throw new ValidationException("Duration must be between 1 and 1,440 minutes.");
            if (cents < 0 || cents > MAX_CENTS)
                throw new ValidationException("Enter a price from €0 to €10,000.");
            if (capacity < 1) throw new ValidationException("Capacity must be at least one seat.");
        }

        public LocalDateTime end() { return start.plusMinutes(minutes); }

        /** Back-to-back slots do not overlap: one may start exactly when the other ends. */
        public boolean overlaps(Details other) {
            return start.isBefore(other.end()) && other.start.isBefore(end());
        }
    }

    /** Seats taken and money collected, counted from the bookings when the event is read. */
    public record Sales(int booked, long revenue) {
        public static final Sales NONE = new Sales(0, 0);

        public Sales {
            if (booked < 0 || revenue < 0) throw new IllegalArgumentException("Sales cannot be negative.");
        }
    }

    /** Event types: stable database code, display label, largest capacity and constructor. */
    public enum Kind {
        WORKSHOP("Workshop", 30, Workshop::new),
        LECTURE("Lecture", 300, Lecture::new),
        CONCERT("Concert", 2000, Concert::new);

        private final String label;
        private final int maxCapacity;
        private final BiFunction<Details, Sales, Event> factory;

        Kind(String label, int maxCapacity, BiFunction<Details, Sales, Event> factory) {
            this.label = label;
            this.maxCapacity = maxCapacity;
            this.factory = factory;
        }

        public int maxCapacity() { return maxCapacity; }

        /** Factory method: builds the subclass that belongs to this type. */
        public Event create(Details details, Sales sales) { return factory.apply(details, sales); }

        public Event create(Details details) { return create(details, Sales.NONE); }

        @Override public String toString() { return label; }
    }

    /** Ticket categories. The student price is a percentage chosen by the event subclass. */
    public enum Ticket {
        STANDARD("Standard"), STUDENT("Student");

        private final String label;

        Ticket(String label) { this.label = label; }

        @Override public String toString() { return label; }
    }

    private final Details details;
    private final Sales sales;
    private final Kind kind;

    protected Event(Details details, Sales sales, Kind kind) {
        this.details = details;
        this.sales = sales;
        this.kind = kind;
        if (details.capacity() > kind.maxCapacity())
            throw new ValidationException(kind + " capacity cannot exceed " + kind.maxCapacity() + ".");
        if (details.capacity() > details.venue().seats())
            throw new ValidationException(details.venue().name() + " has only " + details.venue().seats() + " seats.");
        if (details.capacity() < sales.booked())
            throw new ValidationException("Capacity cannot be lower than the " + sales.booked() + " seats already booked.");
    }

    public final Details details() { return details; }
    public final Sales sales() { return sales; }
    public final Kind kind() { return kind; }
    public final int id() { return details.id(); }
    public final String title() { return details.title(); }

    /** @return the student price as a percentage of the standard price. */
    protected abstract int studentPercent();

    /** Suggested arrival is advice for the participant. {@link #bookingDeadline()} decides admission. */
    public abstract LocalDateTime recommendedArrival();

    /** @return the last moment a seat can be reserved. */
    public abstract LocalDateTime bookingDeadline();

    /** @return the reason shown when booking has closed. */
    protected abstract String closedMessage();

    /** @return true while new reservations are accepted at the given time. */
    public final boolean bookable(LocalDateTime now) {
        return now.isBefore(bookingDeadline());
    }

    public final boolean bookable() { return bookable(LocalDateTime.now()); }

    public final void requireBookable() {
        if (!bookable()) throw new ValidationException(closedMessage());
        if (available() == 0) throw new ValidationException("This event is full.");
    }

    public final void requireUpcoming() {
        if (!details.start().isAfter(LocalDateTime.now()))
            throw new ValidationException("The event must start in the future.");
    }

    /** Rounds half up once, so the preview and the stored booking always agree. */
    public final int price(Ticket ticket) {
        return ticket == Ticket.STANDARD ? details.cents() : (details.cents() * studentPercent() + 50) / 100;
    }

    public final int available() { return details.capacity() - sales.booked(); }

    /** Capacity is at least one. Adding half the divisor rounds to the nearest whole percent. */
    public final int occupancyPercent() {
        return (int) ((100L * sales.booked() + details.capacity() / 2) / details.capacity());
    }

    /** @return a copy with new schedule data and the same sales, used by the editor. */
    public final Event withDetails(Details changed) { return kind.create(changed, sales); }

    @Override public String toString() { return kind + " " + details.title(); }
}
