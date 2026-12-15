package io.github.asturis.ersystem.exception;

/** A correctable input error. The form stays open so the user can fix the value. */
public final class ValidationException extends ReservationException {
    public ValidationException(String message) { super(message); }
}
