package io.github.asturis.ersystem;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.function.Function;

abstract sealed class Event permits Workshop, Lecture, Concert {
    record Details(int id, String title, String venue, LocalDateTime start, Speaker speaker,
                   int capacity, int cents, int booked, long revenue, int minutes) {
        Details(int id, String title, String venue, LocalDateTime start, Speaker speaker,
                int capacity, int cents, int booked, long revenue) {
            this(id, title, venue, start, speaker, capacity, cents, booked, revenue, 60);
        }

        LocalDateTime end() { return start.plusMinutes(minutes); }

        boolean overlaps(Details other) {
            return start.isBefore(other.end()) && other.start.isBefore(end());
        }

        Details {
            title = title.strip();
            venue = venue.strip();
            if (title.isEmpty()) throw new ValidationException("Enter an event title.");
            if (venue.isEmpty()) throw new ValidationException("Enter a venue.");
            if (speaker == null) throw new ValidationException("Select a speaker or performer.");
            if (start == null) throw new ValidationException("Select a start date and time.");
            if (minutes < 1 || minutes > 1440)
                throw new ValidationException("Duration must be between 1 and 1,440 minutes.");
            if (cents < 0 || cents > 1_000_000)
                throw new ValidationException("Enter a price from €0 to €10,000.");
            if (capacity < 1 || capacity < booked)
                throw new ValidationException("Capacity must cover all bookings and be at least one.");
        }
    }

    // Stable database codes, constructors and editor limits. Pricing and arrival belong to the subtype.
    enum Kind {
        Workshop(30, Workshop::new), Lecture(300, Lecture::new), Concert(2000, Concert::new);

        final int limit;
        private final Function<Details, Event> factory;

        Kind(int limit, Function<Details, Event> factory) {
            this.limit = limit;
            this.factory = factory;
        }

        Event create(Details details) { return factory.apply(details); }
    }

    enum Ticket { Standard, Student }

    private final Details data;
    private final Kind kind;

    final Details data() { return data; }
    final Kind kind() { return kind; }

    Event(Details data, Kind kind) {
        this.data = data;
        this.kind = kind;
        if (data.capacity() > kind.limit)
            throw new ValidationException(kind + " capacity cannot exceed " + kind.limit + ".");
    }

    abstract int studentPercent();

    /** Suggested arrival is advisory. {@link #bookingDeadline()} decides when booking closes. */
    abstract LocalDateTime recommendedArrival();

    /** Last moment a seat can be reserved. Each type applies its own admission rule. */
    abstract LocalDateTime bookingDeadline();

    /** @return true while new reservations are accepted. */
    final boolean bookable() {
        return LocalDateTime.now().isBefore(bookingDeadline());
    }

    final void requireBookable() {
        if (!bookable()) throw new ValidationException(closedMessage());
    }

    /** Explains to the participant why booking has closed. */
    abstract String closedMessage();

    final void requireUpcoming() {
        if (!data.start().isAfter(LocalDateTime.now()))
            throw new ValidationException("The event must start in the future.");
    }

    /** Capacity is strictly positive. Add half the divisor to round to a whole percent. */
    final int occupancyPercent() {
        return (int) ((100L * data.booked() + data.capacity() / 2) / data.capacity());
    }

    // Round half cents up once, at the same boundary for preview and persistence.
    int price(Ticket ticket) {
        return ticket == Ticket.Standard ? data.cents() : (data.cents() * studentPercent() + 50) / 100;
    }

    int available() {
        return data.capacity() - data.booked();
    }

    static String money(long cents) {
        return "€" + BigDecimal.valueOf(cents, 2).toPlainString();
    }
}

final class Workshop extends Event {
    Workshop(Details data) { super(data, Kind.Workshop); }
    @Override int studentPercent() { return 80; }

    @Override LocalDateTime recommendedArrival() {
        // Allow time to collect materials before the instructor starts.
        return data().start().minusMinutes(10);
    }

    // Materials are prepared for the confirmed group, so the list closes two hours early.
    @Override LocalDateTime bookingDeadline() { return data().start().minusHours(2); }

    @Override String closedMessage() {
        return "Workshop booking closes two hours before the start so materials can be prepared.";
    }
}

final class Lecture extends Event {
    Lecture(Details data) { super(data, Kind.Lecture); }
    @Override int studentPercent() { return 50; }

    @Override LocalDateTime recommendedArrival() { return data().start(); }

    // Lectures admit latecomers, so registration stays open for the first 15 minutes.
    @Override LocalDateTime bookingDeadline() { return data().start().plusMinutes(15); }

    @Override String closedMessage() {
        return "Registration for this lecture closed 15 minutes after the start.";
    }
}

final class Concert extends Event {
    Concert(Details data) { super(data, Kind.Concert); }
    @Override int studentPercent() { return 90; }

    @Override LocalDateTime recommendedArrival() {
        // Larger venues need a longer entry window.
        return data().start().minusMinutes(data().capacity() > 300 ? 30 : 15);
    }

    // No admission once the performance has started.
    @Override LocalDateTime bookingDeadline() { return data().start(); }

    @Override String closedMessage() { return "Ticket sales close when the concert starts."; }
}
