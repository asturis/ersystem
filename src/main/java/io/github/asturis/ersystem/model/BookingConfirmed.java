package io.github.asturis.ersystem.model;

import java.time.LocalDateTime;

/** A seat was reserved. Also returned to the form that submitted the reservation. */
public record BookingConfirmed(String reference, String title, int cents, LocalDateTime arrival) implements BookingNotice {
    @Override public String describe() {
        return "Booking " + reference + " confirmed for " + title + " (" + Money.format(cents) + ").";
    }
}
