package io.github.asturis.ersystem.model;

/** A booking was cancelled and its seat released. */
public record BookingCancelled(String reference, String title) implements BookingNotice {
    @Override public String describe() {
        return "Booking " + reference + " for " + title + " was cancelled. One seat is free again.";
    }
}
