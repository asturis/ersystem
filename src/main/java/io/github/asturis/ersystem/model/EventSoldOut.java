package io.github.asturis.ersystem.model;

/** Status change: the last seat of an event has been taken. */
public record EventSoldOut(String title, int capacity) implements BookingNotice {
    @Override public String describe() {
        return title + " is now sold out (" + capacity + " of " + capacity + " seats).";
    }
}
