package io.github.asturis.ersystem.model;

/**
 * Immutable message that {@code BookingService} publishes to its listeners after a write succeeds.
 * Each notice describes itself for the audit log and the sidebar banner.
 */
public sealed interface BookingNotice permits BookingConfirmed, BookingCancelled, EventSoldOut {
    String describe();
}
