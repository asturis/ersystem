package io.github.asturis.ersystem;

import java.time.LocalDateTime;

/** Immutable event delivered to the submitting form by the JavaFX task's success handler. */
record BookingConfirmed(String reference, String title, int cents, LocalDateTime arrival) {}
