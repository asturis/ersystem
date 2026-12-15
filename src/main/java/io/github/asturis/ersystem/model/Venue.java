package io.github.asturis.ersystem.model;

import io.github.asturis.ersystem.exception.ValidationException;

/** A room or stage. Its seat count is the upper limit for the capacity of every event held there. */
public record Venue(int id, String name, int seats) {
    public static final int MAX_SEATS = 5000;

    public Venue {
        name = name == null ? "" : name.strip();
        if (name.isEmpty()) throw new ValidationException("Enter a venue name.");
        if (name.length() > 80) throw new ValidationException("Keep the venue name under 80 characters.");
        if (seats < 1 || seats > MAX_SEATS)
            throw new ValidationException("A venue has between 1 and " + MAX_SEATS + " seats.");
    }

    @Override public String toString() { return name + " (" + seats + " seats)"; }
}
