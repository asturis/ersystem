package io.github.asturis.ersystem;

import java.time.LocalDateTime;

/**
 * Immutable notifications that BookingService publishes to its {@link BookingListener}s
 * after a write succeeds. Each notice describes itself for logs and the workspace banner.
 */
sealed interface BookingNotice permits BookingConfirmed, BookingCancelled, EventSoldOut {
    String describe();
}

/** A seat was reserved. Also returned to the form that submitted the reservation. */
record BookingConfirmed(String reference, String title, int cents, LocalDateTime arrival) implements BookingNotice {
    @Override public String describe() {
        return "Booking " + reference + " confirmed for " + title + " (" + Event.money(cents) + ").";
    }
}

/** A booking was cancelled and its seat released. */
record BookingCancelled(String reference, String title) implements BookingNotice {
    @Override public String describe() {
        return "Booking " + reference + " for " + title + " was cancelled. One seat is free again.";
    }
}

/** Status change: the last seat of an event has been taken. */
record EventSoldOut(String title, int capacity) implements BookingNotice {
    @Override public String describe() {
        return title + " is now sold out (" + capacity + " of " + capacity + " seats).";
    }
}

/** Observer of booking status changes. Called on the storage thread, after the write. */
@FunctionalInterface
interface BookingListener {
    void onNotice(BookingNotice notice);
}
