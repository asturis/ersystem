package io.github.asturis.ersystem;

import java.time.LocalDateTime;
import java.math.BigDecimal;

abstract sealed class Event permits Workshop, Lecture, Concert {
    record Details(int id, String title, String venue, LocalDateTime start, Speaker speaker,
                   int capacity, int cents, int booked, long revenue) {
        Details {
            title = title.strip();
            venue = venue.strip();
            if (title.isEmpty() || venue.isEmpty() || speaker == null || start == null)
                throw new IllegalArgumentException("Enter a title, venue, date and speaker.");
            if (cents < 0 || cents > 1_000_000)
                throw new IllegalArgumentException("Enter a price from €0 to €10,000.");
            if (capacity < 1 || capacity < booked)
                throw new IllegalArgumentException("Capacity must cover all bookings and be at least one.");
        }
    }

    enum Kind {
        Workshop, Lecture, Concert;

        Event create(Details details) {
            return switch (this) {
                case Workshop -> new Workshop(details);
                case Lecture -> new Lecture(details);
                case Concert -> new Concert(details);
            };
        }
    }

    enum Ticket { Standard, Student }

    private final Details data;
    private final Kind kind;

    final Details data() { return data; }
    final Kind kind() { return kind; }

    Event(Details data, Kind kind, int limit) {
        this.data = data;
        this.kind = kind;
        if (data.capacity() > limit)
            throw new IllegalArgumentException(kind + " capacity cannot exceed " + limit + ".");
    }

    abstract int studentPercent();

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
    Workshop(Details data) { super(data, Kind.Workshop, 30); }
    @Override int studentPercent() { return 80; }
}

final class Lecture extends Event {
    Lecture(Details data) { super(data, Kind.Lecture, 300); }
    @Override int studentPercent() { return 50; }
}

final class Concert extends Event {
    Concert(Details data) { super(data, Kind.Concert, 2000); }
    @Override int studentPercent() { return 90; }
}
